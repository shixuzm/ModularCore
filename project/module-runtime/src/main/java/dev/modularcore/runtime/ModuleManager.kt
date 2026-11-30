package dev.modularcore.runtime

import dev.modularcore.api.IModule
import dev.modularcore.api.IModuleContext
import dev.modularcore.api.ModuleApi

/**
 * Manages module instances hosted in the current process.
 *
 * External APK processes must be connected through the host IPC layer; this
 * manager deliberately does not load code from another application's APK.
 */
class ModuleManager(private val context: IModuleContext) {
    private val modules = linkedMapOf<String, IModule>()
    private val states = mutableMapOf<String, ModuleState>()

    fun register(module: IModule) {
        val descriptor = module.descriptor
        val id = descriptor.id
        require(id.isNotBlank()) { "Module id cannot be blank" }
        require(descriptor.hostApiVersion == ModuleApi.VERSION) {
            "Incompatible host API version"
        }
        require(id !in modules) { "Module already registered: $id" }

        modules[id] = module
        states[id] = ModuleState.REGISTERED
    }

    fun create(id: String) {
        val module = requireModule(id)
        checkState(id, ModuleState.REGISTERED)
        module.onCreate(context)
        states[id] = ModuleState.CREATED
    }

    fun start(id: String) {
        val module = requireModule(id)
        val state = states[id]
        check(state == ModuleState.CREATED || state == ModuleState.STOPPED) {
            "Cannot start module '$id' from state $state"
        }
        module.onStart()
        states[id] = ModuleState.STARTED
    }

    fun stop(id: String) {
        val module = requireModule(id)
        checkState(id, ModuleState.STARTED)
        module.onStop()
        states[id] = ModuleState.STOPPED
    }

    fun destroy(id: String) {
        val module = requireModule(id)
        val state = states[id]
        check(
            state == ModuleState.REGISTERED ||
                state == ModuleState.CREATED ||
                state == ModuleState.STOPPED
        ) {
            "Cannot destroy module '$id' from state $state; stop it first if it is running"
        }
        module.onDestroy()
        states[id] = ModuleState.DESTROYED
    }

    fun unregister(id: String) {
        requireModule(id)
        val state = states[id]
        check(state == ModuleState.DESTROYED || state == ModuleState.REGISTERED) {
            "Cannot unregister module '$id' from state $state; destroy it first"
        }
        modules.remove(id)
        states.remove(id)
    }

    fun stateOf(id: String): ModuleState? = states[id]

    fun registeredIds(): Set<String> = modules.keys.toSet()

    private fun requireModule(id: String): IModule =
        requireNotNull(modules[id]) { "Unknown module: $id" }

    private fun checkState(id: String, expected: ModuleState) {
        val actual = states[id]
        check(actual == expected) {
            "Invalid module state for '$id': expected $expected, actual $actual"
        }
    }
}
