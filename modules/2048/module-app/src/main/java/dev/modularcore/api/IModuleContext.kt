package dev.modularcore.api

import android.content.Context

interface IModuleContext {
    val hostApiVersion: Int
    val androidContext: Context
}
