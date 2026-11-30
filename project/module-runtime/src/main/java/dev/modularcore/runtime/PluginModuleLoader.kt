package dev.modularcore.runtime

import android.content.Context
import dalvik.system.DexClassLoader
import dev.modularcore.api.IModule
import dev.modularcore.api.ModuleApi
import dev.modularcore.api.ModuleDescriptor
import java.io.File

/**
 * Loads verified plugin APK code into the host process.
 *
 * Plugin code is executable code and runs with the host app's process permissions.
 * Certificate matching is informational only; package integrity and Host API checks
 * are enforced by the host before this loader is called.
 */
class PluginModuleLoader(context: Context) {
    private val appContext = context.applicationContext
    private val optimizedRoot = File(appContext.codeCacheDir, "plugin-dex").apply { mkdirs() }

    fun load(
        apkFile: File,
        descriptor: ModuleDescriptor,
        entryClassName: String
    ): IModule {
        require(apkFile.isFile && apkFile.length() > 0L) { "Plugin APK is missing or empty" }
        require(descriptor.hostApiVersion == ModuleApi.VERSION) { "Incompatible Host API version" }
        require(entryClassName.matches(ENTRY_CLASS_PATTERN)) { "Invalid plugin entry class" }

        val optimizedDir = File(optimizedRoot, descriptor.id).apply { mkdirs() }
        val nativeLibraryDir = File(appContext.filesDir, "modules/${descriptor.id}/lib")
        val loader = DexClassLoader(
            apkFile.absolutePath,
            optimizedDir.absolutePath,
            nativeLibraryDir.absolutePath,
            IModule::class.java.classLoader
        )
        val instance = loader.loadClass(entryClassName)
            .getDeclaredConstructor()
            .newInstance()
        require(instance is IModule) { "Plugin entry class must implement IModule" }
        require(instance.descriptor == descriptor) { "Plugin entry descriptor does not match module.json" }
        return instance
    }

    companion object {
        private val ENTRY_CLASS_PATTERN =
            Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")
    }
}
