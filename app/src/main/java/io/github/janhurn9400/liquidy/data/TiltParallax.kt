package io.github.janhurn9400.liquidy.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * How far the phone is tilted from the way it has been held lately, -1…1 each way. The resting position follows slowly, so
 * any angle becomes the middle again. Listens only between [start] and [stop].
 */
class TiltParallax(private val context: Context, private val onTilt: (Float, Float) -> Unit) : SensorEventListener {
    private val tilt = Tilt()

    fun start() {
        // "Remove animations" also stops this
        if (android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return
        val sensors = context.getSystemService(SensorManager::class.java) ?: return
        val gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensors.registerListener(this, gravity, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        context.getSystemService(SensorManager::class.java)?.unregisterListener(this)
        onTilt(0f, 0f)
    }

    override fun onSensorChanged(e: SensorEvent) {
        val (x, y) = tilt.update(e.values[0], e.values[1])
        onTilt(x, y)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    class Tilt {
        private var restX = Float.NaN
        private var restY = 0f
        private var x = 0f
        private var y = 0f

        /** [gx], [gy]: gravity across and along the screen, m/s². */
        fun update(gx: Float, gy: Float): Pair<Float, Float> {
            if (restX.isNaN()) { restX = gx; restY = gy }
            restX += (gx - restX) * FOLLOW; restY += (gy - restY) * FOLLOW
            x += (((gx - restX) / FULL).coerceIn(-1f, 1f) - x) * SMOOTH
            y += (((gy - restY) / FULL).coerceIn(-1f, 1f) - y) * SMOOTH
            return x to y
        }
    }

    private companion object {
        const val FULL = 2.5f     // ≈ 15° off rest is the full shift [ESTIMATED]
        const val FOLLOW = 0.01f  // the rest position catches up over ≈ 2 s [ESTIMATED]
        const val SMOOTH = 0.2f
    }
}
