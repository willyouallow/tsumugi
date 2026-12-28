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

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "Tsumugi"

include(":app")

include(":core:model")
include(":core:nlp")
include(":core:knowledge")
include(":core:dictionary")
include(":core:anki")
include(":core:ai")
include(":core:audio")
include(":core:ocr")
include(":core:sync")
include(":core:designsystem")

include(":feature:library")
include(":feature:reader")
include(":feature:manga")
include(":feature:video")
include(":feature:srs")
include(":feature:kanji")
include(":feature:grammar")
include(":feature:drills")
include(":feature:dictionary")
include(":feature:progress")
