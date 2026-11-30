package dev.modularcore.runtime

import dev.modularcore.api.IModule
import dev.modularcore.api.IModuleContext
import dev.modularcore.api.ModuleApi

class ModuleManager(private val context: IModuleContext) {
    private val modules = linkedMapOf<String, IModule>()
    private val states = mutableMapOf<String, ModuleState>()

    fun register(module: IModule) {
        val id = module.descriptor.id
        require(id.isNotBlank()) { "Module id cannot be blank" }
        require(module.descriptor.hostApiVersion == ModuleApi.VERSION) {
            "Incompatible host API version"
        }
        require(id !in modules) { "Module already registered: $id" }
        modules[id] = module
        states[id] = ModuleState.REGISTERED
    }

    fun create(id: String) {
        val module = requireNotNull(modules[id]) { "Unknown module: $id" }
        check(states[id] == ModuleState.REGISTERED) { "Invalid module state" }
        module.onCreate(context)
        states[id] = ModuleState.CREATED
    }

    fun start(id: String) {
        val module = requireNotNull(modules[id]) { "Unknown module: $id" }
        check(states[id] == ModuleState.CREATED || states[id] == ModuleState.STOPPED) {
            "Invalid module state"
        }
        module.onStart()
        states[id] = ModuleState.STARTED
    }

    fun stop(id: String) {
        val module = requireNotNull(modules[id]) { "Unknown module: $id" }
        check(states[id] == ModuleState.STARTED) { "Invalid module state" }
        module.onStop()
        states[id] = ModuleState.STOPPED
    }

    fun destroy(id: String) {
        val module = requireNotNull(modules[id]) { "Unknown module: $id" }
        check(states[id] != ModuleState.STARTED) { "Stop module before destroying it" }
        module.onDestroy()
        states[id] = ModuleState.DESTROYED
    }

    fun unregister(id: String) {
        check(states[id] == ModuleState.DESTROYED || states[id] == ModuleState.REGISTERED) {
            "Destroy module before unregistering it"
        }
        modules.remove(id)
        states.remove(id)
    }

    fun stateOf(id: String): ModuleState? = states[id]
    fun registeredIds(): Set<String> = modules.keys.toSet()
}
