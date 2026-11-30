// Notification Center plugin (docs/PLUGINS.md). Compiled against the app's own release classes (lockstep: app and
// plugin always come from the same build, release builds are not minified), so it calls any app class directly.
// Release: ./gradlew :plugin-nc:pluginZip → build/plugin/liquidy-nc.zip. Debug app builds compile these sources in
// directly (app/build.gradle.kts), so day-to-day work on the NC doesn't need this module.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.janhurn9400.liquidy.plugins.nc"
    compileSdk = 37
    defaultConfig { minSdk = 33 }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

// The app's own classes + R are added per variant by gradle/plugin-zip.gradle.kts (debug ↔ debug, release ↔ release).
dependencies {
    compileOnly(project(":core"))
    // same libraries as the app, compile-only: at runtime they come from the app
    compileOnly(libs.core.ktx)
    compileOnly(libs.activity.compose)
    compileOnly(platform(libs.compose.bom))
    compileOnly(libs.compose.ui)
    compileOnly(libs.compose.ui.graphics)
    compileOnly(libs.compose.foundation)
    compileOnly(libs.compose.material3)
    compileOnly(libs.backdrop)
    compileOnly(libs.kyant.shapes)
}

extra["pluginId"] = "nc"
extra["pluginEntry"] = "io.github.janhurn9400.liquidy.ui.notifications.NotificationCenterPlugin"
apply(from = rootProject.file("gradle/plugin-zip.gradle.kts"))
