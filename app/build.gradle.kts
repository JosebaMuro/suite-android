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

/** Las aplicaciones del ecosistema: una por sección. El identificador es el de `Seccion`. */
val piezas = linkedMapOf(
    "asistente" to "Agente", "contactos" to "Contactos", "telefono" to "Teléfono", "correo" to "Correo", "documentos" to "Documentos", "facturacion" to "Facturación",
    "proveedores" to "Proveedores", "inventario" to "Inventario", "fiscal" to "Fiscal", "nominas" to "Nóminas", "navegador" to "Navegador", "multimedia" to "Multimedia",
)

android {
    namespace = "app.suite.pieza"
    compileSdk { version = release(37) { minorApiLevel = 2 } } // lo pide GeckoView

    defaultConfig {
        minSdk = 31 // Android 12: hace falta para saber qué chip lleva el móvil (Build.SOC_MODEL)
        targetSdk = 35
        versionCode = compilacion
        versionName = numero
        ndk { abiFilters += abi }
    }

    flavorDimensions += "pieza"
    productFlavors {
        piezas.forEach { (id, nombre) ->
            create(id) {
                dimension = "pieza"
                applicationId = "app.suite.$id"
                resValue("string", "app_name", nombre)
                // Solo Agente, que habla con modelos de tu red, y el Navegador admiten conexiones sin cifrar.
                // Cada una conserva solo lo que ella busca por su nombre.
                if (id == "correo") proguardFile("reglas-correo.pro")
                if (id == "asistente") proguardFile("reglas-agente.pro")
                manifestPlaceholders["claro"] = (id == "asistente" || id == "navegador").toString()
            }
        }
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
            isMinifyEnabled = true // quita lo que cada aplicación no usa
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "reglas.pro")
            // Sin la clave propia se firman con la de depuración: todas con la misma, que es lo que deja que se hablen.
            signingConfig = signingConfigs.getByName(if (rutaClave != null) "suite" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; resValues = true }
    packaging {
        // Comprimidas dentro del APK: se descarga menos, y el motor las carga desde nativeLibraryDir.
        jniLibs { useLegacyPackaging = true }
        resources { excludes += setOf("META-INF/NOTICE.md", "META-INF/LICENSE.md", "META-INF/DEPENDENCIES") }
    }
    if (project.hasProperty("prueba")) rootProject.file("herramientas/prueba_android").let { d ->
        sourceSets["release"].manifest.srcFile(File(d, "AndroidManifest.xml"))
        sourceSets["release"].res.srcDir(File(d, "res"))
    }
    // Agente enseña todos los avatares; las demás, solo el suyo.
    sourceSets["asistente"].assets.srcDir(rootProject.file("avatares"))
    piezas.keys.filter { it != "asistente" }.forEach { sourceSets[it].assets.srcDir(file("build/avatares/$it")) }
    androidResources { ignoreAssetsPattern = "!animations:!avatar.webp:!avatar.json" }
    lint { checkReleaseBuilds = false }
}

val avatares = piezas.keys.filter { it != "asistente" }.map { id ->
    tasks.register<Sync>("avatar${id.replaceFirstChar(Char::uppercase)}") { from(rootProject.file("avatares")) { include("$id/cuadros/**") }; into(layout.buildDirectory.dir("avatares/$id")) }
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach { dependsOn(avatares) }

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":comun"))
    "asistenteImplementation"("com.google.ai.edge.litertlm:litertlm-android:0.20.0")
    "navegadorImplementation"("org.mozilla.geckoview:geckoview-$abi:162.0.20261214154921") // el motor de Firefox
    "multimediaImplementation"("androidx.media3:media3-transformer:1.10.1")
}
