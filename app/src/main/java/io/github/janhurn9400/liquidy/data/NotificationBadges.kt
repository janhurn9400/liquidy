package io.github.janhurn9400.liquidy.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.UserHandle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.mutableStateMapOf

/**
 * Counters for the red iOS badges from the real Android notifications (like Launcher3's "Notification dots", just with a number).
 * The same listener feeds the Notification Center ([NotificationStore]).
 * Needs notification access (Settings → apps with notification access); without access there are no badges.
 *
 * Count per app + user: sum of Notification.number (if the app sets a number) or 1 per notification;
 * ongoing ones (music, navigation, foreground services) and group summaries don't count.
 */
class NotificationBadges : NotificationListenerService() {

    override fun onListenerConnected() { NotificationStore.attach(this); live = this; LiveActivities.start(this); recount() }
    override fun onListenerDisconnected() { live = null; counts.clear(); NotificationStore.attach(null); LiveActivities.stop() }
    override fun onNotificationPosted(sbn: StatusBarNotification?, ranking: RankingMap?) {
        recount()
        // no banner for what is being held back
        if (sbn != null && MutedApps.remaining(this, sbn) == 0L && !NotificationOptions.isHeld(sbn.key)) io.github.janhurn9400.liquidy.ui.island.Banners.onPosted(this, sbn, ranking)
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = recount()

    private fun recount() {
        val posted = runCatching { activeNotifications }.getOrNull() ?: return
        // muted apps: neither a card nor a badge, Android keeps them until the mute ends
        // … and the ones waiting for the Scheduled Summary likewise
        NotificationOptions.retain(this, posted.mapTo(HashSet()) { it.key })
        val (held, shown) = posted.map { it to maxOf(MutedApps.remaining(this, it), NotificationOptions.holdFor(this, it)) }
            .partition { it.second > 0 }
        held.forEach { (sbn, ms) -> NotificationStore.holdBack(sbn, ms) }
        val all = shown.map { it.first }.toTypedArray()
        // the Notification Center's list comes from the same snapshot
        NotificationStore.update(this, all)
        LiveActivities.update(this, all)
        val next = HashMap<String, Int>()
        for (sbn in all) {
            val n = sbn.notification
            if (sbn.isOngoing || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) continue
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            val k = key(sbn.packageName, sbn.user)
            next[k] = (next[k] ?: 0) + if (n.number > 0) n.number else 1
        }
        // only write changes (Compose reads the map)
        counts.keys.filter { it !in next }.forEach { counts.remove(it) }
        next.forEach { (k, v) -> if (counts[k] != v) counts[k] = v }
    }

    companion object {
        private var live: NotificationBadges? = null
        /** Read everything again (an app was locked or hidden). */
        fun refresh() { live?.recount() }

        /** Package + user → count. */
        val counts = mutableStateMapOf<String, Int>()

        fun key(pkg: String, user: UserHandle) = "$pkg/${user.hashCode()}"
        fun countFor(app: AppEntry): Int = if (Tweaks.hideBadges) 0 else counts[key(app.component.packageName, app.user)] ?: 0

        fun hasAccess(c: Context): Boolean {
            val flat = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(c, NotificationBadges::class.java)
            return flat.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        /** Opens the system page where access is granted for exactly this service. */
        fun requestAccess(c: Context) {
            val detail = android.content.Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(c, NotificationBadges::class.java).flattenToString())
            runCatching { c.startActivity(detail) }.onFailure {
                runCatching { c.startActivity(android.content.Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            }
        }
    }
}
