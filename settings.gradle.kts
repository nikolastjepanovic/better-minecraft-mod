pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.kikugie.dev/releases")
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.10.1"
    // Picks the right Loom plugin for obfuscated (before 26.1) and unobfuscated Minecraft versions
    id("dev.kikugie.loom-back-compat") version "0.4.3"
    // Downloads the JDK that is needed to compile, if it is not installed
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

stonecutter {
    create(rootProject) {
        // Each entry is compiled once and covers the range given in stonecutter.properties.toml
        versions(
            "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.19.3", "1.19.4",
            "1.20.1", "1.20.6", "1.21.1", "1.21.4", "1.21.11", "26.1.2", "26.3", "26.4.1",
        )
        vcsVersion = "26.4.1"
    }
}

rootProject.name = "better-minecraft-mod"
