plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val sharedKeystoreFile = System.getenv("MODULARCORE_KEYSTORE_FILE")
val sharedKeystorePassword = System.getenv("MODULARCORE_KEYSTORE_PASSWORD")
val sharedKeyAlias = System.getenv("MODULARCORE_KEY_ALIAS")
val sharedKeyPassword = System.getenv("MODULARCORE_KEY_PASSWORD")
val useSharedSigning = listOf(
    sharedKeystoreFile,
    sharedKeystorePassword,
    sharedKeyAlias,
    sharedKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "dev.modularcore.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.modularcore.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.5.0"
    }

    signingConfigs {
        if (useSharedSigning) {
            create("shared") {
                storeFile = file(requireNotNull(sharedKeystoreFile))
                storePassword = requireNotNull(sharedKeystorePassword)
                keyAlias = requireNotNull(sharedKeyAlias)
                keyPassword = requireNotNull(sharedKeyPassword)
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (useSharedSigning) {
                signingConfig = signingConfigs.getByName("shared")
            }
        }
    }
}

dependencies {
    implementation(project(":module-api"))
    implementation(project(":module-runtime"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.10.0")
}
kotlin { jvmToolchain(17) }
