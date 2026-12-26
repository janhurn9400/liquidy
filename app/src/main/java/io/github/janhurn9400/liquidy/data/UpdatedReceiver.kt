package io.github.janhurn9400.liquidy.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * After an update: bring back the services Android may have left stopped (symbols over apps, badges)
 * without waiting for the launcher to be opened.
 */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        NotificationStore.ensureBound(c.applicationContext)
        PowerButtonService.keepEnabled(c.applicationContext)
        val done = goAsync() // stay alive for the delayed second look
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ done.finish() }, HOLD_MS)
    }

    private companion object { const val HOLD_MS = 8000L }
}
