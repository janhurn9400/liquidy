// Builds a signed Liquidy plugin ZIP from a plugin module (docs/PLUGINS.md). Applied by each plugin module after setting
//   extra["pluginId"], extra["pluginEntry"] (fully qualified LiquidyPlugin class).
// Tasks: ./gradlew :<module>:pluginZip → build/plugin/liquidy-<id>.zip (release), pluginZipDebug → build/pluginDebug/,
// each containing
//   classes.dex   d8 of the module's own classes (Compose, Kotlin, :core are NOT included — they come from the app)
//   plugin.json   {id, version, revision, appVersionCode, entry, sha256 (of classes.dex)}
//   plugin.sig    raw 64-byte Ed25519 signature over the exact plugin.json bytes
// Key: -PpluginSigningKey=<base64 PKCS#8 file>, default tools/plugin-keys/TEST-ONLY-ed25519.pk8.b64 (test only!).

import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

val pluginId = extra["pluginId"] as String
val pluginEntry = extra["pluginEntry"] as String
val root = rootProject.projectDir

// Lockstep: the plugin carries the app's version. Spike: read from app/build.gradle.kts; phase 4 moves the version to
// one shared property for app + plugins.
val appGradle = File(root, "app/build.gradle.kts").readText()
val appVersionCode = Regex("""versionCode\s*=\s*(\d+)""").find(appGradle)!!.groupValues[1].toInt()
val appVersionName = Regex("""versionName\s*=\s*"([^"]+)"""").find(appGradle)!!.groupValues[1]

val sdkDir = File(root, "local.properties").takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use { load(it) } }.getProperty("sdk.dir") }
    ?: System.getenv("ANDROID_HOME") ?: (System.getProperty("user.home") + "/Library/Android/sdk")
// Plugin-only fixes for an already released app version: same appVersionCode, higher revision (docs/PLUGINS.md).
val pluginRevision = (findProperty("pluginRevision") as String?)?.toInt() ?: 0
val keyFile = (findProperty("pluginSigningKey") as String?)?.let { File(it) }
    ?: File(root, "tools/plugin-keys/TEST-ONLY-ed25519.pk8.b64")

val agpVersion = Regex("""(?m)^agp\s*=\s*"([^"]+)"""").find(File(root, "gradle/libs.versions.toml").readText())!!.groupValues[1]
val d8Classpath = configurations.detachedConfiguration(dependencies.create("com.android.tools.build:builder:$agpVersion"))
    .apply { isTransitive = false }
val appBuild = project(":app").layout.buildDirectory

// Per variant: compile against the app's classes + R of the SAME variant (R ids are constants and get inlined, and
// debug/release ids differ), then d8 + sign. release → pluginZip (GitHub releases), debug → pluginZipDebug (the
// emulator, tools/emulator-install.sh; needs an app built with -PbundlePlugins=false).
for (variant in listOf("release", "debug")) {
    val V = variant.replaceFirstChar { it.uppercase() }
    // packed into one jar: AGP drops plain class directories from a library's compile classpath
    val appClassesJar = tasks.register<Jar>("app${V}ClassesJar") {
        dependsOn(":app:compile${V}Kotlin", ":app:compile${V}JavaWithJavac")
        from(appBuild.dir("intermediates/built_in_kotlinc/$variant/compile${V}Kotlin/classes"))
        from(appBuild.dir("intermediates/javac/$variant/compile${V}JavaWithJavac/classes"))
        archiveFileName.set("app-$variant-classes.jar")
        destinationDirectory.set(layout.buildDirectory.dir("app-classes"))
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    }
    dependencies.add("${variant}CompileOnly", files(appClassesJar,
        appBuild.file("intermediates/compile_and_runtime_r_class_jar/$variant/process${V}Resources/R.jar"),
    ).builtBy(appClassesJar, ":app:process${V}Resources"))

    val suffix = if (variant == "release") "" else V
    val outDir = layout.buildDirectory.dir("plugin$suffix")
    val aar = layout.buildDirectory.file("outputs/aar/${project.name}-$variant.aar")

    // d8 from AGP's builder jar (R8 is shaded into it, same version the app is dexed with; the SDK build-tools d8 is
    // older and warns about our Kotlin version's metadata).
    val pluginDex = tasks.register<JavaExec>("pluginDex$suffix") {
        dependsOn("bundle${V}Aar")
        val work = outDir.get().dir("work").asFile
        inputs.file(aar); outputs.dir(work)
        doFirst {
            if (project.findProperty("play") != null) throw GradleException("-Pplay compiles the plugins into the app; plugin ZIPs are for GitHub builds")
            if (variant == "debug" && project.findProperty("bundlePlugins") != "false")
                throw GradleException("pluginZipDebug needs -PbundlePlugins=false (the debug app must not contain the plugin itself)")
            work.deleteRecursively(); work.mkdirs()
            copy { from(zipTree(aar.get().asFile)) { include("classes.jar") }; into(work) }
        }
        val androidJar = File(sdkDir, "platforms").listFiles()!!.map { File(it, "android.jar") }.filter { it.exists() }
            .maxBy { it.parentFile.name }
        classpath = d8Classpath
        mainClass.set("com.android.tools.r8.D8")
        args("--release", "--min-api", "33", "--lib", androidJar.path, "--output", work.path, File(work, "classes.jar").path)
    }

    tasks.register("pluginZip$suffix") {
        dependsOn(pluginDex)
        val zip = outDir.get().file("liquidy-$pluginId.zip").asFile
        // inputs declared, or Gradle would treat the ZIP as up to date and ship a stale dex
        inputs.files(pluginDex)
        inputs.property("appVersionCode", appVersionCode); inputs.property("appVersionName", appVersionName)
        inputs.property("revision", pluginRevision)
        inputs.file(keyFile)
        outputs.file(zip)
        doLast {
            val dex = outDir.get().dir("work").file("classes.dex").asFile.readBytes()
            val sha = MessageDigest.getInstance("SHA-256").digest(dex).joinToString("") { "%02x".format(it) }
            val json = """{"id":"$pluginId","version":"$appVersionName","revision":$pluginRevision,"appVersionCode":$appVersionCode,""" +
                """"entry":"$pluginEntry","sha256":"$sha"}"""
            val jsonBytes = json.toByteArray(Charsets.UTF_8)
            val key = KeyFactory.getInstance("Ed25519")
                .generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(keyFile.readText().trim())))
            val sig = Signature.getInstance("Ed25519").run { initSign(key); update(jsonBytes); sign() }
            ZipOutputStream(zip.outputStream()).use { z ->
                for ((name, bytes) in listOf("plugin.json" to jsonBytes, "plugin.sig" to sig, "classes.dex" to dex)) {
                    z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry()
                }
            }
            println("Plugin ZIP ($variant): ${zip.path} (${zip.length()} bytes, dex sha256 $sha, key ${keyFile.name})")
        }
    }
}
