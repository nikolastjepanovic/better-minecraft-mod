plugins {
    id("dev.kikugie.loom-back-compat")
}

val minecraftVersion = sc.current.version
val modVersion: String = sc.properties["mod.version"]
version = modVersion
base.archivesName = "better-minecraft-mod-mc$minecraftVersion"

// The bytecode level each Minecraft version runs on. Everything is compiled by one JDK.
val javaRelease = when {
    sc.current.parsed >= "26.1" -> 25
    sc.current.parsed >= "1.20.5" -> 21
    sc.current.parsed >= "1.18" -> 17
    sc.current.parsed >= "1.17" -> 16
    else -> 8
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    loomx.applyMojangMappings()
    modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java.toolchain.languageVersion = JavaLanguageVersion.of(25)

tasks {
    withType<JavaCompile>().configureEach {
        options.release = javaRelease
        options.encoding = "UTF-8"
        options.compilerArgs.add("-Xlint:-options")
    }

    processResources {
        val values = mapOf(
            // Every build has its own id, because one jar contains all of them
            "id" to "better-minecraft-mod-mc" + minecraftVersion.replace('.', '-'),
            "version" to modVersion,
            "range" to sc.properties["mod.minecraft"],
            "java" to javaRelease.toString(),
        )
        inputs.properties(values)
        filesMatching(listOf("fabric.mod.json", "*.mixins.json")) { expand(values) }

        // The resource pack with the textures. Its folder is separate to keep paths short enough for Windows.
        from(rootProject.file("src/pack")) {
            into("pack")
            // Newer versions choose the model by the item itself and do not need changed vanilla models
            if (sc.current.parsed >= "1.21.2") exclude("assets/minecraft/models/**")
            if (sc.current.parsed < "1.16") exclude("**/netherite_*")
        }
    }

    // The tests cover only version-independent code, so running them once is enough
    named<JavaCompile>("compileTestJava") { enabled = sc.current.isActive }
    test {
        enabled = sc.current.isActive
        useJUnitPlatform()
    }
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
    javaLauncher = javaToolchains.launcherFor {
        languageVersion = JavaLanguageVersion.of(if (javaRelease <= 17) 17 else 25)
    }
}
tasks.register("playTest") {
    group = "verification"
    description = "Opens the game, creates a world and trades in it"
    dependsOn("runPlayTest")
}

// Hands the finished jar to the root project, which packs all versions into one file
val nestedJar by configurations.consumable("nestedJar")
artifacts.add(nestedJar.name, loomx.modJar.flatMap { it.archiveFile }) { builtBy(loomx.modJar) }
