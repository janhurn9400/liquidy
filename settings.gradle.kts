pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.10.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "iOSHomeLauncher"
include(":app")
include(":hiddenapi")
include(":core") // shared code + plugin host hooks (docs/PLUGINS.md)
include(":plugin-test") // phase-1 spike plugin, built only as a signed ZIP, never bundled into the app
include(":plugin-nc") // Notification Center plugin
include(":plugin-cc") // Control Center plugin
include(":plugin-vol") // Volume plugin (bar beside the volume buttons)
include(":notiftest") // separate test app that posts notifications for the Notification Center
