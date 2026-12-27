import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipFile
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
    "proveedores" to "Proveedores", "inventario" to "Inventario", "fiscal" to "Fiscal", "nominas" to "Nóminas", "navegador" to "Navegador", "multimedia" to "Multimedia", "proyectos" to "Proyectos",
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
        // Node y sus bibliotecas ya vienen sin símbolos: que nadie los toque.
        jniLibs { useLegacyPackaging = true; keepDebugSymbols += setOf("**/libnode_exec.so", "**/libtx_*.so") }
        resources { excludes += setOf("META-INF/NOTICE.md", "META-INF/LICENSE.md", "META-INF/DEPENDENCIES") }
    }
    if (project.hasProperty("prueba")) rootProject.file("herramientas/prueba_android").let { d ->
        sourceSets["release"].manifest.srcFile(File(d, "AndroidManifest.xml"))
        sourceSets["release"].res.srcDir(File(d, "res"))
    }
    // Agente enseña todos los avatares; las demás, solo el suyo.
    sourceSets["asistente"].assets.srcDir(rootProject.file("avatares"))
    sourceSets["asistente"].assets.srcDir(file("build/freellmapi/assets"))
    sourceSets["asistente"].jniLibs.srcDir(file("build/freellmapi/lib"))
    piezas.keys.filter { it != "asistente" }.forEach { sourceSets[it].assets.srcDir(file("build/avatares/$it")) }
    androidResources { ignoreAssetsPattern = "!animations:!avatar.webp:!avatar.json" }
    lint { checkReleaseBuilds = false }
}

val avatares = piezas.keys.filter { it != "asistente" }.map { id ->
    tasks.register<Sync>("avatar${id.replaceFirstChar(Char::uppercase)}") { from(rootProject.file("avatares")) { include("$id/cuadros/**") }; into(layout.buildDirectory.dir("avatares/$id")) }
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach { dependsOn(avatares) }

/**
 * FreeLLMAPI y Node para Android, tal como los publica el proyecto Freellmapi-apk. Van solo dentro de Agente.
 * Para actualizarlos, publica allí una versión nueva y cambia aquí la versión y las sumas.
 */
val freellmapi = tasks.register("freellmapi") {
    val version = "0.16.55-android.2"
    val sumas = mapOf(
        "arm64-v8a" to "b1429339c97d45371aa5b4cbfb047776d8c450100ceebc04d966b1cd65d25035",
        "x86_64" to "a4bbb5881259a277b6e53a6e92ceb1ccf752e4b015e48b223bace171c9c8ba35",
    )
    val arq = abi
    val destino = layout.buildDirectory.dir("freellmapi")
    inputs.property("version", version)
    inputs.property("abi", arq)
    outputs.dir(destino)
    doLast {
        val d = destino.get().asFile
        d.deleteRecursively()
        val suma = sumas[arq] ?: throw GradleException("No hay FreeLLMAPI para $arq")
        val apk = File(temporaryDir, "freellmapi.apk")
        URI("https://github.com/JosebaMuro/Freellmapi-apk/releases/download/v$version/FreeLLMAPI-$version-$arq.apk").toURL().openStream().use { e -> apk.outputStream().use { e.copyTo(it) } }
        val real = MessageDigest.getInstance("SHA-256").digest(apk.readBytes()).joinToString("") { "%02x".format(it) }
        if (real != suma) throw GradleException("FreeLLMAPI-$version-$arq.apk no coincide con su suma: $real")
        ZipFile(apk).use { z ->
            fun sacar(entrada: String, a: File) {
                a.parentFile.mkdirs()
                z.getInputStream(z.getEntry(entrada) ?: throw GradleException("A FreeLLMAPI le falta $entrada")).use { e -> a.outputStream().use { e.copyTo(it) } }
            }
            for (n in listOf("server.zip", "server.version", "cacert.pem")) sacar("assets/$n", File(d, "assets/freellmapi/$n"))
            sacar("assets/nodelibs/$arq.txt", File(d, "assets/freellmapi/nodelibs.txt"))
            z.entries().asSequence().filter { it.name.startsWith("lib/$arq/") && it.name.endsWith(".so") }.toList().forEach { sacar(it.name, File(d, "lib/$arq/" + it.name.substringAfterLast('/'))) }
        }
        apk.delete()
    }
}
tasks.matching { it.name.startsWith("mergeAsistente") && (it.name.endsWith("Assets") || it.name.endsWith("JniLibFolders")) }.configureEach { dependsOn(freellmapi) }

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":comun"))
    "asistenteImplementation"("com.google.ai.edge.litertlm:litertlm-android:0.20.0")
    "navegadorImplementation"("org.mozilla.geckoview:geckoview-$abi:162.0.20261214154921") // el motor de Firefox
    "multimediaImplementation"("androidx.media3:media3-transformer:1.10.1")
}
