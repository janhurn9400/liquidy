package io.github.janhurn9400.liquidy.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * App updates from GitHub Releases (Settings › About): asks `releases/latest` of the public repo, compares the tag with
 * [BuildConfig.VERSION_NAME] and, if newer, downloads the release APK (`liquidy-<version>.apk`) and hands it to Android's
 * [PackageInstaller]. Releases are signed with the same key, so the update installs over the running app; Android asks
 * the user to confirm (and, the first time, to allow "install unknown apps"). After the update the plugins re-fetch
 * themselves (plugins/PluginRepo: their appVersionCode no longer matches).
 *
 * Play builds ([BuildConfig.PLAY]) never download or install anything — the About page only links to the release there.
 */
object AppUpdater {
    data class Release(val version: String, val notes: String, val pageUrl: String, val apkUrl: String?, val apkSize: Long)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val progress: Float) : State
        data class Installing(val release: Release) : State
        data class Failed(val release: Release?, val message: String) : State
    }

    var state by mutableStateOf<State>(State.Idle)
        private set
    /** Newest release seen by the last check (kept while downloading/failing, for the notes). */
    var latest by mutableStateOf<Release?>(null)
        private set
    var lastChecked by mutableStateOf(0L)
        private set

    /** In-app install allowed in this build (not Play). */
    val canInstall get() = !BuildConfig.PLAY

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    fun check(c: Context) {
        if (state is State.Checking || state is State.Downloading || state is State.Installing) return
        state = State.Checking
        job = scope.launch {
            state = try {
                val r = withContext(Dispatchers.IO) { fetchLatest() }
                latest = r
                lastChecked = System.currentTimeMillis()
                if (isNewer(r.version, BuildConfig.VERSION_NAME)) State.Available(r) else State.UpToDate
            } catch (e: Exception) {
                Log.w(TAG, "update check failed", e)
                State.Failed(null, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun canRequestInstalls(c: Context) = c.packageManager.canRequestPackageInstalls()

    /** Downloads the APK of [r] and starts the system install (the confirmation dialog comes from Android). */
    fun downloadAndInstall(c: Context, r: Release) {
        if (!canInstall) return
        val url = r.apkUrl ?: run { state = State.Failed(r, "no APK in this release"); return }
        if (state is State.Downloading || state is State.Installing) return
        val app = c.applicationContext
        state = State.Downloading(r, 0f)
        job = scope.launch {
            try {
                val apk = withContext(Dispatchers.IO) { download(app, url, r) }
                state = State.Installing(r)
                withContext(Dispatchers.IO) { install(app, apk) }
            } catch (e: Exception) {
                Log.w(TAG, "update failed", e)
                state = State.Failed(r, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Called by [InstallResultReceiver]; the app is usually replaced (killed) on success before this matters. */
    internal fun onInstallResult(status: Int, message: String?) {
        val r = (state as? State.Installing)?.release ?: latest
        state = when (status) {
            PackageInstaller.STATUS_SUCCESS -> State.UpToDate
            PackageInstaller.STATUS_FAILURE_ABORTED -> r?.let { State.Available(it) } ?: State.Idle // user tapped Cancel
            else -> State.Failed(r, message ?: "install failed ($status)")
        }
    }

    /**
     * The API first (it has the release notes and the APK's size); when it refuses — GitHub allows 60 anonymous API
     * calls per hour and IP, then answers 403 (user 12-01) — the plain release page: `releases/latest` redirects to the
     * newest tag, and the APK lies at a fixed address there. Neither the redirect nor the download count against the limit.
     */
    private fun fetchLatest(): Release = try { fetchFromApi() } catch (e: RateLimited) {
        Log.w(TAG, "API refused (${e.code}), using the release page")
        fetchFromPage()
    }

    private class RateLimited(val code: Int) : Exception("GitHub answered $code")

    private fun fetchFromPage(): Release {
        val conn = (URL("$RELEASES_PAGE/latest").openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS; readTimeout = TIMEOUT_MS; instanceFollowRedirects = false
            setRequestProperty("User-Agent", "Liquidy/${BuildConfig.VERSION_NAME}")
        }
        try {
            val location = conn.getHeaderField("Location")
            if (conn.responseCode !in 300..399 || location == null) throw IllegalStateException("GitHub answered ${conn.responseCode}")
            val tag = location.substringAfterLast("/tag/", "").takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("no release found")
            val version = tag.removePrefix("v")
            return Release(version, "", "$RELEASES_PAGE/tag/$tag", "$RELEASES_PAGE/download/$tag/liquidy-$version.apk", 0L)
        } finally { conn.disconnect() }
    }

    private fun fetchFromApi(): Release {
        val conn = (URL(API_LATEST).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS; readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Liquidy/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = conn.responseCode
            if (code == 403 || code == 429) throw RateLimited(code)
            if (code != 200) throw IllegalStateException("GitHub answered $code")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val version = json.getString("tag_name").removePrefix("v")
            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null; var size = 0L
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name")
                val exact = name == "liquidy-$version.apk"
                if (exact || (apkUrl == null && name.startsWith("liquidy") && name.endsWith(".apk"))) {
                    apkUrl = a.getString("browser_download_url"); size = a.optLong("size")
                    if (exact) break
                }
            }
            return Release(version, json.optString("body").trim(), json.optString("html_url", RELEASES_PAGE), apkUrl, size)
        } finally { conn.disconnect() }
    }

    private fun download(app: Context, url: String, r: Release): File {
        val dir = File(app.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
        val out = File(dir, "liquidy-${r.version}.apk")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS; readTimeout = TIMEOUT_MS; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Liquidy/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (conn.responseCode != 200) throw IllegalStateException("download answered ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: r.apkSize
            var done = 0L; var shown = -1
            conn.inputStream.use { input -> out.outputStream().use { o ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    o.write(buf, 0, n); done += n
                    if (total > 0) {
                        val pct = (done * 100 / total).toInt()
                        if (pct != shown) { shown = pct; scope.launch { if (state is State.Downloading) state = State.Downloading(r, pct / 100f) } }
                    }
                }
            } }
        } finally { conn.disconnect() }
        return out
    }

    private fun install(app: Context, apk: File) {
        val pi = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setSize(apk.length())
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            apk.inputStream().use { input -> s.openWrite("liquidy.apk", 0, apk.length()).use { o -> input.copyTo(o); s.fsync(o) } }
            // mutable: the installer fills in status + the confirmation intent
            val intent = Intent(app, InstallResultReceiver::class.java)
            val sender = PendingIntent.getBroadcast(app, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(sender.intentSender)
        }
    }

    /** Numeric compare of dotted versions ("0.12.0" > "0.11.3"); a suffix like "-beta" only breaks ties as older. */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(remote); val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return remote.contains('-').not() && local.contains('-')
    }

    const val RELEASES_PAGE = "https://github.com/janhurn9400/liquidy/releases"
    private const val API_LATEST = "https://api.github.com/repos/janhurn9400/liquidy/releases/latest"
    private const val TIMEOUT_MS = 20_000
    private const val TAG = "AppUpdater"
}

/** Receives PackageInstaller results: shows Android's confirmation when user action is needed, else reports back. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            confirm?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            return
        }
        AppUpdater.onInstallResult(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
    }
}
