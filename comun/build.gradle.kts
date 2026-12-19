// Lo que comparten todas las aplicaciones de Android: pantallas, puente entre ellas y acceso al sistema.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.suite"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 31 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

// Las mismas pantallas que el escritorio.
androidComponents { onVariants { v -> v.sources.kotlin?.addStaticSourceDirectory(rootProject.file("ui/src").path) } }

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    api(project(":core"))
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    api(platform("androidx.compose:compose-bom:2025.04.01"))
    api("androidx.compose.ui:ui")
    api("androidx.compose.material3:material3")
    api("androidx.activity:activity-compose:1.10.1")
    api("androidx.core:core-ktx:1.16.0")
}
