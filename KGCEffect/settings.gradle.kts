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
// Phase 2: include(":feature-widgets")
// Phase 3: include(":feature-overlay")
