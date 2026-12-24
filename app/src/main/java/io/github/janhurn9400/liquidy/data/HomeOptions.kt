package io.github.janhurn9400.liquidy.data

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Settings › Home Screen: where newly installed apps go. */
object HomeOptions {
    private const val PREFS = "home_options"

    /** New apps only appear in the App Library (off = also on the home screen, the original's default). */
    var newAppsInLibraryOnly by mutableStateOf(false)
        private set

    /** Notification badges on apps in the App Library too (the original's "Show in App Library", off by default). */
    var badgesInLibrary by mutableStateOf(false)
        private set

    /** The Search button on the Home Screen (the original's "Show on Home Screen", on by default). */
    var searchOnHome by mutableStateOf(true)
        private set

    fun setSearchOnHome(c: Context, on: Boolean) {
        searchOnHome = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("searchOnHome", on).apply()
    }

    fun load(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        newAppsInLibraryOnly = p.getBoolean("newAppsLibrary", false)
        badgesInLibrary = p.getBoolean("badgesLibrary", false)
        searchOnHome = p.getBoolean("searchOnHome", true)
    }

    fun setBadgesInLibrary(c: Context, on: Boolean) {
        badgesInLibrary = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("badgesLibrary", on).apply()
    }

    fun setNewAppsInLibraryOnly(c: Context, on: Boolean) {
        newAppsInLibraryOnly = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("newAppsLibrary", on).apply()
    }
}

/** Is a Focus on? Android's counterpart is Do Not Disturb, which its other modes (Bedtime, Driving …) switch on as well. */
object FocusState {
    var on by mutableStateOf(false)
        private set
    /** Which Focus, null = none. */
    var focus by mutableStateOf<Focus?>(null)
        private set

    private val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = refresh(c) }

    fun refresh(c: Context) {
        focus = Focuses.current(c)
        on = focus != null
    }

    fun start(c: Context) {
        c.registerReceiver(receiver, IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        refresh(c)
    }

    fun stop(c: Context) { runCatching { c.unregisterReceiver(receiver) } }
}
