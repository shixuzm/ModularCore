plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.modularcore.module.ipctest"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.modularcore.module.ipctest"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }
}

kotlin {
    jvmToolchain(17)
}
