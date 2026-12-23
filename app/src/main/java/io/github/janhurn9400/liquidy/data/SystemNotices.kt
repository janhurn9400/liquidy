package io.github.janhurn9400.liquidy.data

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.motion.Motion

/**
 * The short system messages the Dynamic Island shows around the camera: charging, low battery, silent mode, Do Not
 * Disturb, headphones and the flashlight. Read from what Android tells every app; no extra permission.
 */
object SystemNotices {
    enum class Kind { Charging, LowBattery, Silent, Ring, FocusOn, FocusOff, Headphones, TorchOn, TorchOff }

    /** [percent] is the battery level for the two battery messages. */
    data class Notice(val kind: Kind, val percent: Int? = null)

    /** What stands in the island now, null = nothing. */
    var current by mutableStateOf<Notice?>(null)
        private set

    private val main = Handler(Looper.getMainLooper())
    private val end = Runnable { current = null }
    private var app: Context? = null

    fun show(n: Notice) {
        main.removeCallbacks(end)
        current = n
        main.postDelayed(end, Motion.islandNotice.value.toLong())
    }

    fun dismiss() { main.removeCallbacks(end); current = null }

    private var silent = false
    private var focus = false
    private var charging = false
    private var level = 100
    private val devices = HashSet<Int>()
    private val torches = HashMap<String, Boolean>()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val now = c.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL
                    if (now == silent) return
                    silent = now
                    // Do Not Disturb moves the ringer too: its own message says more
                    if (current?.kind != Kind.FocusOn && current?.kind != Kind.FocusOff) show(Notice(if (now) Kind.Silent else Kind.Ring))
                }
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    val now = focusOn(c)
                    if (now == focus) return
                    focus = now
                    show(Notice(if (now) Kind.FocusOn else Kind.FocusOff))
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val percent = i.getIntExtra(BatteryManager.EXTRA_LEVEL, scale) * 100 / scale
                    val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                    // the first one is how things already are
                    if (!isInitialStickyBroadcast) batteryNotice(charging, level, plugged, percent)?.let(::show)
                    charging = plugged; level = percent
                }
            }
        }
    }

    private val audio = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            val new = added.filter { it.isSink && it.type in HEADPHONES && devices.add(it.id) }
            if (new.isNotEmpty()) show(Notice(Kind.Headphones))
        }
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) { removed.forEach { devices.remove(it.id) } }
    }

    private val torch = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            val before = torches.put(cameraId, enabled)
            if (before != null && before != enabled) show(Notice(if (enabled) Kind.TorchOn else Kind.TorchOff))
        }
    }

    fun start(c: Context) {
        stop()
        app = c
        val am = c.getSystemService(AudioManager::class.java) ?: return
        silent = am.ringerMode != AudioManager.RINGER_MODE_NORMAL
        focus = focusOn(c)
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).forEach { if (it.type in HEADPHONES) devices.add(it.id) }
        runCatching {
            c.registerReceiver(receiver, IntentFilter().apply {
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
                addAction(Intent.ACTION_BATTERY_CHANGED)
            }, Context.RECEIVER_NOT_EXPORTED)
            am.registerAudioDeviceCallback(audio, main)
            c.getSystemService(CameraManager::class.java)?.registerTorchCallback(torch, main)
        }.onFailure { android.util.Log.w("SystemNotices", "start", it) }
    }

    fun stop() {
        val c = app ?: return
        app = null
        runCatching { c.unregisterReceiver(receiver) }
        runCatching { c.getSystemService(AudioManager::class.java)?.unregisterAudioDeviceCallback(audio) }
        runCatching { c.getSystemService(CameraManager::class.java)?.unregisterTorchCallback(torch) }
        devices.clear(); torches.clear(); dismiss()
    }

    /** Plugging in says "charging"; running down past 20 % and 10 % warns. */
    internal fun batteryNotice(wasCharging: Boolean, was: Int, charging: Boolean, now: Int): Notice? = when {
        charging && !wasCharging -> Notice(Kind.Charging, now)
        !charging && LOW.any { was > it && now <= it } -> Notice(Kind.LowBattery, now)
        else -> null
    }

    private fun focusOn(c: Context): Boolean {
        val f = c.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter ?: return false
        return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    private val LOW = listOf(20, 10)
    private val HEADPHONES = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET,
    )
}
