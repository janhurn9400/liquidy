package io.github.janhurn9400.liquidy.data

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Calendar

/**
 * Settings › Appearance › Notifications: how the Notification Center shows what has arrived ([DisplayAs]) and the
 * Scheduled Summary. Notifications of the summary's apps are snoozed with Android until the next delivery time and
 * arrive together then, in one stack. Calls, alarms, reminders, directions and ongoing ones are never held back.
 */
object NotificationOptions {
    enum class DisplayAs { List, Stack, Count }

    private const val PREFS = "notification_options"
    /** The stack key the delivered summary shares. */
    const val SUMMARY_KEY = "summary"
    /** Android's snooze may end a little early. */
    private const val SLACK_MS = 2000L
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    val DEFAULT_TIMES = listOf(8 * 60, 18 * 60)

    var displayAs by mutableStateOf(DisplayAs.List)
        private set
    var summary by mutableStateOf(false)
        private set
    /** Package + user ([NotificationBadges.key]). */
    var apps by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Delivery times, minutes after midnight, ascending. */
    var times by mutableStateOf(DEFAULT_TIMES)
        private set

    /** Notification key → when it is due. */
    private val held = HashMap<String, Long>()
    /** Notification key → post time of the one that was delivered: an update of it goes into the next summary. */
    private val delivered = HashMap<String, Long>()
    private var loaded = false

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(c)
        displayAs = DisplayAs.entries.firstOrNull { it.name == p.getString("displayAs", null) } ?: DisplayAs.List
        summary = p.getBoolean("summary", false)
        apps = p.getStringSet("apps", null)?.toSet() ?: emptySet()
        times = p.getString("times", null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.sorted() ?: DEFAULT_TIMES
        fun read(name: String, into: HashMap<String, Long>) = p.getStringSet(name, null)?.forEach { e ->
            e.substringAfterLast('=').toLongOrNull()?.let { into[e.substringBeforeLast('=')] = it }
        }
        read("held", held); read("delivered", delivered)
    }

    private fun saveState(c: Context) = prefs(c).edit()
        .putStringSet("held", held.map { "${it.key}=${it.value}" }.toSet())
        .putStringSet("delivered", delivered.map { "${it.key}=${it.value}" }.toSet()).apply()

    fun setDisplayAs(c: Context, d: DisplayAs) { load(c); displayAs = d; prefs(c).edit().putString("displayAs", d.name).apply() }
    fun setSummary(c: Context, on: Boolean) { load(c); summary = on; prefs(c).edit().putBoolean("summary", on).apply() }
    fun setApp(c: Context, key: String, on: Boolean) {
        load(c); apps = if (on) apps + key else apps - key
        prefs(c).edit().putStringSet("apps", apps).apply()
    }
    fun setTimes(c: Context, list: List<Int>) {
        load(c); times = list.distinct().sorted()
        prefs(c).edit().putString("times", times.joinToString(",")).apply()
    }

    /** The next delivery after [now]; null without any time. */
    fun nextDelivery(now: Long): Long? = times.minOfOrNull { minutes ->
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, minutes / 60); set(Calendar.MINUTE, minutes % 60)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= now + SLACK_MS) cal.add(Calendar.DAY_OF_MONTH, 1)
        cal.timeInMillis
    }

    private fun exempt(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (sbn.isOngoing || !sbn.isClearable || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return true
        return n.category == Notification.CATEGORY_CALL || n.category == Notification.CATEGORY_ALARM ||
            n.category == Notification.CATEGORY_REMINDER || n.category == Notification.CATEGORY_NAVIGATION
    }

    /** How long [sbn] has to wait for the summary (ms), 0 = show it now. */
    fun holdFor(c: Context, sbn: StatusBarNotification, now: Long = System.currentTimeMillis()): Long {
        load(c)
        if (delivered[sbn.key] == sbn.postTime) return 0
        val due = held[sbn.key]
        if (due != null && now >= due - SLACK_MS) {
            held.remove(sbn.key); delivered[sbn.key] = sbn.postTime; saveState(c)
            return 0
        }
        if (!summary || NotificationBadges.key(sbn.packageName, sbn.user) !in apps || exempt(sbn)) return 0
        val until = due ?: nextDelivery(now) ?: return 0
        if (due == null) { held[sbn.key] = until; delivered.remove(sbn.key); saveState(c) }
        return until - now
    }

    /** Is [key] waiting for the next summary? */
    fun isHeld(key: String, now: Long = System.currentTimeMillis()) = (held[key] ?: 0) > now + SLACK_MS

    /** Did this one arrive in a summary? */
    fun inSummary(key: String, postTime: Long) = delivered[key] == postTime

    /** Forget what is gone: [active] = the keys Android shows now. */
    fun retain(c: Context, active: Set<String>, now: Long = System.currentTimeMillis()) {
        val a = delivered.keys.retainAll(active)
        val b = held.entries.removeAll { it.value < now - DAY_MS }
        if (a || b) saveState(c)
    }

    /** Tests: read the preferences again. */
    fun reset() { loaded = false; held.clear(); delivered.clear() }
}
