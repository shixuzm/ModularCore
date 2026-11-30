package dev.modularcore.runtime

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import dev.modularcore.api.ModuleApi
import dev.modularcore.api.ModuleIpcProtocol

/**
 * Owns one authenticated connection to one installed external module.
 *
 * Call connect(), ping() and close() on the main thread. A connection is not
 * considered usable until the remote endpoint completes the API handshake.
 */
class ExternalModuleConnection(
    context: Context,
    private val module: RegisteredModule,
    private val registry: ExternalModuleRegistry,
    private val listener: Listener
) {
    interface Listener {
        fun onConnected()
        fun onDisconnected(reason: String?)
        fun onPong()
        fun onError(message: String)
    }

    enum class State {
        IDLE, BINDING, HANDSHAKING, CONNECTED, CLOSED
    }

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var state = State.IDLE
    private var bound = false
    private var remote: Messenger? = null
    private var remoteBinder: IBinder? = null

    private val timeout = Runnable {
        if (state == State.HANDSHAKING) {
            fail("Module IPC handshake timed out")
        }
    }
    private val pingTimeout = Runnable {
        if (state == State.CONNECTED) {
            listener.onError("Module did not reply to the Ping request")
        }
    }

    private val deathRecipient = IBinder.DeathRecipient {
        mainHandler.post { handleDisconnect("Module process died") }
    }

    private val incomingMessenger = Messenger(Handler(Looper.getMainLooper()) { message ->
        handleResponse(message)
        true
    })

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            if (state != State.BINDING) return
            try {
                service.linkToDeath(deathRecipient, 0)
                remoteBinder = service
                remote = Messenger(service)
                state = State.HANDSHAKING
                val hello = Message.obtain(null, ModuleIpcProtocol.MESSAGE_HELLO).apply {
                    data = android.os.Bundle().apply {
                        putString(ModuleIpcProtocol.KEY_MODULE_ID, module.moduleId)
                        putInt(ModuleIpcProtocol.KEY_HOST_API_VERSION, ModuleApi.VERSION)
                    }
                    replyTo = incomingMessenger
                }
                remote?.send(hello)
                mainHandler.postDelayed(timeout, ModuleIpcProtocol.HANDSHAKE_TIMEOUT_MILLIS)
            } catch (error: Exception) {
                fail("Unable to start module IPC handshake: ${error.message ?: "unknown error"}")
            }
        }

        override fun onServiceDisconnected(name: ComponentName) {
            handleDisconnect("Module service disconnected")
        }

        override fun onBindingDied(name: ComponentName) {
            handleDisconnect("Module service binding died")
        }

        override fun onNullBinding(name: ComponentName) {
            fail("Module service returned an empty Binder")
        }
    }

    fun currentState(): State = state

    fun connect(): Boolean {
        checkMainThread()
        if (state == State.CONNECTED || state == State.BINDING ||
            state == State.HANDSHAKING) return true
        if (state == State.CLOSED) {
            listener.onError("Connection has been closed")
            return false
        }

        val current = registry.validatePackage(module.packageName)
        if (current == null || current.moduleId != module.moduleId ||
            current.signerSha256 != module.signerSha256) {
            listener.onError("Module is no longer installed or its verified identity changed")
            return false
        }

        val serviceInfo = findTrustedService()
        if (serviceInfo == null) {
            listener.onError("No trusted ModularCore IPC service was found in this module")
            return false
        }

        val intent = Intent(ModuleIpcProtocol.ACTION_BIND).setComponent(
            ComponentName(serviceInfo.packageName, serviceInfo.name)
        )
        state = State.BINDING
        return try {
            bound = appContext.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
            if (!bound) {
                state = State.IDLE
                listener.onError("Android refused to bind the module service")
            }
            bound
        } catch (error: Exception) {
            state = State.IDLE
            listener.onError("Unable to bind module service: ${error.message ?: "unknown error"}")
            false
        }
    }

    fun ping(): Boolean {
        checkMainThread()
        if (state != State.CONNECTED) {
            listener.onError("Module is not connected")
            return false
        }
        mainHandler.removeCallbacks(pingTimeout)
        val sent = send(ModuleIpcProtocol.MESSAGE_PING)
        if (sent) mainHandler.postDelayed(pingTimeout, 5_000L)
        return sent
    }

    fun close() {
        checkMainThread()
        mainHandler.removeCallbacks(timeout)
        mainHandler.removeCallbacks(pingTimeout)
        unlinkDeathRecipient()
        remote = null
        if (bound) {
            runCatching { appContext.unbindService(serviceConnection) }
            bound = false
        }
        state = State.CLOSED
    }

    private fun findTrustedService(): android.content.pm.ServiceInfo? {
        val query = Intent(ModuleIpcProtocol.ACTION_BIND).setPackage(module.packageName)
        val matches: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.queryIntentServices(
                query,
                PackageManager.ResolveInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentServices(query, 0)
        }
        val services = matches.mapNotNull { it.serviceInfo }
        if (services.size != 1) return null
        val service = services.single()
        if (service.packageName != module.packageName || !service.exported) return null
        if (service.permission != ModuleIpcProtocol.BIND_PERMISSION) return null
        return service
    }

    private fun handleResponse(message: Message) {
        if (state == State.HANDSHAKING &&
            message.what == ModuleIpcProtocol.MESSAGE_HELLO_RESPONSE) {
            mainHandler.removeCallbacks(timeout)
            val remoteModuleId = message.data.getString(ModuleIpcProtocol.KEY_MODULE_ID)
            val remoteApi = message.data.getInt(ModuleIpcProtocol.KEY_HOST_API_VERSION, -1)
            if (remoteModuleId != module.moduleId || remoteApi != ModuleApi.VERSION ||
                remoteApi != module.hostApiVersion) {
                fail("Module IPC identity or Host API handshake mismatch")
                return
            }
            state = State.CONNECTED
            listener.onConnected()
            return
        }

        if (state == State.CONNECTED && message.what == ModuleIpcProtocol.MESSAGE_PONG) {
            mainHandler.removeCallbacks(pingTimeout)
            listener.onPong()
            return
        }

        if (message.what == ModuleIpcProtocol.MESSAGE_ERROR) {
            listener.onError(
                message.data.getString(ModuleIpcProtocol.KEY_ERROR_MESSAGE)
                    ?: "Module reported an IPC error"
            )
        }
    }

    private fun send(what: Int): Boolean {
        val target = remote
        if (target == null) {
            listener.onError("Module Binder is unavailable")
            return false
        }
        return try {
            val message = Message.obtain(null, what).apply {
                replyTo = incomingMessenger
            }
            target.send(message)
            true
        } catch (error: RemoteException) {
            handleDisconnect("Module Binder communication failed")
            false
        }
    }

    private fun fail(message: String) {
        mainHandler.removeCallbacks(timeout)
        mainHandler.removeCallbacks(pingTimeout)
        unlinkDeathRecipient()
        remote = null
        if (bound) {
            runCatching { appContext.unbindService(serviceConnection) }
            bound = false
        }
        state = State.IDLE
        listener.onError(message)
    }

    private fun handleDisconnect(reason: String) {
        if (state == State.CLOSED || state == State.IDLE) return
        mainHandler.removeCallbacks(timeout)
        mainHandler.removeCallbacks(pingTimeout)
        unlinkDeathRecipient()
        remote = null
        if (bound) {
            runCatching { appContext.unbindService(serviceConnection) }
            bound = false
        }
        state = State.IDLE
        listener.onDisconnected(reason)
    }

    private fun unlinkDeathRecipient() {
        val binder = remoteBinder
        remoteBinder = null
        if (binder != null && binder.isBinderAlive) {
            runCatching { binder.unlinkToDeath(deathRecipient, 0) }
        }
    }

    private fun checkMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "ExternalModuleConnection must be used from the main thread"
        }
    }
}
