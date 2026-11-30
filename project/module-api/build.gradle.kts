plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "dev.modularcore.api"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
}
kotlin { jvmToolchain(17) }
