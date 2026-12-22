package com.herjati.aircontrol

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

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
        sensorManager.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        if (!running) return
        running = false
        sensorManager.unregisterListener(this)
        lastTimestampNs = 0L
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!running || event.sensor.type != Sensor.TYPE_GYROSCOPE) return

        val now = event.timestamp
        if (lastTimestampNs == 0L) {
            lastTimestampNs = now
            return
        }
        val dt = ((now - lastTimestampNs) / 1_000_000_000f).coerceIn(0f, 0.08f)
        lastTimestampNs = now
        if (dt <= 0f) return

        // Portrait orientation on Pixel 3:
        // values[1] = rotation around Y axis (tilting/turning phone left-right)
        // values[0] = rotation around X axis (tilting phone forward/backward)
        // values[2] = rotation around Z axis (yaw when held flat)
        val rawYaw = event.values[1] + event.values[2] * 0.35f
        val rawPitch = event.values[0]

        val deadzone = 0.055f
        val vx = if (abs(rawYaw) < deadzone) 0f else rawYaw
        val vy = if (abs(rawPitch) < deadzone) 0f else rawPitch

        // Exponential smoothing for steady pointer control
        val alpha = 0.38f
        smoothVx = smoothVx * (1f - alpha) + vx * alpha
        smoothVy = smoothVy * (1f - alpha) + vy * alpha

        if (abs(smoothVx) < 0.01f && abs(smoothVy) < 0.01f) return

        val gain = 980f * config.gyroSensitivity
        val dx = -smoothVx * dt * gain
        val ySign = if (config.invertGyroY) 1f else -1f
        // Boost vertical gain slightly so reaching the top navbar requires minimal wrist tilt
        val dy = ySign * smoothVy * dt * gain * 1.35f

        onMoveDelta(dx, dy)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
