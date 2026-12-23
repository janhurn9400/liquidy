package io.github.janhurn9400.liquidy.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** Focus from the Control Center "For 1 hour" / "Until this evening": Do Not Disturb is switched off again then. */
object FocusTimer {
    const val EVENING_HOUR = 19   // [ESTIMATED] the original's "Until this evening"

    class Receiver : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val nm = c.getSystemService(android.app.NotificationManager::class.java) ?: return
            val off = nm.isNotificationPolicyAccessGranted && runCatching {
                nm.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALL)
            }.isSuccess
            if (!off) Privileged.run("cmd notification set_dnd off")
        }
    }

    private fun intent(c: Context) = PendingIntent.getBroadcast(c, 0, Intent(c, Receiver::class.java), PendingIntent.FLAG_IMMUTABLE)

    fun schedule(c: Context, at: Long) {
        c.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(c))
    }

    fun cancel(c: Context) { c.getSystemService(AlarmManager::class.java)?.cancel(intent(c)) }

    /** Today at [EVENING_HOUR]; null once that has passed. */
    fun evening(now: Long = System.currentTimeMillis()): Long? = Calendar.getInstance().apply {
        timeInMillis = now; set(Calendar.HOUR_OF_DAY, EVENING_HOUR); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis.takeIf { it > now }
}
