pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "buildbook"

// Uses the Bookbinder and Stashbook in the folders next to this one instead of released versions: ./gradlew build -PlocalBookbinder
if (providers.gradleProperty("localBookbinder").isPresent) {
    includeBuild("../bookbinder")
    includeBuild("../stashbook")
}
