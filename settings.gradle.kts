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
  }
}

rootProject.name = "InkVault"

include(":app")
include(":core-common")
include(":core-design-system")
include(":core-database")
include(":core-security")
include(":core-storage")
include(":core-backup")
include(":feature-library")
include(":feature-editor")
include(":feature-reader")
include(":feature-cover")
include(":feature-pdf")
include(":feature-capture")
include(":feature-search")
include(":feature-templates")
include(":feature-settings")
include(":feature-account")
include(":feature-cloud")
include(":feature-devices")
include(":feature-import")
include(":feature-ocr")
include(":feature-diagnostics")
include(":feature-publish")

