// Liquidy Notification Tester: a tiny separate app with buttons that post all kinds of notifications (conversations
// with reply, several made-up apps that stack separately, pictures, actions, long text) to try the Notification Center
// without adb. Not part of the launcher: ./gradlew :notiftest:installDebug
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.janhurn9400.liquidy.notiftest"
    compileSdk = 37
    defaultConfig {
        applicationId = "io.github.janhurn9400.liquidy.notiftest"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
