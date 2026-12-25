package io.github.janhurn9400.liquidy.data

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.UserHandle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.util.concurrent.Executors

/**
 * Liquidy's own app switcher (Settings › Home Screen, off by default). Android shows an app no other app's tasks or
 * pictures; with Shizuku the calls below run with the shell user's rights, which may. Pictures live in [pictures] only
 * while the switcher is open: nothing is written to storage or sent anywhere. Without Shizuku the gesture opens
 * Android's own switcher.
 */
object AppSwitcher {
    /** One open app. [picture] is filled in later, and stays empty for apps that block screenshots. */
    data class Task(val id: Int, val component: ComponentName, val user: UserHandle)

    private const val PREFS = "app_switcher"
    private const val MAX = 16

    var enabled by mutableStateOf(false)
        private set
    var open by mutableStateOf(false)
        private set
    /** null = still loading; newest first. */
    var tasks by mutableStateOf<List<Task>?>(null)
        private set
    val pictures = mutableStateMapOf<Int, ImageBitmap>()
    private val closing = mutableStateListOf<Int>()

    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "AppSwitcher").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    /** Raised on every open and close, so pictures arriving late are dropped. */
    @Volatile private var generation = 0

    fun load(c: Context) { enabled = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", false) }

    fun set(c: Context, on: Boolean) {
        enabled = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        if (!on) close()
    }

    /** Shows the switcher: with Shizuku ready it lists the open apps, otherwise the view explains what it needs. */
    fun show(c: Context) {
        ShizukuShell.refresh()
        val own = c.packageName
        val home = c.packageManager.resolveActivity(android.content.Intent(android.content.Intent.ACTION_MAIN)
            .addCategory(android.content.Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        val mine = ++generation
        tasks = null; pictures.clear(); closing.clear(); open = true
        if (!ShizukuShell.ready) return
        exec.execute {
            val list = runCatching { recent() }.onFailure { android.util.Log.w("AppSwitcher", "tasks", it) }
                .getOrDefault(emptyList()).filter { keep(it.component.packageName, own, home) }
            main.post { if (mine == generation) tasks = list }
            for (t in list) {
                if (mine != generation) return@execute
                val bitmap = runCatching { picture(t.id) }.onFailure { android.util.Log.w("AppSwitcher", "picture", it) }.getOrNull()
                    ?: continue
                main.post { if (mine == generation) pictures[t.id] = bitmap.asImageBitmap() }
            }
        }
    }

    internal fun keep(pkg: String, own: String, home: String?) = pkg != own && pkg != home

    fun close() {
        if (!open) return
        generation++
        open = false; tasks = null; pictures.clear(); closing.clear()
    }

    /** Back to the app where it was left. */
    fun resume(t: Task) {
        close()
        exec.execute {
            runCatching { call("startActivityFromRecents") { if (it == Int::class.javaPrimitiveType) t.id else null } }
                .onFailure { android.util.Log.w("AppSwitcher", "resume", it) }
        }
    }

    /** Quit: the same as swiping the app away in Android's switcher. */
    fun quit(t: Task) {
        closing.add(t.id)
        tasks = tasks?.filter { it.id != t.id }
        pictures.remove(t.id)
        exec.execute {
            runCatching { call("removeTask") { if (it == Int::class.javaPrimitiveType) t.id else null } }
                .onFailure { android.util.Log.w("AppSwitcher", "quit", it) }
        }
    }

    // ── Android's task service through Shizuku ──────────────────────────────────────────

    private val service: Any by lazy {
        HiddenApiBypass.addHiddenApiExemptions("Landroid/app/IActivityTaskManager", "Landroid/window/TaskSnapshot",
            "Landroid/content/pm/ParceledListSlice", "Landroid/app/TaskInfo", "Landroid/app/ActivityManager", "Landroid/os/UserHandle")
        val binder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("activity_task"))
        Class.forName("android.app.IActivityTaskManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    /**
     * Calls the hidden method [name]. [arg] gives the value per parameter type (null = that type's "nothing"), so a
     * parameter added by a newer Android doesn't break the call.
     */
    private fun call(name: String, arg: (Class<*>) -> Any?): Any? {
        val m = Class.forName("android.app.IActivityTaskManager").methods.first { it.name == name }
        val args = m.parameterTypes.map { type ->
            arg(type) ?: when (type) {
                Int::class.javaPrimitiveType -> 0
                Boolean::class.javaPrimitiveType -> false
                else -> null
            }
        }
        return m.invoke(service, *args.toTypedArray())
    }

    private fun recent(): List<Task> {
        val user = android.os.Process.myUid() / UID_PER_USER
        var ints = 0
        // getRecentTasks(maxNum, flags, userId)
        val slice = call("getRecentTasks") {
            if (it != Int::class.javaPrimitiveType) null
            else when (ints++) { 0 -> MAX; 1 -> ActivityManager.RECENT_IGNORE_UNAVAILABLE; else -> user }
        } ?: return emptyList()
        val list = slice.javaClass.getMethod("getList").invoke(slice) as List<*>
        return list.filterIsInstance<ActivityManager.RecentTaskInfo>().mapNotNull { info ->
            val component = info.baseActivity ?: info.baseIntent.component ?: return@mapNotNull null
            val owner = runCatching { info.javaClass.getField("userId").getInt(info) }.getOrDefault(user)
            Task(info.taskId, component, UserHandle.getUserHandleForUid(owner * UID_PER_USER))
        }
    }

    /**
     * Android's stored picture of the task. For a window that blocks screenshots it holds a blank stand-in that is not
     * a "real" snapshot; those are dropped.
     */
    private fun picture(id: Int): Bitmap? {
        var ints = 0
        val snapshot = call("getTaskSnapshot") { if (it == Int::class.javaPrimitiveType && ints++ == 0) id else null } ?: return null
        val type = snapshot.javaClass
        val buffer = type.getMethod("getHardwareBuffer").invoke(snapshot) as? android.hardware.HardwareBuffer ?: return null
        return try {
            if (type.getMethod("isRealSnapshot").invoke(snapshot) != true) null
            else Bitmap.wrapHardwareBuffer(buffer, type.getMethod("getColorSpace").invoke(snapshot) as? android.graphics.ColorSpace)
        } finally {
            buffer.close() // the bitmap keeps its own hold on the memory
        }
    }

    private const val UID_PER_USER = 100_000
}
