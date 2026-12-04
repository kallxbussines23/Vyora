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
    mavenCentral()
    maven("https://jitpack.io") {
      content {
        includeGroup("com.github.TeamNewPipe")
        includeGroup("com.github.styropyr0")
        includeGroup("com.github.styropyr0.PrismalAGSL")
      }
    }
  }
}

rootProject.name = "VYORA"

include(":app")
