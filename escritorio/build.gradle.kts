import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

val numero = rootProject.file("VERSION").readText().trim()

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    sourceSets["main"].kotlin.srcDir(rootProject.file("ui/src")) // las mismas pantallas que Android
}
sourceSets["main"].resources.srcDir(rootProject.file("avatares"))
tasks.processResources {
    val datos = mapOf("version" to numero)
    inputs.properties(datos)
    exclude("*/animations/**")
    filesMatching("version.txt") { expand(datos) }
}

dependencies {
    implementation(project(":core"))
    implementation("org.json:json:20240303")
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
}

compose.desktop {
    application {
        mainClass = "app.suite.escritorio.MainKt"
        jvmArgs += listOf("-Xmx768m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-Dfile.encoding=UTF-8", "-Dsun.jnu.encoding=UTF-8")
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Msi)
            modules("java.naming", "java.net.http", "jdk.crypto.ec", "jdk.unsupported")
            packageName = "Suite"
            packageVersion = numero
            description = "Suite de oficina con asistente de IA"
            vendor = "JosebaMuro"
            licenseFile.set(rootProject.file("LICENSE"))
            linux { packageName = "suite"; shortcut = true; menuGroup = "Office"; debMaintainer = "JosebaMuro@users.noreply.github.com"; iconFile.set(project.file("iconos/suite.png")) }
            windows { menuGroup = "Suite"; shortcut = true; menu = true; perUserInstall = true; upgradeUuid = "6f0b2a5e-5a3c-4f0e-9a57-2d7c1f6b8e11"; iconFile.set(project.file("iconos/suite.ico")) }
        }
    }
}
