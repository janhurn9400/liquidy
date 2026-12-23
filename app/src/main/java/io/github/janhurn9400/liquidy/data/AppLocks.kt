package io.github.janhurn9400.liquidy.data

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.os.UserHandle
import android.os.UserManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.R

/**
 * Locked and hidden apps (touch and hold an app › Require Unlock). Locked: opening it from Liquidy asks for fingerprint,
 * face or the screen lock, its notifications say nothing. Hidden: besides that it is gone from the home screen, search,
 * suggestions, the App Library and the notifications, and only listed in the App Library's Hidden folder.
 *
 * It guards what Liquidy itself opens and shows. Android lets no launcher lock an app everywhere: recents, other
 * launchers and Android's own settings and notification shade still reach it (said so in the dialog).
 */
object AppLocks {
    enum class State { Open, Locked, Hidden }

    private const val PREFS = "app_locks"

    /** App key (AppEntry.key) → Locked / Hidden; missing = open. */
    var states by mutableStateOf<Map<String, State>>(emptyMap())
        private set
    private var loaded = false

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        states = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.mapNotNull { (k, v) ->
            State.entries.firstOrNull { it.name == v }?.takeIf { it != State.Open }?.let { k to it }
        }.toMap()
    }

    fun set(c: Context, key: String, state: State) {
        load(c)
        states = if (state == State.Open) states - key else states + (key to state)
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply { states.forEach { (k, s) -> putString(k, s.name) } }.apply()
        NotificationBadges.refresh() // its cards appear, disappear or lose their text
    }

    fun of(key: String): State = states[key] ?: State.Open

    /** The strictest state of any of the package's launcher entries (notifications and widgets only know the package). */
    fun of(c: Context, pkg: String, user: UserHandle): State {
        load(c)
        if (states.isEmpty()) return State.Open
        val serial = "#" + c.getSystemService(UserManager::class.java).getSerialNumberForUser(user)
        return states.entries.filter { it.key.startsWith("$pkg/") && it.key.endsWith(serial) }.maxOfOrNull { it.value } ?: State.Open
    }

    /** Is there a screen lock to ask for? Without one nothing can be locked. */
    fun possible(c: Context) = c.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** Replaced by tests. */
    internal var ask: (Activity, String, (Boolean) -> Unit) -> Unit = ::prompt

    /** Fingerprint, face or screen lock; [then] only runs once it was passed. */
    fun unlock(c: Context, title: String, then: () -> Unit) {
        val a = c as? Activity
        if (a != null) ask(a, title) { ok -> if (ok) then() } else UnlockActivity.start(c, title, then)
    }

    private fun prompt(a: Activity, title: String, done: (Boolean) -> Unit) {
        // the screen lock was removed since: nothing left to ask for, but don't throw the apps open either
        if (!possible(a)) {
            android.widget.Toast.makeText(a, R.string.lock_needs_screen_lock, android.widget.Toast.LENGTH_LONG).show()
            done(false); return
        }
        val shown = runCatching {
            BiometricPrompt.Builder(a).setTitle(title)
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .setConfirmationRequired(false).build()
                .authenticate(CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = done(true)
                    override fun onAuthenticationError(code: Int, message: CharSequence?) = done(false)
                })
        }
        shown.onFailure { android.util.Log.w("AppLocks", "prompt", it); done(false) }
    }
}

/** Invisible: carries the unlock prompt when something is opened from an overlay (no activity of ours in front). */
class UnlockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (title, then) = pending ?: run { finish(); return }
        pending = null
        AppLocks.ask(this, title) { ok -> if (ok) then(); finish() }
    }

    companion object {
        private var pending: Pair<String, () -> Unit>? = null
        fun start(c: Context, title: String, then: () -> Unit) {
            pending = title to then
            runCatching { c.startActivity(Intent(c, UnlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
                .onFailure { pending = null; android.util.Log.w("AppLocks", "start", it) }
        }
    }
}
