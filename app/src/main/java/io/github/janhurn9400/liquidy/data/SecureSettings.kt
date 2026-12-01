package io.github.janhurn9400.liquidy.data

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * "Unlock once": Android's WRITE_SECURE_SETTINGS, granted ONE time through root, Shizuku or a single adb command — and
 * then kept for good (it survives reboots, Shizuku need not run any more). With it Liquidy writes a few secure settings
 * itself, without a shell:
 * - turns its accessibility service back on when Android dropped it (volume plugin, symbols over apps)
 * - switches Night Light and Location directly from the Control Center
 * Wi-Fi, Bluetooth, mobile data and flight mode stay root / Shizuku only (Android blocks them for every app).
 */
object SecureSettings {
    const val PERMISSION = "android.permission.WRITE_SECURE_SETTINGS"

    fun granted(c: Context) = c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** The command for a computer (Settings › Permissions shows and copies it). */
    fun adbCommand(c: Context) = "adb shell pm grant ${c.packageName} $PERMISSION"

    @Volatile private var tried = false

    /**
     * Grants it through root / Shizuku when one of them is there and it isn't granted yet — once per process, silently
     * (the user already allowed root / Shizuku for Liquidy). Called whenever the launcher comes to the front.
     */
    fun ensure(c: Context) {
        if (tried || granted(c)) return
        ShizukuShell.refresh()
        if (Privileged.via == Privileged.Via.None) return
        tried = true
        grant(c)
    }

    /** Explicit "Unlock" (Settings › Permissions): true when root / Shizuku took the command. */
    fun grant(c: Context): Boolean = Privileged.run("pm grant ${c.packageName} $PERMISSION")

    /** Writes a secure int setting; false without the permission or when Android refused. */
    fun putInt(c: Context, key: String, value: Int): Boolean =
        granted(c) && runCatching { Settings.Secure.putInt(c.contentResolver, key, value) }.getOrDefault(false)

    fun putString(c: Context, key: String, value: String): Boolean =
        granted(c) && runCatching { Settings.Secure.putString(c.contentResolver, key, value) }.getOrDefault(false)

    /** Location on/off: LocationManager's system call (needs exactly this permission), else the legacy setting. */
    fun setLocation(c: Context, on: Boolean): Boolean {
        if (!granted(c)) return false
        val lm = c.getSystemService(android.location.LocationManager::class.java) ?: return false
        val viaApi = runCatching {
            org.lsposed.hiddenapibypass.HiddenApiBypass.invoke(android.location.LocationManager::class.java, lm,
                "setLocationEnabledForUser", on, android.os.Process.myUserHandle())
            lm.isLocationEnabled == on
        }.getOrDefault(false)
        return viaApi || putInt(c, Settings.Secure.LOCATION_MODE, if (on) 3 else 0)
    }
}
