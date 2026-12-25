package io.github.janhurn9400.liquidy.data

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Apps muted from a notification's Options ("Mute for 1 Hour" / "Mute for Today"): until then everything they post is
 * snoozed with Android the moment it arrives ([NotificationStore.update]) and comes back when the time is up. A listener
 * only hears of a notification once Android has posted it, so a very short sound or banner can still slip through.
 * Calls and alarms are never held back.
 */
object MutedApps {
    private const val PREFS = "muted_apps"
    /** Android's snooze ends on time, ours must not catch the returning notification again. */
    private const val END_SLACK_MS = 1000L

    /** One muted app: [key] = package + user ([NotificationBadges.key]). */
    data class Entry(val key: String, val label: String, val until: Long)

    var entries by mutableStateOf<List<Entry>>(emptyList())
        private set
    private var loaded = false

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        val now = System.currentTimeMillis()
        entries = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.mapNotNull { (k, v) ->
            val (until, label) = (v as? String)?.split('|', limit = 2)?.takeIf { it.size == 2 } ?: return@mapNotNull null
            until.toLongOrNull()?.takeIf { it > now }?.let { Entry(k, label, it) }
        }.sortedBy { it.label.lowercase() }
    }

    private fun save(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear()
            .apply { entries.forEach { putString(it.key, "${it.until}|${it.label}") } }.apply()
    }

    fun mute(c: Context, key: String, label: String, ms: Long) {
        load(c)
        val now = System.currentTimeMillis()
        entries = (entries.filter { it.key != key && it.until > now } + Entry(key, label, now + ms)).sortedBy { it.label.lowercase() }
        save(c)
    }

    fun unmute(c: Context, key: String) {
        load(c)
        entries = entries.filter { it.key != key }
        save(c)
    }

    /** The ones still running (an expired one stays in [entries] until the next change). */
    fun active(now: Long = System.currentTimeMillis()) = entries.filter { it.until - now > END_SLACK_MS }

    /** How long [sbn] has to stay away (ms), 0 = show it. */
    fun remaining(c: Context, sbn: StatusBarNotification, now: Long = System.currentTimeMillis()): Long {
        load(c)
        val n = sbn.notification
        if (sbn.isOngoing || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return 0
        if (n.category == Notification.CATEGORY_CALL || n.category == Notification.CATEGORY_ALARM) return 0
        val e = entries.firstOrNull { it.key == NotificationBadges.key(sbn.packageName, sbn.user) } ?: return 0
        return (e.until - now).takeIf { it > END_SLACK_MS } ?: 0
    }
}
