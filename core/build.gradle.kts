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
