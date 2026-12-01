package io.github.janhurn9400.liquidy.plugins

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import dalvik.system.DexClassLoader
import io.github.janhurn9400.liquidy.plugin.LiquidyPlugin
import io.github.janhurn9400.liquidy.plugin.PluginHost
import io.github.janhurn9400.liquidy.plugin.Plugins
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Public keys that may sign plugin ZIPs (raw 32-byte Ed25519). */
object PluginKeys {
    /** TEST-ONLY key from tools/plugin-keys (its private key is public in the repo) — accepted by debug builds, and by
     *  release builds only when built with -PpluginTestKey (local testing of the download path). */
    val TEST = hex("11b11ecbad4468f576044fd0442c296d18ef1100dff0b4383d7c70488425b4ef")
    /** Release key (private half only in ~/.liquidy on the release machine, see tools/build-plugins.sh). */
    val RELEASE: List<ByteArray> = listOf(hex("9e33dd94add5c221ca613c5fe5de06526f4481133dc16b11f0e47b8815956c2f"))

    fun trusted(): List<ByteArray> = if (testKeyAccepted) RELEASE + listOf(TEST) else RELEASE

    /** Also gates the `--es testplugin` debug intent. */
    val testKeyAccepted: Boolean get() = io.github.janhurn9400.liquidy.BuildConfig.PLUGIN_TEST_KEY

    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

/**
 * Download → verify → extract → load for Liquidy plugin ZIPs (format: gradle/plugin-zip.gradle.kts, plan: docs/PLUGINS.md).
 * Driven by [PluginRepo] (Settings › Plugins, update checks) and the debug intent `--es testplugin <url>`.
 */
object PluginInstaller {
    sealed interface State {
        data object Idle : State
        data class Downloading(val read: Long, val total: Long) : State
        data object Verifying : State
        data class Installed(val id: String, val version: String) : State
        data class Failed(val message: String) : State
    }

    /** Progress per plugin id (the spike overlay uses [SPIKE]); observable from Compose. */
    val states = mutableStateMapOf<String, State>()
    const val SPIKE = "spike"
    var state: State
        get() = states[SPIKE] ?: State.Idle
        private set(v) { states[SPIKE] = v }

    private const val MAX_ZIP_BYTES = 32L shl 20
    private val SAFE_ID = Regex("[a-z0-9][a-z0-9-]{0,31}")
    private val SAFE_VERSION = Regex("[0-9A-Za-z][0-9A-Za-z.+-]{0,63}")

    /** @param expectedSha256 sha256 of the whole ZIP from the plugin index (plugins.json), null = not known (spike). */
    /** [activate] false: on disk and verified, but not live yet (the user taps "Activate", [PluginRepo.activate]). */
    suspend fun install(context: Context, url: String, expectedSha256: String? = null, key: String = SPIKE, activate: Boolean = true): LiquidyPlugin? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        fun set(s: State) { states[key] = s } // snapshot state: safe to write from this thread
        try {
            val zip = download(url) { set(it) }
            set(State.Verifying)
            if (expectedSha256 != null && !sha256(zip).equals(expectedSha256, ignoreCase = true)) fail("ZIP sha256 mismatch")
            val entries = readZip(zip)
            val json = entries["plugin.json"] ?: fail("plugin.json missing")
            val sig = entries["plugin.sig"] ?: fail("plugin.sig missing")
            val dex = entries["classes.dex"] ?: fail("classes.dex missing")
            val t0 = System.nanoTime()
            if (PluginKeys.trusted().none { Ed25519.verify(it, json, sig) }) fail("signature invalid")
            Log.i(TAG, "signature ok in ${(System.nanoTime() - t0) / 1_000_000} ms")
            val meta = JSONObject(String(json, Charsets.UTF_8))
            val id = meta.getString("id").also { if (!SAFE_ID.matches(it)) fail("bad id") }
            val version = meta.getString("version").also { if (!SAFE_VERSION.matches(it)) fail("bad version") } +
                "-r" + meta.optInt("revision", 0)
            val appCode = io.github.janhurn9400.liquidy.BuildConfig.VERSION_CODE.toLong() // the running code (see PluginRepo.appCode)
            if (meta.getLong("appVersionCode") != appCode) fail("built for app ${meta.getLong("appVersionCode")}, this is $appCode")
            if (!sha256(dex).equals(meta.getString("sha256"), ignoreCase = true)) fail("classes.dex sha256 mismatch")

            val plugin = extractAndLoad(app, id, version, json, sig, dex, meta.getString("entry"))
            if (activate) withContext(Dispatchers.Main) { Plugins.loaded[id] = plugin }
            set(State.Installed(id, version))
            Log.i(TAG, "installed $id $version from $url")
            plugin
        } catch (e: Throwable) {
            Log.w(TAG, "install from $url failed", e)
            set(State.Failed(e.message ?: e.javaClass.simpleName))
            null
        }
    }

    private fun download(url: String, report: (State) -> Unit): ByteArray {
        val conn = URL(url).openConnection().apply { connectTimeout = 15_000; readTimeout = 30_000 }
        val total = conn.contentLengthLong
        if (total > MAX_ZIP_BYTES) fail("too large")
        report(State.Downloading(0, total))
        val out = ByteArrayOutputStream(if (total > 0) total.toInt() else 64 shl 10)
        conn.getInputStream().use { input ->
            val buf = ByteArray(16 shl 10); var read = 0L; var lastReport = 0L
            while (true) {
                val n = input.read(buf); if (n < 0) break
                out.write(buf, 0, n); read += n
                if (read > MAX_ZIP_BYTES) fail("too large")
                if (read - lastReport >= 32 shl 10 || read == total) { report(State.Downloading(read, total)); lastReport = read }
            }
            report(State.Downloading(read, total))
            Log.i(TAG, "downloaded $read / $total bytes")
        }
        return out.toByteArray()
    }

    /** Only the three known entries are kept; names are never used as paths (no zip-slip). */
    private fun readZip(zip: ByteArray): Map<String, ByteArray> {
        val known = setOf("plugin.json", "plugin.sig", "classes.dex")
        val result = HashMap<String, ByteArray>()
        ZipInputStream(zip.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory || e.name !in known) continue
                if (e.name in result) fail("duplicate ${e.name}")
                result[e.name] = z.readBytes()
            }
        }
        return result
    }

    private fun extractAndLoad(app: Context, id: String, version: String, json: ByteArray, sig: ByteArray, dex: ByteArray, entry: String): LiquidyPlugin {
        val base = File(app.filesDir, "plugins/$id")
        val dir = File(base, version)
        val tmp = File(base, ".$version.tmp")
        tmp.deleteRecursively(); tmp.mkdirs()
        val dexFile = File(tmp, "classes.dex")
        dexFile.writeBytes(dex)
        File(tmp, "plugin.json").writeBytes(json); File(tmp, "plugin.sig").writeBytes(sig)
        // Android 14+ refuses writable dex files for dynamic loading.
        if (!dexFile.setReadOnly()) fail("could not mark dex read-only")
        dir.deleteRecursively()
        if (!tmp.renameTo(dir)) fail("could not move plugin into place")
        base.listFiles()?.filter { it.name != version }?.forEach { it.deleteRecursively() } // old versions
        return load(app, File(dir, "classes.dex"), entry)
    }

    private fun load(app: Context, dex: File, entry: String): LiquidyPlugin {
        val loader = DexClassLoader(dex.path, null, null, app.classLoader)
        val cls = loader.loadClass(entry)
        return (cls.getDeclaredConstructor().newInstance() as LiquidyPlugin).also { it.onLoad(SpikeHost(app)) }
    }

    /** Plugins compiled into this APK (debug builds bundle :plugin-nc's sources, see app/build.gradle.kts). */
    private val BUNDLED = listOf(NcPlugin.ENTRY, CcPlugin.ENTRY, VolPlugin.ENTRY)
    /** Ids that are compiled into this APK (debug builds) — nothing to download or remove. */
    val bundled = HashSet<String>()

    /** What is installed for [id] (any app version), or null. */
    data class Installed(val version: String, val revision: Int, val appVersionCode: Long)
    fun installed(context: Context, id: String): Installed? {
        val dir = installedDir(context, id) ?: return null
        return runCatching {
            val m = JSONObject(File(dir, "plugin.json").readText())
            Installed(m.getString("version"), m.optInt("revision", 0), m.getLong("appVersionCode"))
        }.getOrNull()
    }
    private fun installedDir(context: Context, id: String) =
        File(context.applicationContext.filesDir, "plugins/$id").listFiles()?.firstOrNull { it.isDirectory && !it.name.startsWith(".") }

    /** Main thread. The feature disappears at once (the home screen reads [Plugins.loaded]). */
    fun remove(context: Context, id: String) {
        Plugins.loaded.remove(id)
        io.github.janhurn9400.liquidy.data.PowerButtonService.updateKeyFilter()
        states.remove(id)
        File(context.applicationContext.filesDir, "plugins/$id").deleteRecursively()
        Log.i(TAG, "removed $id")
    }

    /**
     * At app start (main thread, before the first composition): bundled plugins, else the installed ones from
     * filesDir/plugins/<id>/<version>/. Installed ones were signature-checked when downloaded and live in private
     * storage; here only the app version (lockstep) and the dex hash are checked. A version mismatch (app updated) skips
     * the plugin — [PluginRepo.onAppStart] then fetches the matching ZIP.
     */
    fun loadAll(context: Context) {
        val app = context.applicationContext
        for (entry in BUNDLED) runCatching {
            val p = Class.forName(entry, true, app.classLoader).getDeclaredConstructor().newInstance() as LiquidyPlugin
            bundled += p.id
            // switched off in Settings › Plugins (bundled builds: debug, Play) → stays unloaded
            if (p.id !in Plugins.loaded && PluginRepo.enabled(app, p.id)) { p.onLoad(SpikeHost(app)); Plugins.loaded[p.id] = p; Log.i(TAG, "bundled ${p.id}") }
        }
        val appCode = io.github.janhurn9400.liquidy.BuildConfig.VERSION_CODE.toLong()
        File(app.filesDir, "plugins").listFiles()?.forEach { idDir ->
            if (idDir.name in Plugins.loaded) return@forEach
            if (PluginRepo.pending(app, idDir.name)) return@forEach // downloaded, waiting for "Activate"
            val dir = installedDir(app, idDir.name) ?: return@forEach
            try {
                val meta = JSONObject(File(dir, "plugin.json").readText())
                if (meta.getLong("appVersionCode") != appCode) { Log.i(TAG, "${idDir.name}: built for ${meta.getLong("appVersionCode")}, app is $appCode — skipped"); return@forEach }
                val dex = File(dir, "classes.dex")
                if (!sha256(dex.readBytes()).equals(meta.getString("sha256"), ignoreCase = true)) fail("dex hash changed")
                val t0 = System.nanoTime()
                Plugins.loaded[meta.getString("id")] = load(app, dex, meta.getString("entry"))
                Log.i(TAG, "loaded ${idDir.name} ${dir.name} in ${(System.nanoTime() - t0) / 1_000_000} ms")
            } catch (e: Throwable) { Log.w(TAG, "loading ${idDir.name} failed", e) }
        }
    }

    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private fun fail(msg: String): Nothing = throw IllegalStateException(msg)
    private const val TAG = "Plugins"
}

/** Host for the spike overlay; the CC/NC hooks get their own host in phases 2/3. */
class SpikeHost(override val context: Context) : PluginHost {
    override val appVersionCode: Int = io.github.janhurn9400.liquidy.BuildConfig.VERSION_CODE
    override fun close() { PluginSpike.showing = null }
}
