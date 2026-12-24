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
    /** Notification texts and personal widgets while locked; off like the original's "Show Previews: When Unlocked". */
    var previews by mutableStateOf(false)
        private set

    /** The lock screen is up and the phone still locked: nothing may open without unlocking first. */
    var restricted by mutableStateOf(false)
    /** The phone has a PIN, pattern, password or biometrics. */
    var secure by mutableStateOf(false)
    /** Locked, secured and previews off: say that there is something, not what. */
    val redact: Boolean get() = restricted && secure && !previews

    /** Set by the lock screen: asks Android to unlock, then runs the action. */
    var unlocker: ((() -> Unit) -> Unit)? = null

    fun unlockThen(action: () -> Unit) {
        val u = unlocker
        if (!restricted || u == null) action() else u(action)
    }

    fun load(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean("on", false); previews = p.getBoolean("previews", false)
    }

    fun set(c: Context, on: Boolean) {
        enabled = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }

    fun setPreviews(c: Context, on: Boolean) {
        previews = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("previews", on).apply()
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
