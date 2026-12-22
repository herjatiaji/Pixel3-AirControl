package com.herjati.aircontrol

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var config: ControlConfig
    private lateinit var tvStatus: TextView
    private lateinit var tvGyroSens: TextView
    private lateinit var tvCamSens: TextView
    private lateinit var tvReelsSec: TextView
    private lateinit var tvHandSens: TextView

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        updateUi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        config = ControlConfig(this)

        tvStatus = findViewById(R.id.tvStatus)
        tvGyroSens = findViewById(R.id.tvGyroSens)
        tvCamSens = findViewById(R.id.tvCamSens)
        tvReelsSec = findViewById(R.id.tvReelsSec)
        tvHandSens = findViewById(R.id.tvHandSens)

        findViewById<Button>(R.id.btnOpenAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnGrantPerms).setOnClickListener {
            permLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }

        findViewById<Button>(R.id.btnModeGyro).setOnClickListener {
            config.controlMode = ControlMode.GYRO
            AirControlBridge.getService()?.applyControlMode(ControlMode.GYRO)
            updateUi()
        }

        findViewById<Button>(R.id.btnModeHand).setOnClickListener {
            if (!hasPerm(Manifest.permission.CAMERA)) {
                permLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                return@setOnClickListener
            }
            config.controlMode = ControlMode.HAND_GESTURE
            AirControlBridge.getService()?.applyControlMode(ControlMode.HAND_GESTURE)
            updateUi()
        }

        findViewById<Button>(R.id.btnModeCamera).setOnClickListener {
            if (!hasPerm(Manifest.permission.CAMERA)) {
                permLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                return@setOnClickListener
            }
            config.controlMode = ControlMode.CAMERA
            AirControlBridge.getService()?.applyControlMode(ControlMode.CAMERA)
            updateUi()
        }

        findViewById<Button>(R.id.btnModePaused).setOnClickListener {
            config.controlMode = ControlMode.PAUSED
            AirControlBridge.getService()?.applyControlMode(ControlMode.PAUSED)
            updateUi()
        }

        findViewById<Button>(R.id.btnScrollRead).setOnClickListener {
            AirControlBridge.getService()?.setAutoScroll(AutoScrollMode.READ_SMOOTH)
                ?: toast("Aktifkan layanan Accessibility dulu")
            updateUi()
        }

        findViewById<Button>(R.id.btnScrollReels).setOnClickListener {
            AirControlBridge.getService()?.setAutoScroll(AutoScrollMode.REELS_SWIPE)
                ?: toast("Aktifkan layanan Accessibility dulu")
            updateUi()
        }

        findViewById<Button>(R.id.btnScrollStop).setOnClickListener {
            AirControlBridge.getService()?.setAutoScroll(AutoScrollMode.OFF)
            updateUi()
        }

        findViewById<Button>(R.id.btnVoiceNow).setOnClickListener {
            if (!hasPerm(Manifest.permission.RECORD_AUDIO)) {
                permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                return@setOnClickListener
            }
            AirControlBridge.getService()?.toggleVoiceListening()
                ?: toast("Aktifkan layanan Accessibility dulu")
            updateUi()
        }

        findViewById<Button>(R.id.btnRecenter).setOnClickListener {
            AirControlBridge.getService()?.recenterCursor()
                ?: toast("Aktifkan layanan Accessibility dulu")
        }

        findViewById<Button>(R.id.btnVoiceAccessBackup).setOnClickListener {
            openVoiceAccessOrPlayStore()
        }

        setupSlidersAndSwitches()
    }

    private fun setupSlidersAndSwitches() {
        val sbGyro = findViewById<SeekBar>(R.id.sbGyroSens)
        sbGyro.progress = ((config.gyroSensitivity - 0.4f) * 10f).toInt().coerceIn(0, 30)
        sbGyro.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = 0.4f + progress * 0.1f
                config.gyroSensitivity = value
                tvGyroSens.text = String.format("Sensitivitas Gyro: %.1fx", value)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val sbCam = findViewById<SeekBar>(R.id.sbCamSens)
        sbCam.progress = ((config.cameraSensitivity - 0.5f) * 10f).toInt().coerceIn(0, 30)
        sbCam.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = 0.5f + progress * 0.1f
                config.cameraSensitivity = value
                tvCamSens.text = String.format("Sensitivitas Kamera Wajah: %.1fx", value)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val sbReels = findViewById<SeekBar>(R.id.sbReelsSec)
        sbReels.progress = (config.reelsIntervalSec - 3).coerceIn(0, 27)
        sbReels.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val sec = 3 + progress
                config.reelsIntervalSec = sec
                tvReelsSec.text = "Interval Auto Reels/TikTok: $sec detik"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        val sbHand = findViewById<SeekBar>(R.id.sbHandSens)
        sbHand.progress = ((config.handSwipeSensitivity - 0.6f) * 10f).toInt().coerceIn(0, 16)
        sbHand.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = 0.6f + progress * 0.1f
                config.handSwipeSensitivity = value
                tvHandSens.text = String.format("Sensitivitas Swipe Tangan: %.1fx", value)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        findViewById<Switch>(R.id.swHandPinch).apply {
            isChecked = config.handPinchClickEnabled
            setOnCheckedChangeListener { _, checked -> config.handPinchClickEnabled = checked }
        }

        findViewById<Switch>(R.id.swSmileClick).apply {
            isChecked = config.cameraSmileClickEnabled
            setOnCheckedChangeListener { _, checked -> config.cameraSmileClickEnabled = checked }
        }

        findViewById<Switch>(R.id.swBlinkClick).apply {
            isChecked = config.cameraBlinkClickEnabled
            setOnCheckedChangeListener { _, checked -> config.cameraBlinkClickEnabled = checked }
        }

        findViewById<Switch>(R.id.swVoiceContinuous).apply {
            isChecked = config.voiceContinuous
            setOnCheckedChangeListener { _, checked -> config.voiceContinuous = checked }
        }
    }

    private fun openVoiceAccessOrPlayStore() {
        val pkg = "com.google.android.apps.accessibility.voiceaccess"
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            startActivity(launch)
        } else {
            val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
            runCatching { startActivity(market) }.onFailure {
                startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
                    )
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AirControlBridge.setUiListener { runOnUiThread { updateUi() } }
        updateUi()
    }

    override fun onPause() {
        AirControlBridge.setUiListener(null)
        super.onPause()
    }

    private fun updateUi() {
        val svc = AirControlBridge.getService()
        val svcState = if (svc != null) "AKTIF" else "BELUM AKTIF"
        val camState = if (hasPerm(Manifest.permission.CAMERA)) "OK" else "Belum izin"
        val micState = if (hasPerm(Manifest.permission.RECORD_AUDIO)) "OK" else "Belum izin"
        val scrollState = svc?.getAutoScrollMode()?.label ?: "OFF"
        tvStatus.text =
            "Accessibility: $svcState | Mode: ${config.controlMode.label}\n" +
                "Kamera: $camState | Mic: $micState | Auto-Scroll: $scrollState"
        tvGyroSens.text = String.format("Sensitivitas Gyro: %.1fx", config.gyroSensitivity)
        tvCamSens.text = String.format("Sensitivitas Kamera Wajah: %.1fx", config.cameraSensitivity)
        tvReelsSec.text = "Interval Auto Reels/TikTok: ${config.reelsIntervalSec} detik"
        tvHandSens.text = String.format("Sensitivitas Swipe Tangan: %.1fx", config.handSwipeSensitivity)
    }

    private fun hasPerm(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
