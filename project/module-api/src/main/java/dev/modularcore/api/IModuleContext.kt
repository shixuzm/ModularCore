package dev.modularcore.api

import android.content.Context

/** Host capabilities exposed to an in-process plugin. */
interface IModuleContext {
    val hostApiVersion: Int
    val androidContext: Context
}
