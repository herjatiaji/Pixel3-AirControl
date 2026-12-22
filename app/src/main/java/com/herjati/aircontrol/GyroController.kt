package com.herjati.aircontrol

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

/**
 * Low-power gyroscope air-mouse controller tuned for small-battery devices (Pixel 3).
 * Uses SENSOR_DELAY_UI (~25-30 Hz instead of 200 Hz) and ignores tiny micro-jitter
 * so the overlay performs 0 redraws when the phone is held still or resting on a desk.
 */
class GyroController(
    context: Context,
    private val config: ControlConfig,
    private val onMoveDelta: (dx: Float, dy: Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private var running = false
    private var lastTimestampNs = 0L
    private var smoothVx = 0f
    private var smoothVy = 0f

    val isAvailable: Boolean get() = gyroSensor != null

    fun start() {
        if (running || gyroSensor == null) return
        running = true
        lastTimestampNs = 0L
        smoothVx = 0f
        smoothVy = 0f
        // SENSOR_DELAY_UI (~60ms / ~20-30Hz) drastically reduces CPU & sensor power draw
        sensorManager.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        if (!running) return
        running = false
        sensorManager.unregisterListener(this)
        lastTimestampNs = 0L
        smoothVx = 0f
        smoothVy = 0f
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!running || event.sensor.type != Sensor.TYPE_GYROSCOPE) return

        val now = event.timestamp
        if (lastTimestampNs == 0L) {
            lastTimestampNs = now
            return
        }
        val dt = ((now - lastTimestampNs) / 1_000_000_000f).coerceIn(0f, 0.12f)
        lastTimestampNs = now
        if (dt <= 0f) return

        val rawYaw = event.values[1] + event.values[2] * 0.35f
        val rawPitch = event.values[0]

        val deadzone = 0.065f
        val vx = if (abs(rawYaw) < deadzone) 0f else rawYaw
        val vy = if (abs(rawPitch) < deadzone) 0f else rawPitch

        val alpha = 0.45f
        smoothVx = smoothVx * (1f - alpha) + vx * alpha
        smoothVy = smoothVy * (1f - alpha) + vy * alpha

        // Zero-redraw threshold when stationary to save GPU/CPU cycles
        if (abs(smoothVx) < 0.015f && abs(smoothVy) < 0.015f) {
            smoothVx = 0f
            smoothVy = 0f
            return
        }

        val gain = 980f * config.gyroSensitivity
        val dx = -smoothVx * dt * gain
        val ySign = if (config.invertGyroY) 1f else -1f
        // Boost vertical gain slightly so reaching the top navbar requires minimal wrist tilt
        val dy = ySign * smoothVy * dt * gain * 1.35f

        if (abs(dx) >= 0.6f || abs(dy) >= 0.6f) {
            onMoveDelta(dx, dy)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
