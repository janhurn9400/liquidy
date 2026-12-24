package io.github.janhurn9400.liquidy.plugins

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.plugin.Plugins
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL

/**
 * Where plugins come from and when they are fetched (docs/PLUGINS.md):
 * - the index `plugins.json` lives in the GitHub release of exactly this app version (tag v<versionName>) — lockstep
 *   for free; plugin-only fixes replace the files there with a higher revision (tools/build-plugins.sh);
 * - "wanted" = the plugins the user got; after an app update their stored ZIPs no longer match → fetched right away;
 * - once a day (checked whenever the launcher comes to the front) and when Settings › Plugins opens: newer revision →
 *   installed automatically (default) or a notification + "Update" on the page.
 */
object PluginRepo {
    data class Info(val id: String, val revision: Int, val url: String, val size: Long, val sha256: String, val changelog: String)

    /** Our plugins, in the order the page shows them. */
    val IDS = listOf(CcPlugin.ID, NcPlugin.ID, VolPlugin.ID)

    /** Last index read (id → info); empty until the first successful check. */
    val available = mutableStateMapOf<String, Info>()
    var checking by mutableStateOf(false)
        private set
    /** Last check failed (no network …): the page shows a small notice. */
    var lastError by mutableStateOf<String?>(null)
        private set
    /** Bumped when install/remove changes what is on disk, so the page re-reads it. */
    var changes by mutableStateOf(0)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lock = Mutex()

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("plugins", Context.MODE_PRIVATE)

    /**
     * A test index (debug / -PpluginTestKey builds only) is ignored by published builds: it survived an in-app update from
     * a test build and pointed the release at a stale local index ("index is for app 18", user 11-30).
     */
    fun indexUrl(c: Context): String = prefs(c).getString(KEY_INDEX, null)?.takeIf { PluginKeys.testKeyAccepted }
        ?: "https://github.com/janhurn9400/liquidy/releases/download/v${io.github.janhurn9400.liquidy.BuildConfig.VERSION_NAME}/plugins.json"

    /** Test: point the index elsewhere (debug intent `--es testpluginindex <url>`, "" = back to GitHub). */
    fun setIndexUrl(c: Context, url: String?) { prefs(c).edit().apply { if (url.isNullOrEmpty()) remove(KEY_INDEX) else putString(KEY_INDEX, url) }.apply() }

    fun wanted(c: Context): Set<String> = prefs(c).getStringSet(KEY_WANTED, emptySet())!!
    private fun setWanted(c: Context, id: String, on: Boolean) {
        val s = wanted(c).toMutableSet(); if (on) s += id else s -= id
        prefs(c).edit().putStringSet(KEY_WANTED, s).apply()
    }

    /** Bundled builds (debug, Play): a built-in plugin can be switched off (then Android's own panel is used). */
    fun enabled(c: Context, id: String) = id !in prefs(c).getStringSet(KEY_DISABLED, emptySet())!!
    fun setEnabled(c: Context, id: String, on: Boolean) {
        val s = prefs(c).getStringSet(KEY_DISABLED, emptySet())!!.toMutableSet(); if (on) s -= id else s += id
        prefs(c).edit().putStringSet(KEY_DISABLED, s).apply()
        if (on) PluginInstaller.loadAll(c) else Plugins.loaded.remove(id)
        changes++
    }

    fun autoUpdate(c: Context) = prefs(c).getBoolean(KEY_AUTO, true)
    fun setAutoUpdate(c: Context, on: Boolean) = prefs(c).edit().putBoolean(KEY_AUTO, on).apply()

    /** Installed for this app version but [available] has a higher revision. */
    fun updateAvailable(c: Context, id: String): Boolean {
        if (id in PluginInstaller.bundled) return false
        val inst = PluginInstaller.installed(c, id) ?: return false
        val avail = available[id] ?: return false
        return inst.appVersionCode == appCode(c) && avail.revision > inst.revision
    }

    /** Downloaded but not activated yet ("Activate" on the store button) — stays off, also across restarts. */
    fun pending(c: Context, id: String) = id in prefs(c).getStringSet(KEY_PENDING, emptySet())!!
    private fun setPending(c: Context, id: String, on: Boolean) {
        val s = prefs(c).getStringSet(KEY_PENDING, emptySet())!!.toMutableSet(); if (on) s += id else s -= id
        prefs(c).edit().putStringSet(KEY_PENDING, s).apply()
    }
    /** Loaded instances waiting for "Activate" (this process); otherwise [activate] loads them from disk. */
    private val ready = HashMap<String, io.github.janhurn9400.liquidy.plugin.LiquidyPlugin>()

    /** "Get" / "Update" / "Try Again". A first download waits for "Activate"; an update of a live plugin stays live. */
    fun get(c: Context, id: String) {
        val app = c.applicationContext
        val live = id in Plugins.loaded
        scope.launch {
            lock.withLock {
                val info = available[id] ?: run { fetchIndex(app); available[id] }
                if (info == null) { PluginInstaller.states[id] = PluginInstaller.State.Failed(lastError ?: "not in index"); return@launch }
                val p = PluginInstaller.install(app, info.url, info.sha256, key = id, activate = live)
                if (p != null) {
                    setWanted(app, id, true)
                    if (!live) { setPending(app, id, true); ready[id] = p }
                    changes++
                }
            }
        }
    }

    /** "Activate": the plugin goes live at once. */
    fun activate(c: Context, id: String) {
        setPending(c, id, false)
        val p = ready.remove(id)
        if (p != null) Plugins.loaded[id] = p else PluginInstaller.loadAll(c)
        changes++
    }

    fun remove(c: Context, id: String) {
        setWanted(c, id, false); setPending(c, id, false); ready.remove(id)
        PluginInstaller.remove(c, id)
        changes++
    }

    /** After [PluginInstaller.loadAll]: wanted plugins that didn't load (app was updated) → fetch the matching ones. */
    fun onAppStart(c: Context) {
        val missing = wanted(c).filter { it !in Plugins.loaded && !(pending(c, it) && PluginInstaller.installed(c, it)?.appVersionCode == appCode(c)) }
        if (missing.isNotEmpty()) { Log.i(TAG, "wanted but not loaded: $missing → fetching"); check(c, force = true) }
    }

    /** Launcher came to the front: at most once a day, and only for someone who uses plugins. */
    fun onResume(c: Context) {
        if (wanted(c).isEmpty()) return // no plugin chosen: nothing to update, so GitHub is not contacted
        val now = System.currentTimeMillis()
        if (now - prefs(c).getLong(KEY_LAST, 0L) >= DAY_MS && now - lastAttempt >= RETRY_MS) check(c, force = true)
    }
    /** Offline: don't try again on every return to the home screen. */
    private var lastAttempt = 0L

    /**
     * Reads the index; installs missing wanted plugins; newer revisions are installed (auto update) or announced.
     * [notify] false: opened from the page itself — no notification needed.
     */
    fun check(c: Context, force: Boolean = false, notify: Boolean = true) {
        val app = c.applicationContext
        if (PluginInstaller.bundled.containsAll(IDS)) return // debug build: everything is compiled in
        if (checking || (!force && System.currentTimeMillis() - prefs(app).getLong(KEY_LAST, 0L) < MIN_RECHECK_MS)) return
        lastAttempt = System.currentTimeMillis()
        scope.launch {
            lock.withLock {
                if (!fetchIndex(app)) return@launch
                prefs(app).edit().putLong(KEY_LAST, System.currentTimeMillis()).apply()
                val announce = ArrayList<String>()
                for (id in wanted(app)) {
                    val info = available[id] ?: continue
                    val inst = PluginInstaller.installed(app, id)
                    val waiting = pending(app, id) // downloaded, not activated: refresh the files, keep it off
                    val stale = inst == null || inst.appVersionCode != appCode(app) || (id !in Plugins.loaded && !waiting)
                    when {
                        stale -> PluginInstaller.install(app, info.url, info.sha256, key = id, activate = !waiting)?.let { if (waiting) ready[id] = it }
                        info.revision > inst!!.revision -> if (autoUpdate(app) || waiting)
                            PluginInstaller.install(app, info.url, info.sha256, key = id, activate = !waiting)?.let { if (waiting) ready[id] = it }
                            else announce += id
                    }
                }
                changes++
                if (announce.isNotEmpty() && notify) notifyUpdate(app, announce)
            }
        }
    }

    private suspend fun fetchIndex(app: Context): Boolean = withContext(Dispatchers.IO) {
        checking = true
        val url = indexUrl(app)
        try {
            val text = URL(url).openConnection().apply { connectTimeout = 15_000; readTimeout = 20_000 }
                .getInputStream().use { it.readBytes() }.toString(Charsets.UTF_8)
            val json = JSONObject(text)
            if (json.getLong("appVersionCode") != appCode(app)) error("index is for app ${json.getLong("appVersionCode")}")
            val list = json.getJSONArray("plugins")
            val result = HashMap<String, Info>()
            for (i in 0 until list.length()) {
                val p = list.getJSONObject(i)
                val id = p.getString("id")
                // file names are resolved next to the index (works for GitHub, http test servers and file://)
                result[id] = Info(id, p.optInt("revision", 0), URL(URL(url), p.getString("file")).toString(),
                    p.optLong("size", -1), p.getString("sha256"), p.optString("changelog"))
            }
            withContext(Dispatchers.Main) { available.clear(); available.putAll(result); lastError = null }
            Log.i(TAG, "index $url: ${result.values.joinToString { "${it.id} r${it.revision}" }}")
            true
        } catch (e: Throwable) {
            Log.w(TAG, "index $url failed: $e")
            withContext(Dispatchers.Main) { lastError = e.message ?: e.javaClass.simpleName }
            false
        } finally { checking = false }
    }

    private fun notifyUpdate(app: Context, ids: List<String>) {
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, app.getString(R.string.plugins_channel), NotificationManager.IMPORTANCE_LOW))
        val names = ids.joinToString(", ") { app.getString(nameRes(it)) }
        val text = ids.mapNotNull { available[it]?.changelog?.takeIf { c -> c.isNotBlank() } }.joinToString("\n")
        val open = PendingIntent.getActivity(app, 0,
            Intent(app, io.github.janhurn9400.liquidy.MainActivity::class.java).putExtra(EXTRA_OPEN_PLUGINS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching {
            nm.notify(NOTIFICATION_ID, Notification.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(app.getString(R.string.plugins_update_title, names))
                .setContentText(text.ifBlank { app.getString(R.string.plugins_update_text) })
                .setStyle(Notification.BigTextStyle().bigText(text.ifBlank { app.getString(R.string.plugins_update_text) }))
                .setContentIntent(open).setAutoCancel(true).build())
        }
    }

    fun nameRes(id: String) = when (id) { CcPlugin.ID -> R.string.plugin_cc_name; VolPlugin.ID -> R.string.plugin_vol_name; else -> R.string.plugin_nc_name }
    fun aboutRes(id: String) = when (id) { CcPlugin.ID -> R.string.plugin_cc_about; VolPlugin.ID -> R.string.plugin_vol_about; else -> R.string.plugin_nc_about }

    /**
     * The RUNNING code's version — the one the plugins must be compiled against and the one [indexUrl] names. The installed
     * package's version differs for a moment after an in-app update (the old process still runs): comparing with that
     * failed with "index is for app 17" (user, 0.12.1).
     */
    @Suppress("UNUSED_PARAMETER")
    private fun appCode(c: Context) = io.github.janhurn9400.liquidy.BuildConfig.VERSION_CODE.toLong()

    const val EXTRA_OPEN_PLUGINS = "openPlugins"
    private const val KEY_WANTED = "wanted"
    private const val KEY_AUTO = "autoUpdate"
    private const val KEY_DISABLED = "disabled"
    private const val KEY_PENDING = "pending"
    private const val KEY_LAST = "lastCheck"
    private const val KEY_INDEX = "indexUrl"
    private const val CHANNEL = "plugin_updates"
    private const val NOTIFICATION_ID = 0x9106
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val RETRY_MS = 30L * 60 * 1000
    /** Settings › Plugins opened again shortly after a check: don't hit GitHub again. */
    private const val MIN_RECHECK_MS = 10L * 60 * 1000
    private const val TAG = "Plugins"
}
