package com.herjati.aircontrol

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

/**
 * Adaptive low-power gyroscope air-mouse controller tuned for Pixel 3.
 * - Active (moving): 60 Hz (16,666 us) for buttery smooth 1:1 60 FPS cursor tracking.
 * - Idle (still > 3s): automatically downshifts to ~12.5 Hz (80,000 us) with 0 redraws
 *   to preserve battery while reading or resting the phone.
 */
class GyroController(
    context: Context,
    private val config: ControlConfig,
    private val onMoveDelta: (dx: Float, dy: Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private var running = false
    private var isLowPowerRate = false
    private var lastTimestampNs = 0L
    private var lastMotionNs = 0L
    private var smoothVx = 0f
    private var smoothVy = 0f

    val isAvailable: Boolean get() = gyroSensor != null

    fun start() {
        if (running || gyroSensor == null) return
        running = true
        isLowPowerRate = false
        lastTimestampNs = 0L
        lastMotionNs = 0L
        smoothVx = 0f
        smoothVy = 0f
        sensorManager.registerListener(this, gyroSensor, ACTIVE_PERIOD_US)
    }

    fun stop() {
        if (!running) return
        running = false
        isLowPowerRate = false
        sensorManager.unregisterListener(this)
        lastTimestampNs = 0L
        lastMotionNs = 0L
        smoothVx = 0f
        smoothVy = 0f
    }

    private fun switchSamplingRate(lowPower: Boolean) {
        if (!running || gyroSensor == null || isLowPowerRate == lowPower) return
        isLowPowerRate = lowPower
        sensorManager.unregisterListener(this)
        val periodUs = if (lowPower) IDLE_PERIOD_US else ACTIVE_PERIOD_US
        sensorManager.registerListener(this, gyroSensor, periodUs)
        lastTimestampNs = 0L
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!running || event.sensor.type != Sensor.TYPE_GYROSCOPE) return

        val now = event.timestamp
        if (lastTimestampNs == 0L) {
            lastTimestampNs = now
            if (lastMotionNs == 0L) lastMotionNs = now
            return
        }
        val dt = ((now - lastTimestampNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
        lastTimestampNs = now
        if (dt <= 0f) return

        val rawYaw = event.values[1] + event.values[2] * 0.35f
        val rawPitch = event.values[0]

        val deadzone = if (isLowPowerRate) 0.06f else 0.042f
        val hasMotion = abs(rawYaw) >= deadzone || abs(rawPitch) >= deadzone
        if (hasMotion) {
            lastMotionNs = now
            if (isLowPowerRate) {
                switchSamplingRate(lowPower = false)
            }
        } else if (!isLowPowerRate && now - lastMotionNs >= IDLE_DOWNSHIFT_NS) {
            smoothVx = 0f
            smoothVy = 0f
            switchSamplingRate(lowPower = true)
            return
        }

        val vx = if (abs(rawYaw) < deadzone) 0f else rawYaw
        val vy = if (abs(rawPitch) < deadzone) 0f else rawPitch

        val alpha = 0.50f
        smoothVx = smoothVx * (1f - alpha) + vx * alpha
        smoothVy = smoothVy * (1f - alpha) + vy * alpha

        // Zero-redraw threshold when stationary to save GPU/CPU cycles
        if (abs(smoothVx) < 0.012f && abs(smoothVy) < 0.012f) {
            smoothVx = 0f
            smoothVy = 0f
            return
        }

        val gain = 980f * config.gyroSensitivity
        val dx = -smoothVx * dt * gain
        val ySign = if (config.invertGyroY) 1f else -1f
        // Boost vertical gain slightly so reaching the top navbar requires minimal wrist tilt
        val dy = ySign * smoothVy * dt * gain * 1.35f

        if (abs(dx) >= 0.35f || abs(dy) >= 0.35f) {
            onMoveDelta(dx, dy)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val ACTIVE_PERIOD_US = 16_666 // 60 Hz (matches Pixel 3 60 Hz OLED)
        private const val IDLE_PERIOD_US = 80_000   // ~12.5 Hz when stationary
        private const val IDLE_DOWNSHIFT_NS = 3_000_000_000L // 3 seconds still -> low-power mode
    }
}
