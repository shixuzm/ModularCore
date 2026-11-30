package dev.modularcore.runtime

import android.view.View
import dev.modularcore.api.IModule
import dev.modularcore.api.IModuleContext
import dev.modularcore.api.ModuleApi

/**
 * Manages plugin instances executing inside the host process.
 * Registration and lifecycle transitions are serialized by the host UI thread.
 */
class ModuleManager(private val context: IModuleContext) {
    private val modules = linkedMapOf<String, IModule>()
    private val states = mutableMapOf<String, ModuleState>()

    fun register(module: IModule) {
        val descriptor = module.descriptor
        val id = descriptor.id
        require(id.matches(MODULE_ID_PATTERN)) { "Invalid module id" }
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

    fun createView(id: String): View {
        val state = states[id]
        check(state == ModuleState.CREATED || state == ModuleState.STOPPED) {
            "Cannot create view for module '$id' from state $state"
        }
        return requireModule(id).createView()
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
        ) { "Cannot destroy module '$id' from state $state; stop it first if it is running" }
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

    fun moduleOf(id: String): IModule = requireModule(id)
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

    companion object {
        private val MODULE_ID_PATTERN = Regex("[A-Za-z0-9_.-]{3,160}")
    }
}
