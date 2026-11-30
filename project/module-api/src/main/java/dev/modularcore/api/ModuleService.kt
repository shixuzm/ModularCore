package dev.modularcore.api

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger

/**
 * Base implementation for an external module's exported IPC endpoint.
 *
 * A concrete module must declare its subclass as an exported service protected
 * by [ModuleIpcProtocol.BIND_PERMISSION] and advertise [ModuleIpcProtocol.ACTION_BIND].
 * The host independently checks package identity, signature and service metadata.
 */
abstract class ModuleService : Service() {
    protected abstract val moduleId: String

    private val messenger: Messenger by lazy {
        Messenger(IncomingHandler())
    }

    override fun onBind(intent: Intent?): IBinder {
        require(moduleId == packageName) {
            "Module ID must match the APK package name"
        }
        return messenger.binder
    }

    private inner class IncomingHandler : Handler(Looper.getMainLooper()) {
        override fun handleMessage(message: Message) {
            when (message.what) {
                ModuleIpcProtocol.MESSAGE_HELLO -> {
                    val requestedModuleId = message.data.getString(ModuleIpcProtocol.KEY_MODULE_ID)
                    val requestedHostApi = message.data.getInt(
                        ModuleIpcProtocol.KEY_HOST_API_VERSION,
                        -1
                    )
                    if (requestedModuleId != moduleId || requestedHostApi != ModuleApi.VERSION) {
                        reply(message, ModuleIpcProtocol.MESSAGE_ERROR) {
                            putString(
                                ModuleIpcProtocol.KEY_ERROR_MESSAGE,
                                "Host identity or API version is incompatible"
                            )
                        }
                        return
                    }
                    reply(message, ModuleIpcProtocol.MESSAGE_HELLO_RESPONSE) {
                        putString(ModuleIpcProtocol.KEY_MODULE_ID, moduleId)
                        putInt(
                            ModuleIpcProtocol.KEY_HOST_API_VERSION,
                            ModuleApi.VERSION
                        )
                    }
                }

                ModuleIpcProtocol.MESSAGE_PING -> {
                    reply(message, ModuleIpcProtocol.MESSAGE_PONG)
                }

                else -> super.handleMessage(message)
            }
        }
    }

    private inline fun reply(
        request: Message,
        responseWhat: Int,
        crossinline populate: android.os.Bundle.() -> Unit = {}
    ) {
        val destination = request.replyTo ?: return
        val response = Message.obtain(null, responseWhat).apply {
            data = android.os.Bundle().apply(populate)
        }
        runCatching { destination.send(response) }
    }
}
