plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "dev.modularcore.runtime"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
}
dependencies {
    implementation(project(":module-api"))
}
kotlin { jvmToolchain(17) }
