pluginManagement {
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

rootProject.name = "amuka"

include(":app")
include(":core:common")
include(":core:data")
include(":core:designsystem")
include(":feature:alarm")
include(":feature:routine")
include(":feature:missions")
include(":feature:missions-vision")
include(":feature:setup")
include(":feature:history")
include(":feature:settings")
include(":spikes")
include(":checks")
