import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val compilacion = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
val rutaClave: String? = System.getenv("CLAVE_FIRMA")?.takeIf { file(it).exists() }

android {
    namespace = "app.suite"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.suite"
        minSdk = 31 // Android 12: hace falta para saber qué chip lleva el móvil (Build.SOC_MODEL)
        targetSdk = 35
        versionCode = compilacion
        ndk { abiFilters += "arm64-v8a" }
        versionName = "0.1.$compilacion"
    }

    signingConfigs {
        if (rutaClave != null) create("suite") {
            storeFile = file(rutaClave)
            storePassword = System.getenv("CLAVE_FIRMA_PASSWORD")
            keyAlias = "suite"
            keyPassword = System.getenv("CLAVE_FIRMA_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            // Sin la clave propia se firma con la de depuración, para poder probar el APK.
            signingConfig = signingConfigs.getByName(if (rutaClave != null) "suite" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    packaging {
        jniLibs { useLegacyPackaging = true } // el motor carga sus bibliotecas desde nativeLibraryDir
    }
    sourceSets["main"].assets.srcDir(rootProject.file("avatares"))
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core"))
    // Motor local: el mismo, y en la misma versión, que facturas-ia
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
}
