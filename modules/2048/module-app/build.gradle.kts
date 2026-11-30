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

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.modularcore.module.game2048"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.modularcore.module.game2048"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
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

kotlin {
    jvmToolchain(17)
}
