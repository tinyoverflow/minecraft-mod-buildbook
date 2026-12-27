plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
    id("com.modrinth.minotaur") version "2.10.0"
}

// Version, changelog and Modrinth, the same for all mods. Uses the folder next to this one if it is there.
val common = file("../common/gradle").takeIf { it.isDirectory }?.path
    ?: "https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-common/${providers.gradleProperty("common_version").get()}/gradle"
apply(from = "$common/mod.gradle")

loom {
    mods { create("buildbook") { sourceSet(sourceSets["main"]) } }
}

fabricApi {
    configureTests {
        createSourceSet = true
        modId = "buildbook-gametest"
        enableGameTests = false
        enableClientGameTests = true
    }
}

fun prop(name: String) = providers.gradleProperty(name).get()

repositories {
    mavenLocal { content { includeGroup("me.tinyoverflow") } }
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
        filter { includeGroup("maven.modrinth") }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${prop("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${prop("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${prop("fabric_api_version")}")

    val bookbinder = "me.tinyoverflow:bookbinder:${prop("bookbinder_version")}"
    implementation(bookbinder)
    include(bookbinder)

    // Both are optional. The game starts without Stashbook with -PwithoutStashbook, and with Litematica with -PwithLitematica.
    // The jar, because the folders with the classes do not say that some are only for the client.
    val stashbook = dependencies.create("me.tinyoverflow:stashbook:${prop("stashbook_version")}") as ExternalModuleDependency
    stashbook.attributes { attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR)) }
    compileOnly(stashbook)
    "gametestCompileOnly"(stashbook)
    if (!providers.gradleProperty("withoutStashbook").isPresent) runtimeOnly(stashbook)
    for (mod in listOf("litematica", "malilib")) {
        val file = "maven.modrinth:$mod:${prop("${mod}_version")}"
        compileOnly(file)
        "gametestCompileOnly"(file)
        if (providers.gradleProperty("withLitematica").isPresent) runtimeOnly(file)
    }

    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
}

tasks.processResources {
    val version = project.version.toString()
    val bookbinder = prop("bookbinder_version")
    inputs.property("version", version)
    inputs.property("bookbinder", bookbinder)
    filesMatching("fabric.mod.json") { expand("version" to version, "bookbinder" to bookbinder) }
}

tasks.jar { from("COPYING", "COPYING.LESSER") }

tasks.test { useJUnitPlatform() }
