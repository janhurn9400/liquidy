package io.github.janhurn9400.liquidy.data

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.notification.Condition
import io.github.janhurn9400.liquidy.MainActivity
import io.github.janhurn9400.liquidy.R

/**
 * The original's Focus options (iPhone User Guide, "Link a Focus to your Lock Screen": Do Not Disturb, Personal, Sleep,
 * Work). Do Not Disturb is Android's own; the other three are modes Liquidy adds to Android (an app may only switch the
 * modes it added), so each can get its own people and apps in Android's mode settings.
 */
enum class Focus(val id: String, val label: Int) {
    Dnd("dnd", R.string.cc_dnd), Personal("personal", R.string.focus_personal), Sleep("sleep", R.string.focus_sleep), Work("work", R.string.focus_work);

    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } }
}

object Focuses {
    private fun prefs(c: Context) = c.getSharedPreferences("focuses", Context.MODE_PRIVATE)
    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)

    /** The Focus that is on, null = none. Do Not Disturb switched on from anywhere else counts as [Focus.Dnd]. */
    fun current(c: Context): Focus? {
        val nm = manager(c) ?: return null
        val f = nm.currentInterruptionFilter
        if (f == NotificationManager.INTERRUPTION_FILTER_ALL || f == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
            if (prefs(c).contains(CURRENT)) prefs(c).edit().remove(CURRENT).apply()
            return null
        }
        val own = Focus.of(prefs(c).getString(CURRENT, null)) ?: return Focus.Dnd
        // Android 15 tells whether our mode is still on (the user can end it in Android's own list); older ones don't
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val state = prefs(c).getString(rule(own), null)?.let { runCatching { nm.getAutomaticZenRuleState(it) }.getOrNull() }
            if (state != Condition.STATE_TRUE) return Focus.Dnd
        }
        return own
    }

    /**
     * Turns [focus] on; another one that is on goes off (iPhone User Guide, "Turn on or schedule a Focus"). Without
     * "Do Not Disturb" access only Do Not Disturb works (root/Shizuku); the others open the page that grants it.
     */
    fun on(c: Context, focus: Focus) {
        FocusTimer.cancel(c)
        val before = current(c)
        if (focus == Focus.Dnd) {
            if (before != null && before != focus) setOwn(c, before, false)
            prefs(c).edit().remove(CURRENT).apply()
            SystemControls.setDnd(c, true)
        } else {
            if (manager(c)?.isNotificationPolicyAccessGranted != true) { open(c, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS); return }
            // Do Not Disturb first: before Android 15, switching it off also ends the modes that are running
            if (before == Focus.Dnd) SystemControls.setDnd(c, false) else if (before != null && before != focus) setOwn(c, before, false)
            // off and on again, so a mode that was ended from outside starts afresh
            setOwn(c, focus, false)
            if (!setOwn(c, focus, true)) { open(c, Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS); return }
            prefs(c).edit().putString(CURRENT, focus.id).apply()
            SystemControls.dnd.value = true
        }
        FocusState.refresh(c)
    }

    /** Ends the Focus that is on. */
    fun off(c: Context) {
        FocusTimer.cancel(c)
        val before = current(c) ?: return
        if (before == Focus.Dnd) SystemControls.setDnd(c, false) else if (setOwn(c, before, false)) SystemControls.dnd.value = false
        prefs(c).edit().remove(CURRENT).apply()
        FocusState.refresh(c)
    }

    private fun setOwn(c: Context, focus: Focus, active: Boolean): Boolean {
        val nm = manager(c)?.takeIf { it.isNotificationPolicyAccessGranted } ?: return false
        return runCatching {
            val uri = Uri.parse("liquidy://focus/${focus.id}")
            var id = prefs(c).getString(rule(focus), null)
            val known = id?.let { nm.getAutomaticZenRule(it) }
            if (known == null) {
                if (!active) return true
                id = nm.addAutomaticZenRule(AutomaticZenRule(c.getString(focus.label), null, ComponentName(c, MainActivity::class.java),
                    uri, null, NotificationManager.INTERRUPTION_FILTER_PRIORITY, true))
                prefs(c).edit().putString(rule(focus), id).apply()
            } else if (!known.isEnabled && active) return false   // switched off in Android's settings: leave that to the user
            val state = if (active) Condition.STATE_TRUE else Condition.STATE_FALSE
            val summary = c.getString(focus.label)
            nm.setAutomaticZenRuleState(id!!, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM)
                Condition(uri, summary, state, Condition.SOURCE_USER_ACTION) else Condition(uri, summary, state))
            true
        }.onFailure { android.util.Log.w("Focuses", "set ${focus.id}", it) }.getOrDefault(false)
    }

    private fun open(c: Context, action: String) {
        LockScreen.unlockThen { runCatching { c.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    private fun rule(f: Focus) = "rule_${f.id}"
    private const val CURRENT = "current"
}
