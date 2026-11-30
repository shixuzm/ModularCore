package dev.modularcore.api

import android.view.View

interface IModule {
    val descriptor: ModuleDescriptor
    fun onCreate(context: IModuleContext)
    fun createView(): View
    fun onStart()
    fun onStop()
    fun onDestroy()
}
