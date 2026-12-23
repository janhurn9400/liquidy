package io.github.janhurn9400.liquidy.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/** Calls [onShake] after a few hard jolts in quick succession. Listens only between [start] and [stop]. */
class ShakeDetector(context: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private var jolts = 0
    private var first = 0L
    private var last = 0L
    private var quietUntil = 0L

    /** The accelerometer without gravity, so no filtering is needed; devices without it just don't shake. */
    fun start() {
        sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() = sensors.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        val (x, y, z) = e.values
        add(sqrt(x * x + y * y + z * z), e.timestamp / 1_000_000)
    }

    /** One reading: strength in m/s² at [ms]. */
    internal fun add(strength: Float, ms: Long) {
        if (ms < quietUntil || strength < JOLT) return
        if (jolts == 0 || ms - first > WINDOW_MS) { jolts = 0; first = ms } else if (ms - last < APART_MS) return
        last = ms
        if (++jolts >= NEEDED) { jolts = 0; quietUntil = ms + PAUSE_MS; onShake() }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object { // [ESTIMATED]
        const val JOLT = 13f
        const val NEEDED = 3
        const val APART_MS = 80L
        const val WINDOW_MS = 800L
        const val PAUSE_MS = 1000L
    }
}
