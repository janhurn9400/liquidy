package io.github.janhurn9400.liquidy.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Debug builds only (`am start … --ez testnotif true`): posts a conversation notification with a quick reply action,
 * so the Notification Center's reply can be tried in the emulator. The reply lands here and is appended to the
 * conversation (logcat tag `NcTest`).
 */
class TestNotifications : BroadcastReceiver() {

    override fun onReceive(c: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY)?.toString() ?: return
        Log.i("NcTest", "reply: $text")
        replies += text
        post(c)
    }

    companion object {
        private const val CHANNEL = "nc_test"
        private const val KEY = "reply"
        private const val ID = 4242
        private val replies = mutableListOf<String>()

        fun post(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Test", NotificationManager.IMPORTANCE_DEFAULT))
            val me = Person.Builder().setName("You").build()
            val anna = Person.Builder().setName("Anna").build()
            val style = Notification.MessagingStyle(me).setConversationTitle("Anna")
                .addMessage("Are we still on for tonight?", System.currentTimeMillis() - 60_000, anna)
            replies.forEach { style.addMessage(it, System.currentTimeMillis(), me) }
            val pi = PendingIntent.getBroadcast(c, 0, Intent(c, TestNotifications::class.java),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val reply = Notification.Action.Builder(null, "Reply", pi)
                .addRemoteInput(RemoteInput.Builder(KEY).setLabel("Reply").build()).build()
            val n = Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.sym_action_chat)
                .setStyle(style)
                .addAction(reply)
                .build()
            nm.notify(ID, n)
        }

        /** Extra key: the made-up app a debug test notification stands for (see [NotificationStore]: own stack, name, icon). */
        const val EXTRA_APP = "liquidy.testApp"
        const val EXTRA_APP_COLOR = "liquidy.testAppColor"

        /**
         * Notifications "from" several made-up apps (debug builds only): Android doesn't let us post as other apps and
         * no longer shows the shell's test notifications (Android 17), so these carry the app they stand for and the
         * Notification Center stacks them per app — to try stacks, expanding and swiping with more than one app.
         */
        fun postApps(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Test", NotificationManager.IMPORTANCE_DEFAULT))
            data class N(val app: String, val color: Int, val title: String, val text: String, val minAgo: Int, val thumb: Int? = null)
            listOf(
                N("Parcels", 0xFFFF9500.toInt(), "Package delivered", "Your parcel was left at the front door.", 3),
                N("Parcels", 0xFFFF9500.toInt(), "Out for delivery", "Your parcel arrives today between 10 and 12.", 95),
                N("News", 0xFFFF3B30.toInt(), "Morning Briefing", "Storms expected across the north tonight, travel disruption likely.", 12, 0xFF5E8CA8.toInt()),
                N("News", 0xFFFF3B30.toInt(), "Sport", "Late winner sends the home side top of the table.", 40, 0xFF4E9A5B.toInt()),
                N("News", 0xFFFF3B30.toInt(), "Tech", "New foldables are thinner and lighter than ever.", 70, 0xFF8A6BBE.toInt()),
                N("Calendar", 0xFF007AFF.toInt(), "Dentist", "In 30 minutes – Main Street 12", 1),
                N("Fitness", 0xFF34C759.toInt(), "Close your rings", "You're 20 minutes away from your exercise goal.", 25),
            ).forEachIndexed { i, n ->
                val b = Notification.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(n.title).setContentText(n.text).setStyle(Notification.BigTextStyle().bigText(n.text))
                    .setWhen(System.currentTimeMillis() - n.minAgo * 60_000L).setShowWhen(true)
                    .setGroup("test:${n.app}").addExtras(android.os.Bundle().apply { putString(EXTRA_APP, n.app); putInt(EXTRA_APP_COLOR, n.color) })
                n.thumb?.let { col ->
                    val bm = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(col) }
                    b.setLargeIcon(bm)
                }
                nm.notify(ID + 10 + i, b.build())
            }
        }

        /** Two more plain ones from the same app → a stack of three. */
        fun postMore(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java)
            listOf("Ben" to "Lunch at 12? I found a new place near the station.", "Reminder" to "Call the bakery about the cake")
                .forEachIndexed { i, (t, x) ->
                    nm.notify(ID + 1 + i, Notification.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle(t).setContentText(x).setStyle(Notification.BigTextStyle().bigText(x))
                        .setWhen(System.currentTimeMillis() - (i + 2) * 600_000L).setShowWhen(true).build())
                }
        }
    }
}
