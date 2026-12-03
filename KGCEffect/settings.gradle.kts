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

rootProject.name = "KGCEffect"

include(":app")
include(":core-glass-shader")
include(":core-storage")
include(":feature-launcher")
include(":feature-widgets")
include(":feature-controlcenter")
include(":feature-notifications")
include(":feature-overlay")
