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
    private lateinit var tvReelsSec: TextView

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
        tvReelsSec = findViewById(R.id.tvReelsSec)

        findViewById<Button>(R.id.btnOpenAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnGrantPerms).setOnClickListener {
            permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        }

        findViewById<Button>(R.id.btnModeGyro).setOnClickListener {
            config.controlMode = ControlMode.GYRO
            AirControlBridge.getService()?.applyControlMode(ControlMode.GYRO)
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

        findViewById<Switch>(R.id.swAutoHideIdle).apply {
            isChecked = config.autoHideCursorWhenIdle
            setOnCheckedChangeListener { _, checked -> config.autoHideCursorWhenIdle = checked }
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
        val micState = if (hasPerm(Manifest.permission.RECORD_AUDIO)) "OK" else "Belum izin"
        val scrollState = svc?.getAutoScrollMode()?.label ?: "OFF"
        tvStatus.text =
            "Accessibility: $svcState | Mode: ${config.controlMode.label}\n" +
                "Mic: $micState | Auto-Scroll: $scrollState | Hemat Daya: ON"
        tvGyroSens.text = String.format("Sensitivitas Gyro: %.1fx", config.gyroSensitivity)
        tvReelsSec.text = "Interval Auto Reels/TikTok: ${config.reelsIntervalSec} detik"
    }

    private fun hasPerm(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
