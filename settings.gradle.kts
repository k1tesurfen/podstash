pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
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

rootProject.name = "podstash"

include(":app")
include(":core:model")
include(":core:data")
include(":core:feed")
include(":core:playback")
include(":core:designsystem")
include(":core:testing")
