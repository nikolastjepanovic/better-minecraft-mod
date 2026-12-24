plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
}

val modVersion = providers.gradleProperty("mod_version").get()
val minecraftVersion = providers.gradleProperty("minecraft_version").get()
version = modVersion
base.archivesName = "better-minecraft-mod"

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("fabric_loader").get()}")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java.toolchain.languageVersion = JavaLanguageVersion.of(25)

tasks {
    withType<JavaCompile>().configureEach {
        options.release = 25
        options.encoding = "UTF-8"
    }

    withType<Jar>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }

    jar { from("LICENSE") }

    processResources {
        val values = mapOf("version" to modVersion, "range" to providers.gradleProperty("minecraft_range").get())
        inputs.properties(values)
        filesMatching("fabric.mod.json") { expand(values) }

        // The resource pack with the textures
        from("src/pack") { into("pack") }
        // The furniture, with ${wood} in place of every wood
        from("src/furniture") { into("furniture") }
    }

    test { useJUnitPlatform() }
}

// Plays the game for real, see PlayTest.java
val playtest by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
}
val playTestFolder = layout.buildDirectory.dir("playtest").get().asFile
loom.runs.create("playTest") {
    client()
    source(playtest)
    runDirectory = playTestFolder
}
val preparePlayTest by tasks.registering {
    val folder = playTestFolder
    doLast {
        folder.deleteRecursively()
        folder.mkdirs()
        // Skip first-start questions, keep running in the background, stay quiet
        folder.resolve("options.txt").writeText(
            "onboardAccessibility:false\npauseOnLostFocus:false\ntutorialStep:none\nskipMultiplayerWarning:true\n" +
                "renderDistance:4\nsimulationDistance:5\nsoundCategory_master:0.0\nfullscreen:false\n")
    }
}
tasks.matching { it.name == "runPlayTest" }.configureEach {
    dependsOn(preparePlayTest)
    (this as JavaExec).isIgnoreExitValue = true
    val result = playTestFolder.resolve("result.txt")
    doLast {
        val text = if (result.exists()) result.readText() else "the game stopped early"
        if (text != "OK") throw GradleException("Play test: $text")
    }
}
tasks.register("playTest") {
    group = "verification"
    description = "Opens the game, creates a world and trades in it"
    dependsOn("runPlayTest")
}
