package io.github.janhurn9400.liquidy.data

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/**
 * The active notifications for our Notification Center, read by [NotificationBadges] (the NotificationListenerService
 * the badges already use). Everything a card needs is copied out of the StatusBarNotification once per post
 * (title, text, big picture, MessagingStyle messages, actions incl. RemoteInput quick reply), so Compose only reads
 * plain data. Ongoing ones (music, navigation, foreground services) stay out, like the original's list.
 */
object NotificationStore {

    class Message(val sender: CharSequence?, val text: CharSequence)

    class Action(val title: CharSequence, val intent: PendingIntent, val remoteInput: RemoteInput?)

    class Item(
        val key: String,
        val pkg: String,
        val user: UserHandle,
        val appLabel: String,
        /** Package + user: one stack per app (the original's "Automatic" grouping). */
        val stackKey: String,
        val title: CharSequence?,
        val text: CharSequence?,
        val picture: ImageBitmap?,
        /** Sender photo / large icon (shown at the right, like the original's attachment thumbnail). */
        val largeIcon: ImageBitmap?,
        /** The app's own icon (fallback when the launcher has none, e.g. system packages without a launcher entry). */
        val appIcon: ImageBitmap?,
        val time: Long,
        val messages: List<Message>,
        val actions: List<Action>,
        val contentIntent: PendingIntent?,
        val autoCancel: Boolean,
        val clearable: Boolean,
        internal val postTime: Long,
        /** The app marked it VISIBILITY_SECRET: never on a locked screen. */
        val secret: Boolean = false,
    ) {
        val replyAction: Action? get() = actions.firstOrNull { it.remoteInput != null }
    }

    /** Newest first. */
    var items by mutableStateOf<List<Item>>(emptyList())
        private set

    @Volatile private var service: NotificationListenerService? = null
    private val cache = HashMap<String, Item>()

    /** Asks Android to (re)bind the listener when access is granted but it isn't connected (e.g. right after an update). */
    fun ensureBound(c: Context) {
        if (service != null || !NotificationBadges.hasAccess(c)) return
        runCatching { NotificationListenerService.requestRebind(android.content.ComponentName(c, NotificationBadges::class.java)) }
    }

    internal fun attach(s: NotificationListenerService?) { service = s; if (s == null) { items = emptyList(); cache.clear() } }

    /** Called by the listener on every change with all active notifications. */
    internal fun update(c: Context, all: Array<StatusBarNotification>) {
        // group summaries only when the group has no children of its own (then the summary is the only content)
        val childGroups = all.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 && it.notification.group != null }
            .map { it.groupKey }.toSet()
        val next = ArrayList<Item>()
        val seen = HashSet<String>()
        for (sbn in all) {
            val n = sbn.notification
            if (sbn.isOngoing || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) continue
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0 && sbn.groupKey in childGroups) continue
            val lock = AppLocks.of(c, sbn.packageName, sbn.user)
            if (lock == AppLocks.State.Hidden) continue
            seen += sbn.key
            val old = cache[sbn.key]
            val item = if (old != null && old.postTime == sbn.postTime) old else runCatching { read(c, sbn) }
                .onFailure { android.util.Log.w("NcStore", "can't read ${sbn.key}", it) }.getOrNull() ?: continue
            cache[sbn.key] = item
            val shown = if (lock == AppLocks.State.Locked) veiled(c, item) else item
            next += if (NotificationOptions.inSummary(sbn.key, sbn.postTime)) shown.inStack(NotificationOptions.SUMMARY_KEY) else shown
        }
        cache.keys.retainAll(seen)
        next.sortByDescending { it.time }
        items = next
    }

    private fun Item.inStack(k: String) = Item(key, pkg, user, appLabel, k, title, text, picture, largeIcon, appIcon,
        time, messages, actions, contentIntent, autoCancel, clearable, postTime, secret)

    /** [all] as the lock screen may show them: secret ones left out, and without previews only that there is something. */
    fun forLockScreen(c: Context, all: List<Item>): List<Item> {
        val shown = all.filterNot { it.secret }
        return if (LockScreen.redact) shown.map { veiled(c, it) } else shown
    }

    /** Without "Notification Center" while locked: only what has arrived since the lock screen came up. */
    fun since(all: List<Item>, time: Long): List<Item> = all.filter { it.postTime >= time }

    /** From a locked app (or on the lock screen without previews): that there is something, not what. */
    private fun veiled(c: Context, i: Item) = Item(i.key, i.pkg, i.user, i.appLabel, i.stackKey, title = i.appLabel,
        text = c.getString(io.github.janhurn9400.liquidy.R.string.lock_notification), picture = null, largeIcon = null, appIcon = i.appIcon,
        time = i.time, messages = emptyList(), actions = emptyList(), contentIntent = i.contentIntent, autoCancel = i.autoCancel,
        clearable = i.clearable, postTime = i.postTime, secret = i.secret)

    private fun read(c: Context, sbn: StatusBarNotification): Item? {
        val n = sbn.notification
        val x = n.extras ?: Bundle()
        val messages = readMessages(x)
        // conversations: the conversation's name (group) or the last sender, never Android's "Name: Name" big title
        val title = if (messages.isNotEmpty()) x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: messages.lastOrNull { it.sender != null }?.sender ?: x.getCharSequence(Notification.EXTRA_TITLE)
        else x.getCharSequence(Notification.EXTRA_TITLE_BIG) ?: x.getCharSequence(Notification.EXTRA_TITLE)
        val text = x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT)
            ?: x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n")
        if (title.isNullOrBlank() && text.isNullOrBlank() && messages.isEmpty()) return null
        val pm = c.packageManager
        val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        val picture = readPicture(c, x)
        val large = runCatching { n.getLargeIcon()?.loadDrawable(c)?.toBitmap(LARGE_PX, LARGE_PX)?.asImageBitmap() }.getOrNull()
        val actions = n.actions.orEmpty().mapNotNull { a ->
            val pi = a.actionIntent ?: return@mapNotNull null
            Action(a.title ?: "", pi, a.remoteInputs?.firstOrNull { it.allowFreeFormInput })
        }
        // debug test notifications standing for made-up apps (TestNotifications.postApps): own stack, name and icon
        val testApp = if (sbn.packageName == TESTER_PKG ||
            (sbn.packageName == c.packageName && (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0))
            x.getString(TestNotifications.EXTRA_APP) else null
        return Item(
            key = sbn.key, pkg = sbn.packageName, user = sbn.user, appLabel = testApp ?: label,
            stackKey = NotificationBadges.key(sbn.packageName, sbn.user) + (testApp?.let { ":$it" } ?: ""),
            title = title, text = if (messages.isNotEmpty()) null else text, picture = picture,
            largeIcon = if (picture == null) large else null,
            appIcon = if (testApp != null) testIcon(testApp, x.getInt(TestNotifications.EXTRA_APP_COLOR))
                else runCatching { pm.getApplicationIcon(sbn.packageName).toBitmap(ICON_PX, ICON_PX).asImageBitmap() }.getOrNull(),
            time = if (n.`when` > 0) n.`when` else sbn.postTime, messages = messages, actions = actions,
            contentIntent = n.contentIntent, autoCancel = n.flags and Notification.FLAG_AUTO_CANCEL != 0,
            clearable = sbn.isClearable, postTime = sbn.postTime, secret = n.visibility == Notification.VISIBILITY_SECRET,
        )
    }

    /** MessagingStyle: the last few messages (Notification.EXTRA_MESSAGES holds one bundle per message). */
    /** A plain coloured app tile with the initial, for the made-up test apps. */
    private fun testIcon(app: String, color: Int): ImageBitmap {
        val bm = android.graphics.Bitmap.createBitmap(ICON_PX, ICON_PX, android.graphics.Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(bm)
        cv.drawRoundRect(0f, 0f, ICON_PX.toFloat(), ICON_PX.toFloat(), ICON_PX * 0.225f, ICON_PX * 0.225f,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = android.graphics.Color.WHITE; textSize = ICON_PX * 0.5f; textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        cv.drawText(app.take(1), ICON_PX / 2f, ICON_PX / 2f - (p.descent() + p.ascent()) / 2, p)
        return bm.asImageBitmap()
    }

    private fun readMessages(x: Bundle): List<Message> {
        @Suppress("DEPRECATION")
        val arr = x.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return emptyList()
        return arr.mapNotNull { p ->
            val b = p as? Bundle ?: return@mapNotNull null
            val t = b.getCharSequence("text") ?: return@mapNotNull null
            @Suppress("DEPRECATION")
            val sender = (b.getParcelable("sender_person") as? android.app.Person)?.name ?: b.getCharSequence("sender")
            Message(sender, t)
        }.takeLast(MAX_MESSAGES)
    }

    private fun readPicture(c: Context, x: Bundle): ImageBitmap? = runCatching {
        @Suppress("DEPRECATION")
        val v = x.get(Notification.EXTRA_PICTURE_ICON) ?: x.get(Notification.EXTRA_PICTURE)
        val bmp = when (v) {
            is Bitmap -> v
            is Icon -> v.loadDrawable(c)?.toBitmap()
            else -> null
        } ?: return@runCatching null
        // big pictures can be huge; the card shows them at most ≈ 400 pt wide
        val s = (PICTURE_MAX_PX.toFloat() / maxOf(bmp.width, bmp.height)).coerceAtMost(1f)
        (if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt().coerceAtLeast(1), (bmp.height * s).toInt().coerceAtLeast(1), true) else bmp)
            .asImageBitmap()
    }.getOrNull()

    // ── actions ──────────────────────────────────────────────────────────────

    /** The launcher is in front, so it may let the app's PendingIntent start an activity (Android 14+ needs the opt-in). */
    private fun sendOptions(): Bundle? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
    else null

    /** Fires an app's PendingIntent from the launcher or an overlay of the accessibility service. */
    fun send(c: Context, pi: PendingIntent): Boolean = runCatching { pi.send(c, 0, null, null, null, null, sendOptions()) }.isSuccess

    /** Tap on a card: the app's content intent; auto-cancel ones disappear like in Android's shade. */
    fun open(c: Context, item: Item): Boolean {
        val pi = item.contentIntent ?: return false
        if (AppLocks.of(c, item.pkg, item.user) != AppLocks.State.Open) {
            AppLocks.unlock(c, item.appLabel) { if (send(c, pi) && item.autoCancel) dismiss(item) }
            return true
        }
        val ok = send(c, pi)
        if (ok && item.autoCancel) dismiss(item)
        return ok
    }

    fun dismiss(item: Item) {
        // optimistic: the card is already gone when the swipe ends, the listener confirms
        items = items.filter { it.key != item.key }
        runCatching { service?.cancelNotification(item.key) }
    }

    fun dismissAll(list: List<Item>) {
        val keys = list.map { it.key }.toSet()
        items = items.filter { it.key !in keys }
        runCatching { service?.cancelNotifications(keys.toTypedArray()) }
    }

    /** Options › Mute: the app of [list] stays quiet for [ms] — what is there now and what it posts meanwhile
     *  ([MutedApps]); Android brings all of it back afterwards. */
    fun mute(c: Context, list: List<Item>, ms: Long) {
        val first = list.firstOrNull() ?: return
        // made-up test apps share one package: only their cards are hidden
        if (first.stackKey == NotificationBadges.key(first.pkg, first.user)) MutedApps.mute(c, first.stackKey, first.appLabel, ms)
        snooze(list, ms)
    }

    /** A notification of a muted app arrived: hand it back to Android until [ms] from now. */
    internal fun holdBack(sbn: StatusBarNotification, ms: Long) { runCatching { service?.snoozeNotification(sbn.key, ms) } }

    private fun snooze(list: List<Item>, ms: Long) {
        val keys = list.map { it.key }.toSet()
        items = items.filter { it.key !in keys }
        keys.forEach { k -> runCatching { service?.snoozeNotification(k, ms) } }
    }

    /** Options › View Settings: the app's notification settings in Android. */
    fun openSettings(c: Context, item: Item) {
        runCatching {
            c.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, item.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Inline quick reply: fill the action's RemoteInput and send its PendingIntent (the app updates its notification). */
    fun reply(c: Context, action: Action, text: String): Boolean {
        val ri = action.remoteInput ?: return false
        val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        RemoteInput.addResultsToIntent(arrayOf(ri), intent, Bundle().apply { putCharSequence(ri.resultKey, text) })
        RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
        return runCatching { action.intent.send(c, 0, intent, null, null, null, sendOptions()) }.isSuccess
    }

    /** Any other action button (e.g. "Mark as read"). */
    fun perform(c: Context, action: Action): Boolean =
        send(c, action.intent)

    /** The separate Notification Tester app (module :notiftest): its made-up apps get their own stacks too. */
    const val TESTER_PKG = "io.github.janhurn9400.liquidy.notiftest"
    private const val LARGE_PX = 128
    private const val ICON_PX = 120
    private const val PICTURE_MAX_PX = 1200
    private const val MAX_MESSAGES = 6
}
