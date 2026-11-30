package dev.modularcore.api

interface IModule {
    val descriptor: ModuleDescriptor
    fun onCreate(context: IModuleContext)
    fun onStart()
    fun onStop()
    fun onDestroy()
}
