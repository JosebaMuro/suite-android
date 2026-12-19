pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("androidx.*"); includeGroupByRegex("com\\.google.*") } }
    }
    plugins {
        id("com.android.application") version "8.9.1"
        id("org.jetbrains.kotlin.android") version "2.4.0"
        id("org.jetbrains.kotlin.jvm") version "2.4.0"
        id("org.jetbrains.kotlin.plugin.compose") version "2.4.0"
        id("org.jetbrains.compose") version "1.11.1"
    }
}
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("androidx.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("org\\.chromium.*") } }
        maven("https://maven.mozilla.org/maven2/") { content { includeGroup("org.mozilla.geckoview") } }
    }
}

rootProject.name = "suite-android"
include(":core", ":escritorio")
// La app Android solo se configura donde está el SDK (GitHub Actions o Android Studio).
if (System.getenv("ANDROID_HOME") != null || file("local.properties").exists()) include(":app")
