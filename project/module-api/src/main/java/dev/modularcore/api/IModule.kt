package dev.modularcore.api

import android.view.View

/**
 * In-process plugin contract. Implementations are loaded from a verified module APK
 * by the host ClassLoader and render their UI inside the host Activity.
 */
interface IModule {
    val descriptor: ModuleDescriptor
    fun onCreate(context: IModuleContext)
    fun createView(): View
    fun onStart()
    fun onStop()
    fun onDestroy()
}
