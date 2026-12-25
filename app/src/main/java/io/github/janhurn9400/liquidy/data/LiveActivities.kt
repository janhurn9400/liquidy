package io.github.janhurn9400.liquidy.data

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/**
 * What the Dynamic Island and the lock screen's Live Activities show: the playing music (media session) and the ongoing
 * notifications that stand for something with a beginning and an end — calls, directions, timers and stopwatches, and
 * whatever an app itself asks to be promoted (Android 16's Live Updates). Plain ongoing notifications (sync, VPN,
 * downloads) stay out. Fed by [NotificationBadges]; nothing is stored.
 */
object LiveActivities {
    /** In the order of who gets the island when several run. */
    enum class Kind { Call, Navigation, Timer, Other, Music }

    class Action(val title: String, val intent: PendingIntent, val ends: Boolean, val answers: Boolean)

    class Activity(
        val key: String,
        val kind: Kind,
        val pkg: String,
        val appLabel: String,
        val title: String,
        val text: String,
        /** Very short status an app offers for a chip ("5 min"), or null. */
        val short: String?,
        val icon: ImageBitmap?,
        /** The notification's own picture: the turn arrow, the caller … */
        val picture: ImageBitmap?,
        /** Wall-clock time the running clock counts from or down to, null = none. */
        val clock: Long?,
        val countDown: Boolean,
        /** 0…1, null = none. */
        val progress: Float?,
        val actions: List<Action>,
        val open: PendingIntent?,
        /** An incoming call: shown expanded right away. */
        val ringing: Boolean = false,
        /** When this run of the clock was first seen (ms), for the ring of a countdown. */
        val seen: Long = System.currentTimeMillis(),
        /** The notification's style and the names of its extras, for [describe]. */
        val layout: String = "",
    )

    private var fromNotifications by mutableStateOf<List<Activity>>(emptyList())
    private var music by mutableStateOf<Activity?>(null)
    /** Swiped away on the lock screen: gone until the activity ends or the music starts again. */
    private var cleared by mutableStateOf<Set<String>>(emptySet())

    /** Everything running, the most important first. */
    val all: List<Activity> get() = (fromNotifications + listOfNotNull(music)).sortedBy { it.kind.ordinal }
    /** The same without what was cleared on the lock screen. */
    val onLockScreen: List<Activity> get() = all.filter { it.key !in cleared }

    /** The island drops music that was cleared on the lock screen too, like the original's; calls and timers stay. */
    val onIsland: List<Activity> get() = all.filter { it.kind != Kind.Music || it.key !in cleared }

    fun clear(a: Activity) { cleared = cleared + a.key }

    /** Tap: the app at the right place. Needs the launcher or the accessibility service in front (background starts). */
    fun open(c: Context, a: Activity): Boolean {
        val pi = a.open
        if (pi != null && NotificationStore.send(c, pi)) return true
        val i = c.packageManager.getLaunchIntentForPackage(a.pkg) ?: return false
        return runCatching { c.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    fun perform(c: Context, action: Action) = NotificationStore.send(c, action.intent)

    // ── ongoing notifications ────────────────────────────────────────────────

    private class Cached(val postTime: Long, val activity: Activity?)
    private val cache = HashMap<String, Cached>()

    internal fun update(c: Context, posted: Array<StatusBarNotification>) {
        // a locked or hidden app shows nothing of what it is doing
        val next = posted.filter { AppLocks.of(c, it.packageName, it.user) == AppLocks.State.Open }.mapNotNull { sbn ->
            val old = cache[sbn.key]
            if (old != null && old.postTime == sbn.postTime) return@mapNotNull old.activity
            runCatching { read(c, sbn) }.getOrNull().also { cache[sbn.key] = Cached(sbn.postTime, it) }
        }
        cache.keys.retainAll(posted.map { it.key }.toSet())
        fromNotifications = next
        cleared = cleared.filter { k -> k == music?.key || next.any { it.key == k } }.toSet()
    }

    internal fun kindOf(sbn: StatusBarNotification): Kind? {
        val n = sbn.notification
        val x = n.extras ?: return null
        val ongoing = sbn.isOngoing || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0
        // music comes from the media session, group summaries have nothing of their own to show
        if (!ongoing || x.containsKey(Notification.EXTRA_MEDIA_SESSION) || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        val clock = x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
        val metric = x.getString(Notification.EXTRA_TEMPLATE)?.endsWith("MetricStyle") == true
        return when {
            n.category == Notification.CATEGORY_CALL || x.getString(Notification.EXTRA_TEMPLATE)?.endsWith("CallStyle") == true -> Kind.Call
            n.category == Notification.CATEGORY_NAVIGATION -> Kind.Navigation
            clock && (n.category == Notification.CATEGORY_STOPWATCH || n.category == Notification.CATEGORY_ALARM ||
                x.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)) -> Kind.Timer
            // Android 17's metric notifications (timers, stopwatches, workouts …): a running time shows as a timer
            metric && promoted(n) && n.category.let { it == Notification.CATEGORY_STOPWATCH || it == Notification.CATEGORY_ALARM } -> Kind.Timer
            promoted(n) -> Kind.Other
            else -> null
        }
    }

    private fun promoted(n: Notification) = n.flags and FLAG_PROMOTED != 0 || n.extras?.getBoolean(EXTRA_REQUEST_PROMOTED) == true

    /** What a metric notification shows: a running clock, or a fixed text. */
    private class Shown(val clock: Long?, val countDown: Boolean?, val text: String?)

    private fun metricOf(c: Context, n: Notification): Shown? {
        if (Build.VERSION.SDK_INT < METRIC_SDK) return null
        return runCatching {
            val style = Notification.Builder.recoverBuilder(c, n).style as? Notification.MetricStyle ?: return null
            val value = (style.criticalMetric ?: style.metrics.firstOrNull())?.value
            when (value) {
                is Notification.Metric.TimeDifference -> {
                    val paused = value.pausedDuration
                    if (paused != null) Shown(null, value.isTimer, android.text.format.DateUtils.formatElapsedTime(paused.seconds))
                    else {
                        // the zero point is either wall-clock time or time since boot
                        val zero = value.zeroTime?.toEpochMilli()
                            ?: value.zeroElapsedRealtime?.let { System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime() + it }
                        zero?.let { Shown(it, value.isTimer, null) }
                    }
                }
                is Notification.Metric.FixedText -> Shown(null, null, value.value.toString())
                is Notification.Metric.FixedInt -> Shown(null, null, listOfNotNull(value.value, value.unit).joinToString(" "))
                else -> null
            }
        }.onFailure { android.util.Log.w("LiveActivities", "metric", it) }.getOrNull()
    }

    /** For the service's dump: how each activity was understood — names and flags only, never what it says. */
    fun describe(): List<String> = all.map {
        "${it.kind} ${it.pkg} clock=${it.clock != null} countDown=${it.countDown} short=${it.short != null} progress=${it.progress != null} actions=${it.actions.size} ${it.layout}"
    }

    private fun read(c: Context, sbn: StatusBarNotification): Activity? {
        val kind = kindOf(sbn) ?: return null
        val n = sbn.notification
        val x = n.extras
        fun text(k: String) = x.getCharSequence(k)?.toString()?.trim().orEmpty()
        val pm = c.packageManager
        val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        @Suppress("DEPRECATION") val hangUp = listOf("android.hangUpIntent", "android.declineIntent").mapNotNull { x.getParcelable(it) as? PendingIntent }
        @Suppress("DEPRECATION") val answer = x.getParcelable("android.answerIntent") as? PendingIntent
        val given = n.actions.orEmpty().mapNotNull { a ->
            val pi = a.actionIntent ?: return@mapNotNull null
            if (a.remoteInputs?.any { it.allowFreeFormInput } == true) return@mapNotNull null // typing needs the app
            Action(a.title?.toString().orEmpty(), pi, ends = pi in hangUp, answers = pi == answer)
        }
        // CallStyle keeps its buttons in the extras; some versions add them to the actions, some don't
        val calls = hangUp.filter { h -> given.none { it.intent == h } }.map { Action(c.getString(io.github.janhurn9400.liquidy.R.string.island_end), it, ends = true, answers = false) } +
            listOfNotNull(answer?.takeIf { a -> given.none { it.intent == a } }?.let { Action(c.getString(io.github.janhurn9400.liquidy.R.string.island_answer), it, ends = false, answers = true) })
        val max = x.getInt(Notification.EXTRA_PROGRESS_MAX)
        val metric = metricOf(c, n)
        return Activity(
            key = sbn.key, kind = if (metric?.clock != null) Kind.Timer else kind, pkg = sbn.packageName, appLabel = label,
            title = text(Notification.EXTRA_TITLE).ifEmpty { label }, text = text(Notification.EXTRA_TEXT),
            short = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) n.shortCriticalText?.takeIf { it.isNotBlank() } ?: metric?.text else metric?.text,
            icon = runCatching { pm.getApplicationIcon(sbn.packageName).toBitmap(ICON_PX, ICON_PX).asImageBitmap() }.getOrNull(),
            picture = runCatching { n.getLargeIcon()?.loadDrawable(c)?.toBitmap(PICTURE_PX, PICTURE_PX)?.asImageBitmap() }.getOrNull(),
            clock = metric?.clock ?: n.`when`.takeIf { x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && it > 0 },
            countDown = metric?.countDown ?: x.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
            progress = if (max > 0 && !x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) (x.getInt(Notification.EXTRA_PROGRESS).toFloat() / max).coerceIn(0f, 1f) else null,
            actions = given + calls, open = n.contentIntent,
            ringing = kind == Kind.Call && answer != null,
            // the same countdown posted again (many clocks do that every second) keeps its start
            seen = cache[sbn.key]?.activity?.takeIf { x.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN) && kotlin.math.abs((it.clock ?: 0) - n.`when`) < SAME_RUN_MS }?.seen
                ?: System.currentTimeMillis(),
            layout = "template=${x.getString(Notification.EXTRA_TEMPLATE)?.substringAfterLast('$')} extras=${x.keySet().sorted()}",
        )
    }

    // ── music ────────────────────────────────────────────────────────────────

    private const val METRIC_SDK = 37   // Android 17: Notification.MetricStyle
    private val main = Handler(Looper.getMainLooper())
    private var sessions: MediaSessionManager? = null
    private var watched: List<MediaController> = emptyList()
    private var app: Context? = null
    private val onSessions = MediaSessionManager.OnActiveSessionsChangedListener { watch(it.orEmpty()) }
    private val onSession = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = musicChanged()
        override fun onMetadataChanged(metadata: MediaMetadata?) = musicChanged()
        override fun onSessionDestroyed() = musicChanged()
    }
    private val endMusic = Runnable { music = null }

    /** With the notification listener connected (media sessions need its access). */
    internal fun start(s: NotificationListenerService) {
        stop()
        app = s.applicationContext
        runCatching {
            val m = s.getSystemService(MediaSessionManager::class.java)
            val me = ComponentName(s, NotificationBadges::class.java)
            m.addOnActiveSessionsChangedListener(onSessions, me, main)
            sessions = m
            watch(m.getActiveSessions(me))
        }.onFailure { android.util.Log.w("LiveActivities", "media sessions", it) }
    }

    internal fun stop() {
        runCatching { sessions?.removeOnActiveSessionsChangedListener(onSessions) }
        sessions = null
        watched.forEach { it.unregisterCallback(onSession) }; watched = emptyList()
        main.removeCallbacks(endMusic)
        music = null; fromNotifications = emptyList(); cache.clear()
    }

    private fun watch(list: List<MediaController>) {
        watched.forEach { it.unregisterCallback(onSession) }
        watched = list
        list.forEach { it.registerCallback(onSession, main) }
        musicChanged()
    }

    private fun musicChanged() {
        val c = app ?: return
        SystemControls.refreshMedia(c)
        val m = SystemControls.media.value
        if (m == null || m.title.isBlank() || AppLocks.of(c, m.controller.packageName, android.os.Process.myUserHandle()) != AppLocks.State.Open) { main.removeCallbacks(endMusic); music = null; return }
        val before = music
        val key = "music:${m.controller.packageName}"
        if (m.playing) {
            main.removeCallbacks(endMusic); paused = false
            // cleared, then played again: back
            if (key in cleared && wasPaused) cleared = cleared - key
            wasPaused = false
        } else {
            wasPaused = true
            if (before == null) return // was never playing: nothing to show
            // paused: stays a while so it can go on from there
            if (!paused) { paused = true; main.removeCallbacks(endMusic); main.postDelayed(endMusic, MUSIC_LINGER_MS) }
        }
        val pm = c.packageManager
        val pkg = m.controller.packageName
        music = Activity(key, Kind.Music, pkg,
            appLabel = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg),
            title = m.title, text = m.artist, short = null,
            icon = if (before?.pkg == pkg) before.icon else runCatching { pm.getApplicationIcon(pkg).toBitmap(ICON_PX, ICON_PX).asImageBitmap() }.getOrNull(),
            picture = m.art?.asImageBitmap(), clock = null, countDown = false, progress = null, actions = emptyList(),
            open = m.controller.sessionActivity)
    }
    private var paused = false
    private var wasPaused = false

    private const val FLAG_PROMOTED = 0x40000 // Notification.FLAG_PROMOTED_ONGOING (Android 16)
    private const val EXTRA_REQUEST_PROMOTED = "android.requestPromotedOngoing"
    private const val SAME_RUN_MS = 2000L
    private const val ICON_PX = 120
    private const val PICTURE_PX = 192
    private const val MUSIC_LINGER_MS = 60_000L // [ESTIMATED]
}
