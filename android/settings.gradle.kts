pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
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
    // Route JitPack-only groups directly to JitPack. This avoids Maven Central
    // rate limits from blocking resolution before Gradle reaches the correct host.
    maven("https://jitpack.io") {
      content {
        includeGroup("com.github.TeamNewPipe")
        includeGroup("com.github.styropyr0")
      }
    }
    mavenCentral {
      content {
        excludeGroup("com.github.TeamNewPipe")
        excludeGroup("com.github.styropyr0")
      }
    }
  }
}

rootProject.name = "VYORA"

include(":app")
