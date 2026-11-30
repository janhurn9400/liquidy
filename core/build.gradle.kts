// Shared code for the app and the Liquidy plugins (docs/PLUGINS.md). Phase 1 (spike): only the plugin host hooks.
// Later phases move design/, motion/, glass/, tuning/, data/ and ui/common here.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.janhurn9400.liquidy.core"
    compileSdk = 37
    defaultConfig { minSdk = 33 }
    buildTypes { release { isMinifyEnabled = false } } // plugins link against these names (lockstep, docs/PLUGINS.md)
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

dependencies {
    api(platform(libs.compose.bom))
    api(libs.compose.runtime)
    api(libs.compose.ui)
}
