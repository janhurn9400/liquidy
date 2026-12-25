package io.github.janhurn9400.liquidy.data

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * "Show on Wake": the Notification Center stands in front of Android's lock screen as Liquidy's own
 * (ui/lock/LockScreenActivity). Android keeps the lock itself — a swipe up asks it for the PIN / fingerprint, and
 * everything that would leave the lock screen or show something personal goes through [restricted] / [redact].
 */
object LockScreen {
    private const val PREFS = "lockscreen"

    var enabled by mutableStateOf(false)
        private set
    /** The original's "Show Previews" choices; [WhenUnlocked] is the default here. */
    enum class Previews { Always, WhenUnlocked, Never }

    /**
     * The original's "Allow Access When Locked". What Liquidy already showed on the lock screen starts on; the two that
     * would newly make things reachable while locked start off.
     */
    enum class Access(val onByDefault: Boolean) {
        TodayAndSearch(false), NotificationCenter(true), ControlCenter(false), Widgets(true), LiveActivities(true)
    }

    private var allowed by mutableStateOf(Access.entries.filter { it.onByDefault }.toSet())

    fun switchedOn(a: Access) = a in allowed

    /** May [a] be reached right now? Always when not on the lock screen or without a screen lock. */
    fun allows(a: Access) = !restricted || !secure || a in allowed

    /** Wall-clock time the lock screen came up: what arrives from then on is new, everything older is "earlier". */
    var lockedSince = 0L

    fun setAccess(c: Context, a: Access, on: Boolean) {
        allowed = if (on) allowed + a else allowed - a
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("access" + a.name, on).apply()
    }

    /** Whether notification texts and personal widgets show on the lock screen. */
    var previews by mutableStateOf(Previews.WhenUnlocked)
        private set

    /** The lock screen is up and the phone still locked: nothing may open without unlocking first. */
    var restricted by mutableStateOf(false)
    /** The phone has a PIN, pattern, password or biometrics. */
    var secure by mutableStateOf(false)
    /** Say that there is something, not what: on the lock screen unless Always, and without a screen lock only for Never. */
    val redact: Boolean get() = restricted && (previews == Previews.Never || secure && previews == Previews.WhenUnlocked)

    /** A page of the launcher pulled in by a swipe on the Lock Screen: distance from the start and speed (pt, pt/s). */
    interface Pull { fun pull(pt: Float); fun release(velocity: Float) }
    /** Set by the lock screen: swipe down for Search, swipe right for Today View. */
    var search: Pull? = null
    var widgets: Pull? = null

    /** Set by the lock screen: asks Android to unlock, then runs the action. */
    var unlocker: ((() -> Unit) -> Unit)? = null

    /** Set by the lock screen: asks Android to unlock and then stays up with the gallery open. */
    var customise: (() -> Unit)? = null

    fun unlockThen(action: () -> Unit) {
        val u = unlocker
        if (!restricted || u == null) action() else u(action)
    }

    fun load(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean("on", false)
        allowed = Access.entries.filter { p.getBoolean("access" + it.name, it.onByDefault) }.toSet(); // "previews" was an on / off switch before
        previews = Previews.entries.firstOrNull { it.name == p.getString("showPreviews", null) }
            ?: if (p.getBoolean("previews", false)) Previews.Always else Previews.WhenUnlocked
    }

    fun set(c: Context, on: Boolean) {
        enabled = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }

    fun setPreviews(c: Context, choice: Previews) {
        previews = choice
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("showPreviews", choice.name).remove("previews").apply()
    }

    /** The screen went off: put the lock screen up so it is there when the display wakes. Only from the accessibility
     *  service, which Android lets start activities from the background. */
    fun onScreenOff(service: Context) {
        load(service)
        if (!enabled) return
        // a call keeps its own screen (the proximity sensor turns the display off mid-call)
        if (service.getSystemService(android.media.AudioManager::class.java)?.mode != android.media.AudioManager.MODE_NORMAL) return
        // nothing to stand in front of when the phone has no lock screen at all
        if (service.getSystemService(KeyguardManager::class.java) == null) return
        runCatching {
            service.startActivity(Intent().setClassName(service, ACTIVITY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }.onFailure { android.util.Log.w("LockScreen", "can't show", it) }
    }

    const val ACTIVITY = "io.github.janhurn9400.liquidy.ui.lock.LockScreenActivity"
}
