package io.github.janhurn9400.liquidy.data

import android.app.WallpaperManager
import android.content.Context

/**
 * A way out of a crash loop over a live wallpaper: the launcher is the home app, so a crash there restarts it straight
 * into the same crash. After [LIMIT] crashes it shows a still picture instead of letting the wallpaper through, until
 * Liquidy is updated or another live wallpaper is chosen.
 */
object LiveWallpaperGuard {
    private const val PREFS = "live_wallpaper_guard"
    private const val LIMIT = 2

    @Volatile private var watched: String? = null
    private var installed = false

    /** Which app build over which live wallpaper. */
    fun key(context: Context): String {
        val updated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val component = runCatching { WallpaperManager.getInstance(context).wallpaperInfo?.component?.flattenToString() }.getOrNull()
        return "$updated:$component"
    }

    fun givenUp(context: Context, key: String): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(key, 0) >= LIMIT

    /** Counts crashes while [key] is on screen; null = no live wallpaper. */
    fun watch(context: Context, key: String?) {
        watched = key
        if (installed) return
        installed = true
        val app = context.applicationContext
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            watched?.let {
                val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                p.edit().putInt(it, p.getInt(it, 0) + 1).commit() // the process dies right after this
            }
            next?.uncaughtException(thread, error)
        }
    }
}
