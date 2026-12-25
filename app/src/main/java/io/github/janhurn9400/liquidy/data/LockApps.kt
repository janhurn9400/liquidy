package io.github.janhurn9400.liquidy.data

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.UserHandle
import android.os.UserManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/**
 * Apps as buttons at the bottom of the lock screen (Tweaks). Opening one goes through the lock screen's unlock like
 * every other button there; apps that require unlock ask again, hidden ones are never offered.
 */
object LockApps {
    /** A button's id is [PREFIX] + the app key (AppEntry.key). */
    const val PREFIX = "app:"
    private const val ICON_PX = 144

    class App(val key: String, val label: String, val info: LauncherActivityInfo, val user: UserHandle) {
        val icon: ImageBitmap by lazy { info.getIcon(0).toBitmap(ICON_PX, ICON_PX).asImageBitmap() }
    }

    private val found = HashMap<String, App>()

    fun all(c: Context): List<App> {
        AppLocks.load(c)
        val launcher = c.getSystemService(LauncherApps::class.java)
        val users = c.getSystemService(UserManager::class.java)
        return launcher.profiles.flatMap { user ->
            launcher.getActivityList(null, user).map { info ->
                val key = info.componentName.flattenToShortString() + "#" + users.getSerialNumberForUser(user)
                App(key, info.label.toString(), info, user)
            }
        }.filter { AppLocks.of(it.key) != AppLocks.State.Hidden }.sortedBy { it.label.lowercase() }
    }

    fun find(c: Context, key: String): App? =
        (found[key] ?: all(c).firstOrNull { it.key == key }?.also { found[key] = it })?.takeIf { AppLocks.of(key) != AppLocks.State.Hidden }

    fun open(c: Context, app: App): Boolean {
        fun start() = runCatching {
            c.getSystemService(LauncherApps::class.java).startMainActivity(app.info.componentName, app.user, null, null)
        }.isSuccess
        if (AppLocks.of(app.key) != AppLocks.State.Locked) return start()
        AppLocks.unlock(c, app.label) { start() }
        return true
    }
}
