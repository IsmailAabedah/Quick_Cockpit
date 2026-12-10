pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    // Prefer Google's Maven Central mirror to reduce CI failures caused by
    // transient Maven Central rate limits (HTTP 429). Keep Maven Central as
    // a fallback for artifacts not present on the mirror.
    maven {
      name = "GoogleMavenCentralMirror"
      url = uri("https://maven-central.storage-download.googleapis.com/maven2")
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    // The same mirror is used for normal dependencies, not only Robolectric.
    maven {
      name = "GoogleMavenCentralMirror"
      url = uri("https://maven-central.storage-download.googleapis.com/maven2")
    }
    mavenCentral()
  }
}

rootProject.name = "Quick Cockpit"

include(":app")
