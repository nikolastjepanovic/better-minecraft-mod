stonecutter active "26.4.1"

val modVersion = Regex("mod\\.version = \"(.+)\"").find(file("stonecutter.properties.toml").readText())!!.groupValues[1]

val nestedJars = configurations.dependencyScope("nestedJars")
val nestedJarFiles = configurations.resolvable("nestedJarFiles") { extendsFrom(nestedJars.get()) }

dependencies {
    for (version in stonecutter.versions) {
        add(nestedJars.name, project(mapOf("path" to ":${version.project}", "configuration" to "nestedJar")))
    }
}

/**
 * The file players download. It contains one small mod per Minecraft range, and Fabric Loader
 * loads only the one that matches the running game.
 */
val universalJar = tasks.register<Jar>("universalJar") {
    group = "build"
    description = "Packs the builds for all Minecraft versions into one jar"
    archiveBaseName = "better-minecraft-mod"
    archiveVersion = modVersion
    destinationDirectory = layout.buildDirectory.dir("libs")
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true

    val names = stonecutter.versions.map { "better-minecraft-mod-mc${it.project}-$modVersion.jar" }
    val values = mapOf("version" to modVersion, "jars" to names.joinToString(",\n    ") { "{ \"file\": \"META-INF/jars/$it\" }" })
    inputs.properties(values)
    from("src/universal") { filesMatching("fabric.mod.json") { expand(values) } }
    from("LICENSE")
    from(nestedJarFiles) { into("META-INF/jars") }
}

tasks.register("build") {
    group = "build"
    description = "Builds and tests everything"
    dependsOn(universalJar, stonecutter.versions.map { ":${it.project}:build" })
}
