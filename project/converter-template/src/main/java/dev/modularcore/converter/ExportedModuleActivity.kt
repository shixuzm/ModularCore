package dev.modularcore.converter

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import dev.modularcore.api.IModule
import dev.modularcore.api.IModuleContext
import dev.modularcore.api.ModuleApi
import dev.modularcore.runtime.EmbeddedModulePackage
import dev.modularcore.runtime.ModuleManager
import dev.modularcore.runtime.PluginModuleLoader
import java.io.File

/**
 * Standalone runtime template.
 *
 * The final export pipeline must inject exactly one verified module.mcapp at
 * assets/embedded/module.mcapp and generate the final Android application identity.
 * This template intentionally does not claim to build or sign exported APKs itself.
 */
class ExportedModuleActivity : Activity(), IModuleContext {
    override val hostApiVersion: Int = ModuleApi.VERSION
    override val androidContext: android.content.Context get() = this

    private lateinit var moduleManager: ModuleManager
    private var activeModuleId: String? = null
    private var started = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        moduleManager = ModuleManager(this)
        val root = FrameLayout(this)
        setContentView(root)

        try {
            val payload = File(cacheDir, "embedded-module.mcapp")
            assets.open(EMBEDDED_PACKAGE_ASSET).use { input ->
                payload.outputStream().use { output -> input.copyTo(output) }
            }

            val extracted = File(filesDir, "exported-module").apply {
                check(!exists() || deleteRecursively()) { "Unable to clear old module data" }
            }
            val info = EmbeddedModulePackage.extract(payload, extracted)
            val apk = File(extracted, "module.apk")
            val module: IModule = PluginModuleLoader(this).load(
                apkFile = apk,
                descriptor = info.descriptor,
                entryClassName = info.entryClass
            )

            moduleManager.register(module)
            activeModuleId = info.descriptor.id
            moduleManager.create(info.descriptor.id)
            val content: View = moduleManager.createView(info.descriptor.id)
            root.addView(
                content,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            moduleManager.start(info.descriptor.id)
            started = true
        } catch (error: Exception) {
            root.removeAllViews()
            root.addView(TextView(this).apply {
                text = "无法启动内嵌模块：${error.message ?: error.javaClass.simpleName}"
                textSize = 16f
                setPadding(32, 32, 32, 32)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        val id = activeModuleId
        if (id != null && !started) {
            runCatching { moduleManager.start(id) }
                .onSuccess { started = true }
        }
    }

    override fun onStop() {
        stopModule()
        super.onStop()
    }

    override fun onDestroy() {
        activeModuleId?.let { id ->
            runCatching {
                if (started) {
                    moduleManager.stop(id)
                    started = false
                }
                moduleManager.destroy(id)
                moduleManager.unregister(id)
            }
        }
        super.onDestroy()
    }

    private fun stopModule() {
        val id = activeModuleId ?: return
        if (!started || isChangingConfigurations) return
        runCatching { moduleManager.stop(id) }
        started = false
    }

    companion object {
        private const val EMBEDDED_PACKAGE_ASSET = "embedded/module.mcapp"
    }
}
