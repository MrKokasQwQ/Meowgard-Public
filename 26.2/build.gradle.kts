plugins {
    id("net.fabricmc.fabric-loom") version "1.17.19"
}

group = project.property("maven_group").toString()
version = project.property("mod_version").toString()
base { archivesName.set("${project.property("archives_base_name")}-mc${project.property("minecraft_version")}") }

repositories {
    maven("https://maven-central.storage-download.googleapis.com/maven2")
    maven("https://repo1.maven.org/maven2")
    exclusiveContent {
        forRepository { maven("https://maven.fabricmc.net") }
        filter { includeGroup("net.fabricmc"); includeGroup("net.fabricmc.fabric-api") }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${project.property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${project.property("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${project.property("fabric_version")}")
}

tasks.withType<JavaCompile>().configureEach { options.release.set(25); options.encoding = "UTF-8" }
java { sourceCompatibility = JavaVersion.VERSION_25; targetCompatibility = JavaVersion.VERSION_25 }

tasks.processResources {
    inputs.property("version", version)
    filesMatching("fabric.mod.json") { expand("version" to version) }
}

// Client test (only for checking the mod here; its own source set, never in the jar)
fabricApi {
    configureTests {
        createSourceSet = true
        modId = "meowguard-test"
        enableGameTests = false
        enableClientGameTests = true
        eula = true
    }
}

// Reproducible jars: no file dates, fixed file order, so building this source gives the same bytes as the release
// (compare with the SHA-256 in the release notes; see BUILDING.md).
tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
