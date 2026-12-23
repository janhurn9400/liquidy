package io.github.janhurn9400.liquidy.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.util.Calendar

/** Today's time in apps for the Screen Time widget, from Android's usage events ("Usage access"). */
object ScreenTime {
    class Day(val total: Long, val top: List<Pair<String, Long>>)

    /** (package, time, resumed) in order → ms per package up to [now]. */
    fun sum(events: List<Triple<String, Long, Boolean>>, now: Long): Map<String, Long> {
        val open = HashMap<String, Long>()
        val total = HashMap<String, Long>()
        for ((pkg, at, resumed) in events) {
            if (resumed) open.putIfAbsent(pkg, at)
            else open.remove(pkg)?.let { total[pkg] = (total[pkg] ?: 0) + (at - it) }
        }
        open.forEach { (pkg, since) -> total[pkg] = (total[pkg] ?: 0) + (now - since) }
        return total
    }

    /** null = no usage access. The launcher itself does not count. */
    fun today(c: Context, now: Long = System.currentTimeMillis()): Day? {
        val usm = c.getSystemService(UsageStatsManager::class.java) ?: return null
        val ops = c.getSystemService(android.app.AppOpsManager::class.java) ?: return null
        if (ops.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.packageName) !=
            android.app.AppOpsManager.MODE_ALLOWED) return null
        val start = Calendar.getInstance().apply {
            timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val events = runCatching { usm.queryEvents(start, now) }.getOrNull() ?: return null
        val list = ArrayList<Triple<String, Long, Boolean>>()
        val e = UsageEvents.Event()
        while (events.getNextEvent(e)) {
            val resumed = e.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            if (resumed || e.eventType == UsageEvents.Event.ACTIVITY_PAUSED) list += Triple(e.packageName, e.timeStamp, resumed)
        }
        val per = sum(list, now).filterKeys { it != c.packageName }
        val pm = c.packageManager
        return Day(per.values.sum(), per.entries.sortedByDescending { it.value }.take(3).map { (pkg, ms) ->
            runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg) to ms
        })
    }

    fun text(ms: Long): String { val m = ms / 60_000; return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m" }
}
