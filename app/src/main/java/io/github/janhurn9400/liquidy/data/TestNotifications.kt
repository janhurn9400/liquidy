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
