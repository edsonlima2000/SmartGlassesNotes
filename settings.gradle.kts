pluginManagement {
  repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins {
  id("org.gradle.toolchains.foojay-resolver-convention") version "0.10.0"
}

// Keep Gradle metadata outside OneDrive to avoid Windows synchronization locks.
gradle.startParameter.projectCacheDir =
    gradle.gradleUserHomeDir.resolve("project-caches/smartglassesnotes")

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "SmartGlassesNotes"
include(":app")
include(":whispercpp")
project(":whispercpp").projectDir =
    file("third_party/whisper.cpp/examples/whisper.android/lib")
