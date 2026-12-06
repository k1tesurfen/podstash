package app.podstash.core.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/** "Shake to restart" for the sleep timer: two strong shakes within 600 ms. */
class ShakeDetector(
    context: Context,
    private val onShake: () -> Unit,
) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private var listening = false
    private var lastPeak = 0L
    private var lastShake = 0L

    fun setActive(active: Boolean) {
        if (active == listening) return
        listening = active
        val accel = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        if (active) sensors.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI) else sensors.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = Triple(event.values[0], event.values[1], event.values[2])
        val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
        if (g < THRESHOLD_G) return
        val now = System.currentTimeMillis()
        if (now - lastPeak in 100..600 && now - lastShake > 1_500) {
            lastShake = now
            onShake()
        }
        lastPeak = now
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    private companion object {
        const val THRESHOLD_G = 2.6f
    }
}
