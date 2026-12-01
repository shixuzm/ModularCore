plugins {
    id("com.android.application")
}

android {
    namespace = "dev.modularcore.converter"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.modularcore.converter.template"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":module-api"))
    implementation(project(":module-runtime"))
}
