package io.github.janhurn9400.liquidy.data

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Optional accessibility service: opens Android's power menu from the Control Center's power button on phones without
 * root or Shizuku (GLOBAL_ACTION_POWER_DIALOG), and opens the Control Center and Notification Center
 * over other apps, in Duo style with floating status symbols ([StatusOverlay]). It reads no window content; it only gets the package name of the app in front and may take a
 * screenshot to measure the brightness behind the symbols (see res/xml/power_button_service.xml).
 */
class PowerButtonService : AccessibilityService() {
    private val scope = kotlinx.coroutines.MainScope()
    override fun onServiceConnected() {
        instance = this; StatusOverlay.attach(this)
        io.github.janhurn9400.liquidy.ui.island.IslandOverlay.attach(this)
        io.github.janhurn9400.liquidy.ui.island.Banners.attach(this)
        io.github.janhurn9400.liquidy.ui.search.SearchOverApps.attach(this)
        // the key filter follows the volume plugin being loaded / switched off / removed
        scope.launch {
            androidx.compose.runtime.snapshotFlow {
                io.github.janhurn9400.liquidy.plugin.Plugins.loaded.containsKey(io.github.janhurn9400.liquidy.plugins.VolPlugin.ID)
            }.collect { updateKeyFilter() }
        }
    }
    override fun onUnbind(intent: android.content.Intent?): Boolean { detachAll(); instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { scope.cancel(); detachAll(); instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // only the package and the kind of change are used — never the event's text
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (recent.size >= RECENT) recent.removeFirst()
            recent.addLast("${android.os.SystemClock.uptimeMillis()} ${event.packageName} ${event.className} changes=${event.contentChangeTypes}")
            StatusOverlay.onForeground(event.packageName?.toString(), event.contentChangeTypes)
        }
    }

    /** The last window events, kept in memory only, for [dump]. */
    private val recent = ArrayDeque<String>()

    override fun dump(fd: java.io.FileDescriptor, writer: java.io.PrintWriter, args: Array<out String>?) {
        writer.println(StatusOverlay.state())
        writer.println(io.github.janhurn9400.liquidy.ui.island.IslandOverlay.state())
        writer.println("notifications=${NotificationStore.items.size} liveActivities=${LiveActivities.all.size} now=${android.os.SystemClock.uptimeMillis()}")
        LiveActivities.describe().forEach { writer.println(it) }
        StatusOverlay.touches.forEach { writer.println(it) }
        recent.forEach { writer.println(it) }
    }
    private fun detachAll() {
        io.github.janhurn9400.liquidy.ui.search.SearchOverApps.detach()
        io.github.janhurn9400.liquidy.ui.island.Banners.detach()
        io.github.janhurn9400.liquidy.ui.island.IslandOverlay.detach()
        StatusOverlay.detach()
    }
    override fun onInterrupt() {}
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig); StatusOverlay.onConfigChanged(); io.github.janhurn9400.liquidy.ui.island.IslandOverlay.onConfigChanged()
        io.github.janhurn9400.liquidy.ui.search.SearchOverApps.onConfigChanged()
    }

    /** Volume keys go to the volume plugin while it is loaded (the filter is only requested then). */
    override fun onKeyEvent(event: android.view.KeyEvent): Boolean {
        if (io.github.janhurn9400.liquidy.BuildConfig.DEBUG) android.util.Log.d("PowerButtonService", "key ${event.keyCode} ${event.action}")
        val p = io.github.janhurn9400.liquidy.plugin.Plugins.loaded[io.github.janhurn9400.liquidy.plugins.VolPlugin.ID]
            as? io.github.janhurn9400.liquidy.plugins.VolPlugin ?: return false
        return runCatching { p.onKey(this, event) }.getOrDefault(false)
    }

    companion object {
        private const val RECENT = 40
        @Volatile private var instance: PowerButtonService? = null

        /**
         * Asks for the key events only while the volume plugin is loaded (Android then lists "observe the keys you
         * press" for the service — nobody without the plugin should get that). Call after loading / removing it.
         */
        fun updateKeyFilter() {
            val s = instance ?: return
            val info = s.serviceInfo ?: return
            val want = io.github.janhurn9400.liquidy.plugin.Plugins.loaded.containsKey(io.github.janhurn9400.liquidy.plugins.VolPlugin.ID)
            val f = android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
            val flags = if (want) info.flags or f else info.flags and f.inv()
            if (flags != info.flags) { info.flags = flags; s.serviceInfo = info; android.util.Log.i("PowerButtonService", "key filter ${if (want) "on" else "off"}") }
        }

        /**
         * Keeps the service on while something needs it (symbols over apps, the volume plugin): Android switches it off
         * after some updates / crashes, and nobody wants to dig through Accessibility again. With root (Magisk) or
         * Shizuku it is switched back on right away — the shell user may write the secure settings; without either
         * nothing happens (the settings pages explain how to turn it on). Called whenever the launcher comes to the front.
         */
        fun keepEnabled(c: Context) {
            val app = c.applicationContext
            val wanted = app.getSharedPreferences("status_overlay", Context.MODE_PRIVATE).getBoolean("on", false) ||
                app.getSharedPreferences("island", Context.MODE_PRIVATE).getBoolean("on", false) ||
                app.getSharedPreferences("banners", Context.MODE_PRIVATE).getBoolean("on", false) ||
                app.getSharedPreferences("lockscreen", Context.MODE_PRIVATE).getBoolean("on", false) ||
                io.github.janhurn9400.liquidy.plugin.Plugins.loaded.containsKey(io.github.janhurn9400.liquidy.plugins.VolPlugin.ID)
            if (!wanted || enabled(app)) return
            fun switchOn() {
                val ours = "${app.packageName}/${PowerButtonService::class.java.name}"
                val list = android.provider.Settings.Secure.getString(app.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                    .orEmpty().split(':').filter { it.isNotBlank() && !it.equals(ours, true) }
                val all = (list + ours).joinToString(":")
                // "Unlock once" (SecureSettings): Liquidy writes it itself — no root / Shizuku needed any more
                if (SecureSettings.putString(app, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, all)) {
                    SecureSettings.putInt(app, android.provider.Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                    android.util.Log.i("PowerButtonService", "switched back on via the secure-settings permission"); return
                }
                if (Privileged.run("settings put secure enabled_accessibility_services ${shellQuote(all)}"))
                    Privileged.run("settings put secure accessibility_enabled 1")
                android.util.Log.i("PowerButtonService", "switched back on via ${Privileged.via}")
            }
            ShizukuShell.refresh()
            if (SecureSettings.granted(app) || Privileged.via != Privileged.Via.None) switchOn()
            else RootShell.probe { ok -> if (ok) switchOn() } // Magisk answers a remembered "allow" without a prompt
        }

        /** The running service (overlays of plugins are added through it), null when it is off. */
        val running: android.accessibilityservice.AccessibilityService? get() = instance

        /** A system action of a gesture (Tweaks); false when the service is off. */
        fun perform(action: Int): Boolean = instance?.performGlobalAction(action) == true

        /** true when the service is on and opened the menu. */
        fun showPowerMenu(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG) == true

        /** Whether the user turned the service on (Settings › Accessibility). */
        fun enabled(c: Context): Boolean {
            val list = android.provider.Settings.Secure.getString(c.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals("${c.packageName}/${PowerButtonService::class.java.name}", true) ||
                it.equals("${c.packageName}/.data.PowerButtonService", true) }
        }
    }
}
