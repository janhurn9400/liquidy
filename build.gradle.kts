buildscript {
    dependencies {
        // Overrides the Kotlin version built into AGP 9 (2.2.10) — see the AGP 9.0 release notes
        classpath(libs.kotlin.gradle.plugin)
        // Fixed versions of libraries the Android Gradle plugin pulls in with known advisories (OSV, 2026-12-24).
        // Build tools only, nothing here ends up in the APK. Drop an entry once AGP ships that version or newer itself.
        constraints {
            classpath(libs.bouncycastle.provider)
            classpath(libs.bouncycastle.pkix)
            classpath(libs.bouncycastle.util)
            classpath(libs.jose4j)
            classpath(libs.jdom2)
            classpath(libs.commons.lang3)
            classpath(libs.guava)
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

// The same for the tool classpaths AGP creates inside each module (lint, the test platform).
val fixedToolVersions = listOf(
    libs.bouncycastle.provider, libs.bouncycastle.pkix, libs.bouncycastle.util,
    libs.commons.lang3, libs.guava, libs.httpclient,
).map { it.get() }.associate { "${it.module}" to it.versionConstraint.requiredVersion }
val fixedNetty = libs.versions.netty.get()

allprojects {
    configurations.configureEach {
        // only the tool classpaths: what the app itself depends on is chosen in libs.versions.toml
        if (name == "androidLintTool" || name.startsWith("unified-test-platform")) {
            resolutionStrategy.eachDependency {
                fixedToolVersions["${requested.group}:${requested.name}"]?.let { useVersion(it) }
                // netty-tcnative has its own 2.x numbering
                if (requested.group == "io.netty" && requested.version?.startsWith("4.1.") == true) useVersion(fixedNetty)
            }
        }
    }
}
