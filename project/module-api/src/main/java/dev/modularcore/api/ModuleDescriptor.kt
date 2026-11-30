package dev.modularcore.api

data class ModuleDescriptor(
    val id: String,
    val version: String,
    val displayName: String,
    val hostApiVersion: Int
)
