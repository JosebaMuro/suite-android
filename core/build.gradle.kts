import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { id("org.jetbrains.kotlin.jvm") }

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    // JavaMail en su versión para Android, que también funciona en el escritorio.
    api("com.sun.mail:android-mail:1.6.7")
    api("com.sun.mail:android-activation:1.6.7")
    // Android ya trae org.json; aquí solo hace falta para compilar y probar.
    compileOnly("org.json:json:20240303")
    testImplementation("org.json:json:20240303")
    testImplementation(kotlin("test"))
}

tasks.test { useJUnitPlatform() }

// Los datos sin conexion de un sistema, en volumenes .dat de 2 GB. Lo usa GitHub Actions al publicar:
//   ./gradlew :core:empaquetar -Psistema=windows-x64 -Pdestino=/ruta   (y -Psolo=dialogo,juegos para probar)
tasks.register<JavaExec>("empaquetar") {
    mainClass.set("app.suite.core.Empaquetador")
    classpath = sourceSets["test"].runtimeClasspath // lleva org.json, que Android trae de serie
    args(listOfNotNull(findProperty("sistema") as String? ?: "linux-x64", findProperty("destino") as String? ?: layout.buildDirectory.dir("datos").get().asFile.path, findProperty("solo") as String?))
}
