buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        // Pin the Kotlin compiler used by AGP 9 built-in Kotlin support.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.20")
    }
}

plugins {
    id("com.android.application") version "9.3.1" apply false
    id("com.android.library") version "9.3.1" apply false
}
