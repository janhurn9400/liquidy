// Phase-1 spike plugin (docs/PLUGINS.md). Never bundled into the app: ./gradlew :plugin-test:pluginZip builds a signed
// ZIP that the app downloads and loads with DexClassLoader. Everything it uses (Compose, Kotlin, :core) comes from the
// app at runtime, hence compileOnly.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.janhurn9400.liquidy.plugins.test"
    compileSdk = 37
    defaultConfig { minSdk = 33 }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

dependencies {
    compileOnly(project(":core"))
    compileOnly(platform(libs.compose.bom))
    compileOnly(libs.compose.foundation)
}

extra["pluginId"] = "test"
extra["pluginEntry"] = "io.github.janhurn9400.liquidy.plugins.test.TestPlugin"
apply(from = rootProject.file("gradle/plugin-zip.gradle.kts"))
