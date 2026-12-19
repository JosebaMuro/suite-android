import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val numero = rootProject.file("VERSION").readText().trim()
// arm64-v8a es la de los móviles; x86_64 solo se usa para probar en el emulador.
val abi = (project.findProperty("abi") as String?) ?: "arm64-v8a"
val compilacion = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
val rutaClave: String? = System.getenv("CLAVE_FIRMA")?.takeIf { file(it).exists() }

android {
    namespace = "app.suite"
    compileSdk { version = release(37) { minorApiLevel = 2 } } // lo pide GeckoView

    defaultConfig {
        applicationId = "app.suite"
        minSdk = 31 // Android 12: hace falta para saber qué chip lleva el móvil (Build.SOC_MODEL)
        targetSdk = 35
        versionCode = compilacion
        ndk { abiFilters += abi }
        versionName = numero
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
        // Comprimidas dentro del APK: se descarga menos, y el motor las carga desde nativeLibraryDir.
        jniLibs { useLegacyPackaging = true }
        resources { excludes += setOf("META-INF/NOTICE.md", "META-INF/LICENSE.md", "META-INF/DEPENDENCIES") }
    }
    sourceSets["main"].assets.srcDir(rootProject.file("avatares"))
    sourceSets["main"].kotlin.srcDir(rootProject.file("ui/src")) // las mismas pantallas que el escritorio
    androidResources { ignoreAssetsPattern = "!animations" }
    lint { checkReleaseBuilds = false }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core"))
    // Motor local: el mismo, y en la misma versión, que facturas-ia
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.20.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("org.mozilla.geckoview:geckoview-$abi:162.0.20261214154921") // el motor de Firefox
    implementation("androidx.media3:media3-transformer:1.10.1")
}
