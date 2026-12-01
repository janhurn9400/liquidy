package io.github.janhurn9400.liquidy.notiftest

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Buttons that post notifications for trying Liquidy's Notification Center. Notifications for "made-up apps" carry
 * [EXTRA_APP] / [EXTRA_APP_COLOR]: Liquidy shows them as separate apps (own stack, name and icon), since one app can't
 * post as another.
 */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        col.addView(TextView(this).apply {
            text = "Notification Tester"; textSize = 26f; setPadding(0, 0, 0, 12)
        })
        col.addView(TextView(this).apply {
            text = "Posts notifications to try Liquidy's Notification Center: stacks, expanding, swiping, reply, actions."
            textSize = 15f; setPadding(0, 0, 0, 36)
        })
        fun button(label: String, act: () -> Unit) = col.addView(Button(this).apply {
            text = label; isAllCaps = false; textSize = 17f; gravity = Gravity.CENTER
            setOnClickListener { act(); Toast.makeText(this@MainActivity, "Posted: $label", Toast.LENGTH_SHORT).show() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 })
        button("Everything") { Notifs.everything(this) }
        button("Several apps (separate stacks)") { Notifs.apps(this) }
        button("Conversation with reply") { Notifs.conversation(this) }
        button("Group chat (3 people)") { Notifs.groupChat(this) }
        button("Picture") { Notifs.picture(this) }
        button("Buttons (actions)") { Notifs.actions(this) }
        button("Long text") { Notifs.longText(this) }
        button("One more in a stack") { Notifs.oneMore(this) }
        button("Clear all") { getSystemService(NotificationManager::class.java).cancelAll() }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(col) })
    }
}

/** Receives inline replies and adds them to the conversation. */
class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifs.KEY_REPLY)?.toString() ?: return
        Notifs.replies += text
        Notifs.conversation(c)
    }
}

object Notifs {
    const val EXTRA_APP = "liquidy.testApp"
    const val EXTRA_APP_COLOR = "liquidy.testAppColor"
    const val KEY_REPLY = "reply"
    private const val CHANNEL = "tests"
    private const val CONVERSATION_ID = 1
    val replies = mutableListOf<String>()
    private var next = 100

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java).also {
        it.createNotificationChannel(NotificationChannel(CHANNEL, "Tests", NotificationManager.IMPORTANCE_DEFAULT))
    }
    private fun ago(min: Int) = System.currentTimeMillis() - min * 60_000L
    private fun app(b: Notification.Builder, name: String, color: Int) = b.setGroup("app:$name")
        .addExtras(Bundle().apply { putString(EXTRA_APP, name); putInt(EXTRA_APP_COLOR, color) })
    private fun base(c: Context) = Notification.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setShowWhen(true)
    private fun open(c: Context) = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun gradient(w: Int, h: Int, a: Int, b: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP) })
    }

    fun everything(c: Context) { conversation(c); groupChat(c); apps(c); picture(c); actions(c); longText(c) }

    fun conversation(c: Context) {
        val me = Person.Builder().setName("You").build()
        val anna = Person.Builder().setName("Anna").build()
        val style = Notification.MessagingStyle(me).setConversationTitle("Anna")
            .addMessage("Are we still on for tonight?", ago(1), anna)
        replies.forEach { style.addMessage(it, System.currentTimeMillis(), me) }
        val pi = PendingIntent.getBroadcast(c, 0, Intent(c, ReplyReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val reply = Notification.Action.Builder(null, "Reply", pi).addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build()).build()
        nm(c).notify(CONVERSATION_ID, app(base(c), "Messages", 0xFF34C759.toInt()).setStyle(style).addAction(reply).setContentIntent(open(c)).build())
    }

    fun groupChat(c: Context) {
        val me = Person.Builder().setName("You").build()
        val style = Notification.MessagingStyle(me).setConversationTitle("Weekend trip").setGroupConversation(true)
            .addMessage("Train leaves at 9:40", ago(14), Person.Builder().setName("Ben").build())
            .addMessage("I'll bring snacks 🍪", ago(9), Person.Builder().setName("Mia").build())
            .addMessage("See you at the station!", ago(2), Person.Builder().setName("Leo").build())
        nm(c).notify(next++, app(base(c), "Messages", 0xFF34C759.toInt()).setStyle(style).setContentIntent(open(c)).build())
    }

    fun apps(c: Context) {
        data class N(val app: String, val color: Int, val title: String, val text: String, val min: Int, val thumb: Pair<Int, Int>? = null)
        listOf(
            N("Parcels", 0xFFFF9500.toInt(), "Package delivered", "Your parcel was left at the front door.", 3),
            N("Parcels", 0xFFFF9500.toInt(), "Out for delivery", "Your parcel arrives today between 10 and 12.", 95),
            N("News", 0xFFFF3B30.toInt(), "Morning Briefing", "Storms expected across the north tonight, travel disruption likely.", 12, 0xFF2E5E8C.toInt() to 0xFF8FB8D8.toInt()),
            N("News", 0xFFFF3B30.toInt(), "Sport", "Late winner sends the home side top of the table.", 40, 0xFF2E7D32.toInt() to 0xFFA5D6A7.toInt()),
            N("News", 0xFFFF3B30.toInt(), "Tech", "New foldables are thinner and lighter than ever.", 70, 0xFF5E35B1.toInt() to 0xFFD1C4E9.toInt()),
            N("Calendar", 0xFF007AFF.toInt(), "Dentist", "In 30 minutes – Main Street 12", 1),
            N("Fitness", 0xFFFF2D55.toInt(), "Close your rings", "You're 20 minutes away from your exercise goal.", 25),
            N("Bank", 0xFF5856D6.toInt(), "Card payment", "€ 12.40 at Corner Café", 6),
        ).forEach { n ->
            val b = app(base(c), n.app, n.color).setContentTitle(n.title).setContentText(n.text)
                .setStyle(Notification.BigTextStyle().bigText(n.text)).setWhen(ago(n.min)).setContentIntent(open(c))
            n.thumb?.let { (a, z) -> b.setLargeIcon(gradient(128, 128, a, z)) }
            nm(c).notify(next++, b.build())
        }
    }

    fun picture(c: Context) {
        val pic = gradient(1200, 675, 0xFFFF7E5F.toInt(), 0xFF6A4CFF.toInt())
        nm(c).notify(next++, app(base(c), "Photos", 0xFFFFCC00.toInt()).setContentTitle("Memories")
            .setContentText("A new memory is ready: Summer by the sea").setWhen(ago(4))
            .setStyle(Notification.BigPictureStyle().bigPicture(pic)).setContentIntent(open(c)).build())
    }

    fun actions(c: Context) {
        fun act(label: String) = Notification.Action.Builder(null, label, open(c)).build()
        nm(c).notify(next++, app(base(c), "Mail", 0xFF0A84FF.toInt()).setContentTitle("Jonas Weber")
            .setContentText("Re: Project plan — looks good, two small changes inside.").setWhen(ago(7))
            .addAction(act("Archive")).addAction(act("Mark as Read")).addAction(act("Reply")).setContentIntent(open(c)).build())
    }

    fun longText(c: Context) {
        val t = "Your weekly summary is ready. Screen time was down 12 % compared to last week, with an average of " +
            "3 h 41 min a day. You picked up your phone 64 times a day and received 212 notifications."
        nm(c).notify(next++, app(base(c), "Screen Time", 0xFF5E5CE6.toInt()).setContentTitle("Weekly Report")
            .setContentText(t).setStyle(Notification.BigTextStyle().bigText(t)).setWhen(ago(30)).setContentIntent(open(c)).build())
    }

    private val more = listOf("Your order has shipped.", "Price drop on an item you like.", "Your package is nearby.", "Delivery rescheduled to tomorrow.")
    fun oneMore(c: Context) {
        nm(c).notify(next++, app(base(c), "Parcels", 0xFFFF9500.toInt()).setContentTitle("Update")
            .setContentText(more[next % more.size]).setWhen(System.currentTimeMillis()).setContentIntent(open(c)).build())
    }
}
