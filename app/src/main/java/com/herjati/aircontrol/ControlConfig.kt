package com.herjati.aircontrol

import android.content.Context
import android.content.SharedPreferences

enum class ControlMode(val label: String) {
    GYRO("GYRO"),
    HAND_GESTURE("GESTURE TANGAN"),
    CAMERA("KAMERA WAJAH"),
    PAUSED("VOL NORMAL")
}

enum class AutoScrollMode(val label: String) {
    OFF("OFF"),
    READ_SMOOTH("BACA"),
    REELS_SWIPE("REELS/TIKTOK")
}

class ControlConfig(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("air_control_prefs", Context.MODE_PRIVATE)

    var controlMode: ControlMode
        get() = runCatching {
            ControlMode.valueOf(prefs.getString("control_mode", ControlMode.GYRO.name)!!)
        }.getOrDefault(ControlMode.GYRO)
        set(value) = prefs.edit().putString("control_mode", value.name).apply()

    var gyroSensitivity: Float
        get() = prefs.getFloat("gyro_sensitivity", 1.3f).coerceIn(0.4f, 3.5f)
        set(value) = prefs.edit().putFloat("gyro_sensitivity", value.coerceIn(0.4f, 3.5f)).apply()

    var cameraSensitivity: Float
        get() = prefs.getFloat("camera_sensitivity", 1.4f).coerceIn(0.5f, 3.5f)
        set(value) = prefs.edit().putFloat("camera_sensitivity", value.coerceIn(0.5f, 3.5f)).apply()

    var cameraSmileClickEnabled: Boolean
        get() = prefs.getBoolean("camera_smile_click", true)
        set(value) = prefs.edit().putBoolean("camera_smile_click", value).apply()

    var cameraBlinkClickEnabled: Boolean
        get() = prefs.getBoolean("camera_blink_click", true)
        set(value) = prefs.edit().putBoolean("camera_blink_click", value).apply()

    var reelsIntervalSec: Int
        get() = prefs.getInt("reels_interval_sec", 10).coerceIn(3, 30)
        set(value) = prefs.edit().putInt("reels_interval_sec", value.coerceIn(3, 30)).apply()

    var readIntervalSec: Int
        get() = prefs.getInt("read_interval_sec", 4).coerceIn(2, 15)
        set(value) = prefs.edit().putInt("read_interval_sec", value.coerceIn(2, 15)).apply()

    var voiceContinuous: Boolean
        get() = prefs.getBoolean("voice_continuous", false)
        set(value) = prefs.edit().putBoolean("voice_continuous", value).apply()

    var invertGyroY: Boolean
        get() = prefs.getBoolean("invert_gyro_y", false)
        set(value) = prefs.edit().putBoolean("invert_gyro_y", value).apply()

    var handSwipeSensitivity: Float
        get() = prefs.getFloat("hand_swipe_sensitivity", 1.1f).coerceIn(0.6f, 2.2f)
        set(value) = prefs.edit().putFloat("hand_swipe_sensitivity", value.coerceIn(0.6f, 2.2f)).apply()

    var handPinchClickEnabled: Boolean
        get() = prefs.getBoolean("hand_pinch_click", true)
        set(value) = prefs.edit().putBoolean("hand_pinch_click", value).apply()
}
