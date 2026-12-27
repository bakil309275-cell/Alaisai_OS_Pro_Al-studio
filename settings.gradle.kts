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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "AlaisaiOSPro"

include(":app")
include(":core:design")
include(":core:security")
include(":core:network")
include(":core:database")
include(":core:media")
include(":feature:feed")
include(":feature:wallet")
include(":feature:owner")
include(":feature:explorer")
include(":feature:addons")
include(":feature:sync")
include(":feature:compat-runtime")
