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

rootProject.name = "MailWail"

// Pure Kotlin rules engine, tested on its own (cd core && ../gradlew test).
includeBuild("core")
include(":app")
// Tests only: a stand-in for Gmail on the CI emulator. Never released.
include(":fakegmail")
