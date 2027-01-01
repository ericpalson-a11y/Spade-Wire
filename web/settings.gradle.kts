// The browser version is its own Gradle build so the Android build never has to load it.
// Run it from the repository root with: ./gradlew -p web <task>
pluginManagement {
  repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositories {
    google()
    mavenCentral()
  }
  versionCatalogs { create("libs") { from(files("../gradle/libs.versions.toml")) } }
}

rootProject.name = "spade-and-wire-web"
