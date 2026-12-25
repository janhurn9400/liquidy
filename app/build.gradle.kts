plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.janhurn9400.liquidy"
    compileSdk = 37

    defaultConfig {
        // the Depth Effect's model runtime ships native code: phones and the 64-bit emulator, no 32-bit x86
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        applicationId = "io.github.janhurn9400.liquidy"
        // 33: RenderEffect blur (31) + AGSL RuntimeShader (33), see docs/ARCHITECTURE.md
        minSdk = 33
        targetSdk = 36
        versionCode = 26
        versionName = "0.15.1"
    }

    // the phone test build only needs the phone's processor (≈ 9 MB smaller)
    if (findProperty("bundleRelease") != null) defaultConfig.ndk.abiFilters.retainAll(setOf("arm64-v8a"))

    // the model runtime is large: keep native libraries compressed inside the APK
    packaging.jniLibs.useLegacyPackaging = true

    buildTypes {
        debug {
            buildConfigField("boolean", "PLUGIN_TEST_KEY", "true")
        }
        release {
            // Plugins signed with the public TEST key (tools/plugin-keys) are refused unless built with -PpluginTestKey
            buildConfigField("boolean", "PLUGIN_TEST_KEY", (findProperty("pluginTestKey") != null).toString())
            isMinifyEnabled = false
            // Published APKs are release builds (AOT-optimised, much smoother than debug: ~40 % → ~9 % janky frames when
            // pulling down search on a Snapdragon 780G). Signed with the same key as the earlier debug releases so they
            // install over existing installs without losing the layout.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Liquidy plugins (docs/PLUGINS.md): debug builds compile the plugin sources straight into the app (edit → build →
    // install as before); release builds leave them out and download them as signed ZIPs. -PbundlePlugins=false
    // builds a debug app without them (to test the download path). -Pplay: Play Store build — Play forbids
    // downloading code, so the plugins are compiled in (also in release) and Settings › Plugins only switches them.
    val play = findProperty("play") != null
    defaultConfig.buildConfigField("boolean", "PLAY", play.toString())
    val pluginSources = listOf("../plugin-nc/src/main/java", "../plugin-cc/src/main/java", "../plugin-vol/src/main/java")
    // Play: no in-app APK updates → drop REQUEST_INSTALL_PACKAGES (Play restricts it) via an overlay manifest
    if (play) sourceSets.getByName("release").manifest.srcFile("src/play/AndroidManifest.xml")
    if (play) pluginSources.forEach { sourceSets.getByName("main").kotlin.srcDir(it) }
    // -PbundleRelease: a test build that runs as fast as a published one (not debuggable) but has the plugins inside
    else if (findProperty("bundleRelease") != null) pluginSources.forEach { sourceSets.getByName("release").kotlin.srcDir(it) }
    if (!play && (findProperty("bundlePlugins") as String?)?.toBoolean() != false) {
        pluginSources.forEach { sourceSets.getByName("debug").kotlin.srcDir(it) }
        // "Glass Art" (README artwork with the Notification Center's glass clock) needs the plugin sources
        sourceSets.getByName("debug").kotlin.srcDir("src/glassart/java")
    }
}

dependencies {
    implementation(project(":core"))
    compileOnly(project(":hiddenapi")) // internal animation classes, only used with the Animation Module
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    // only for the debug panel (sliders), not for the home screen itself
    implementation(libs.compose.material3)
    implementation(libs.backdrop)
    implementation(libs.kyant.shapes)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.hiddenapibypass)
    implementation(libs.litert)
    implementation(libs.litertlm)
    testImplementation(libs.junit)
}
