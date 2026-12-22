package com.herjati.aircontrol

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

class AirControlAccessibilityService : AccessibilityService() {

    private lateinit var config: ControlConfig
    private lateinit var windowManager: WindowManager
    private lateinit var cursorView: CursorOverlayView
    private lateinit var gyroController: GyroController
    private lateinit var autoScrollController: AutoScrollController
    private lateinit var voiceController: VoiceCommandController
    private val mainHandler = Handler(Looper.getMainLooper())

    private var screenWidth = 1080
    private var screenHeight = 2160
    private var cursorX = 540f
    private var cursorY = 1080f

    // Volume button state machine
    private var volUpPressed = false
    private var volDownPressed = false
    private var chordConsumed = false
    private var volUpLongFired = false
    private var volDownLongFired = false
    private var volUpTapCount = 0
    private var volDownTapCount = 0
    private val pausedVolUpTimestamps = ArrayDeque<Long>()

    // Automatic camera yield when user opens Camera / Video Call / QR apps
    private var cameraManager: CameraManager? = null
    private var suspendedCameraMode: ControlMode? = null
    private var currentForegroundPkg: String = ""
    private var frontCameraAvailable = true
    private var lastNotifOpenMs = 0L

    private val resumeCameraRunnable = Runnable {
        val pending = suspendedCameraMode ?: return@Runnable
        if (frontCameraAvailable && !isCameraApp(currentForegroundPkg, "")) {
            suspendedCameraMode = null
            applyControlMode(pending, announce = false)
            showBanner("MODE ${pending.label} AKTIF LAGI", "Kamera sudah bebas dipakai kembali")
        }
    }

    private val cameraAvailabilityCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(cameraId: String) {
            if (cameraId == "1") {
                frontCameraAvailable = true
                if (suspendedCameraMode != null && !isCameraApp(currentForegroundPkg, "")) {
                    mainHandler.removeCallbacks(resumeCameraRunnable)
                    mainHandler.postDelayed(resumeCameraRunnable, 900L)
                }
            }
        }

        override fun onCameraUnavailable(cameraId: String) {
            if (cameraId == "1") {
                frontCameraAvailable = false
            }
        }
    }

    private val volUpLongRunnable = Runnable {
        if (volUpPressed && !chordConsumed) {
            volUpLongFired = true
            volUpTapCount = 0
            vibrate(45L)
            if (voiceController.isListening) {
                voiceController.stopListening()
                showBanner("MIC MATI", "Tahan Vol+ untuk perintah suara")
            } else {
                voiceController.startListening(config.voiceContinuous)
            }
        }
    }

    private val volDownLongRunnable = Runnable {
        if (volDownPressed && !chordConsumed) {
            volDownLongFired = true
            volDownTapCount = 0
            vibrate(35L)
            performGlobalAction(GLOBAL_ACTION_BACK)
            showBanner("KEMBALI (BACK)", "Tahan Vol- → Back")
        }
    }

    private val volUpTapCommitRunnable = Runnable {
        val taps = volUpTapCount
        volUpTapCount = 0
        when {
            taps >= 3 -> {
                vibrate(45L)
                cycleControlMode()
            }
            taps == 2 -> {
                vibrate(25L)
                val nearCenter = kotlin.math.abs(cursorX - screenWidth / 2f) < screenWidth * 0.12f &&
                    kotlin.math.abs(cursorY - screenHeight / 2f) < screenHeight * 0.10f
                if (nearCenter) {
                    jumpCursorToTopNavbar()
                    showBanner("LOMPAT KE ATAS ↓", "Vol- 1x=Notif | Geser kiri/kanan=Navbar")
                } else {
                    recenterCursor()
                    showBanner("RESET TENGAH", "Vol+ 2x lagi = Lompat ke Navbar Atas")
                }
            }
            taps == 1 -> {
                vibrate(18L)
                performTap(cursorX, cursorY)
            }
        }
    }

    private val volDownTapCommitRunnable = Runnable {
        val taps = volDownTapCount
        volDownTapCount = 0
        if (autoScrollController.currentMode != AutoScrollMode.OFF && taps == 1) {
            autoScrollController.stop()
            vibrate(30L)
            showBanner("AUTO-SCROLL STOP", "Tekan Vol- lagi untuk scroll manual")
            return@Runnable
        }
        when {
            taps >= 3 -> {
                vibrate(35L)
                performGlobalAction(GLOBAL_ACTION_HOME)
                showBanner("BERANDA (HOME)", "Vol- 3x → Home")
            }
            taps == 2 -> {
                vibrate(18L)
                if (!isCameraApp(currentForegroundPkg, "") && cursorY <= screenHeight * 0.07f) {
                    performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                    showBanner("QUICK SETTINGS", "Tepi atas + Vol- 2x")
                } else {
                    performScrollUp()
                    showBanner("SCROLL ATAS", "Vol- 2x")
                }
            }
            taps == 1 -> {
                vibrate(18L)
                if (isCameraApp(currentForegroundPkg, "")) {
                    if (clickCameraShutter()) {
                        showBanner("SHUTTER JEPRET!", "Vol- 1x di Kamera")
                    } else {
                        performTap(screenWidth * 0.5f, screenHeight * 0.85f)
                        showBanner("SHUTTER TAP", "Vol- 1x di Kamera")
                    }
                } else if (cursorY <= screenHeight * 0.07f) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastNotifOpenMs < 4000L) {
                        lastNotifOpenMs = 0L
                        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                        showBanner("QUICK SETTINGS", "Tepi atas + Vol-")
                    } else {
                        lastNotifOpenMs = now
                        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                        showBanner("NOTIFIKASI", "Tekan Vol- lagi = Quick Settings")
                    }
                } else if (cursorX <= screenWidth * 0.07f) {
                    performSwipeLeft()
                    showBanner("← SWIPE KIRI", "Edge-Swipe tepi kiri + Vol-")
                } else if (cursorX >= screenWidth * 0.93f) {
                    performSwipeRight()
                    showBanner("SWIPE KANAN →", "Edge-Swipe tepi kanan + Vol-")
                } else {
                    performScrollDown()
                }
            }
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    gyroController.stop()
                    autoScrollController.stop()
                    voiceController.stopListening()
                    CameraHeadService.stop(this@AirControlAccessibilityService)
                    HandGestureService.stop(this@AirControlAccessibilityService)
                }
                Intent.ACTION_SCREEN_ON -> {
                    applyControlMode(config.controlMode, announce = false)
                }
                ACTION_CMD -> {
                    val cmd = intent.getStringExtra("cmd") ?: return
                    handleVoiceCommand(cmd)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        config = ControlConfig(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val dm = resources.displayMetrics
        screenWidth = dm.widthPixels
        screenHeight = dm.heightPixels
        cursorX = screenWidth / 2f
        cursorY = screenHeight / 2f

        setupOverlay()

        gyroController = GyroController(this, config) { dx, dy ->
            moveCursorBy(dx, dy)
        }

        autoScrollController = AutoScrollController(
            config = config,
            onScrollStep = { mode ->
                when (mode) {
                    AutoScrollMode.REELS_SWIPE -> performReelsSwipeUp()
                    AutoScrollMode.READ_SMOOTH -> performReadScrollDown()
                    AutoScrollMode.OFF -> Unit
                }
            },
            onStateChanged = {
                refreshHud()
                AirControlBridge.notifyUi()
            }
        )

        voiceController = VoiceCommandController(
            context = this,
            config = config,
            onListeningChanged = { listening ->
                refreshHud(listening = listening)
                AirControlBridge.notifyUi()
            },
            onCommandHeard = { text ->
                handleVoiceCommand(text)
            },
            onErrorMessage = { msg ->
                showBanner("SUARA", msg)
            }
        )

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(ACTION_CMD)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemReceiver, filter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(systemReceiver, filter)
        }

        AirControlBridge.attachService(this)
        cameraManager = getSystemService(CAMERA_SERVICE) as? CameraManager
        runCatching {
            cameraManager?.registerAvailabilityCallback(cameraAvailabilityCallback, mainHandler)
        }
        applyControlMode(config.controlMode, announce = true)
    }

    private fun setupOverlay() {
        cursorView = CursorOverlayView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        windowManager.addView(cursorView, params)
    }

    fun applyControlMode(mode: ControlMode, announce: Boolean = true, keepSuspended: Boolean = false) {
        if (!keepSuspended && mode != ControlMode.GYRO) {
            suspendedCameraMode = null
        }
        config.controlMode = mode
        gyroController.stop()
        CameraHeadService.stop(this)
        HandGestureService.stop(this)

        when (mode) {
            ControlMode.GYRO -> {
                cursorView.cursorVisible = true
                recenterCursor()
                gyroController.start()
            }
            ControlMode.HAND_GESTURE -> {
                cursorView.cursorVisible = true
                recenterCursor()
                gyroController.start()
                HandGestureService.start(this)
            }
            ControlMode.CAMERA -> {
                cursorView.cursorVisible = true
                recenterCursor()
                CameraHeadService.start(this)
            }
            ControlMode.PAUSED -> {
                cursorView.cursorVisible = false
                autoScrollController.stop()
                voiceController.stopListening()
            }
        }
        if (announce) vibrate(35L)
        refreshHud()
        AirControlBridge.notifyUi()
    }

    fun suspendCameraForExternalApp(reason: String) {
        mainHandler.post {
            val current = config.controlMode
            if (current == ControlMode.HAND_GESTURE || current == ControlMode.CAMERA) {
                suspendedCameraMode = current
                CameraHeadService.stop(this)
                HandGestureService.stop(this)
                config.controlMode = ControlMode.GYRO
                cursorView.cursorVisible = true
                gyroController.start()
                refreshHud()
                showBanner("KAMERA DILEPAS SEMENTARA", "$reason → Gyro aktif (otomatis balik)")
                AirControlBridge.notifyUi()
            }
        }
    }

    fun cycleControlMode() {
        val cameraBusy = isCameraApp(currentForegroundPkg, "") || !frontCameraAvailable
        if (cameraBusy) {
            // Skip HAND_GESTURE and CAMERA while another app owns the camera!
            // Toggle directly between GYRO <-> PAUSED (VOLUME NORMAL / hardware shutter).
            val next = if (config.controlMode == ControlMode.PAUSED) {
                ControlMode.GYRO
            } else {
                ControlMode.PAUSED
            }
            applyControlMode(next, announce = true, keepSuspended = true)
            if (next == ControlMode.PAUSED) {
                showBanner("VOLUME NORMAL (SHUTTER)", "Tekan Vol+/Vol- untuk foto | Vol+ 3x=Kursor lagi")
            } else {
                showBanner("GYRO (KAMERA APP)", "Vol- 1x=Jepret | Vol+ 1x=Klik | Vol+ 3x=Vol Normal")
            }
            return
        }

        val next = when (config.controlMode) {
            ControlMode.GYRO -> ControlMode.HAND_GESTURE
            ControlMode.HAND_GESTURE -> ControlMode.CAMERA
            ControlMode.CAMERA -> ControlMode.PAUSED
            ControlMode.PAUSED -> ControlMode.GYRO
        }
        applyControlMode(next, announce = true)
    }

    fun setAutoScroll(mode: AutoScrollMode) {
        autoScrollController.start(mode)
    }

    fun getAutoScrollMode(): AutoScrollMode = autoScrollController.currentMode

    fun toggleVoiceListening() {
        if (voiceController.isListening) {
            voiceController.stopListening()
        } else {
            voiceController.startListening(config.voiceContinuous)
        }
    }

    fun isVoiceListening(): Boolean = voiceController.isListening

    fun recenterCursor() {
        cursorX = screenWidth / 2f
        cursorY = screenHeight / 2f
        cursorView.edgeZone = 0
        cursorView.updateCursor(cursorX, cursorY)
        if (config.controlMode == ControlMode.CAMERA) {
            CameraHeadService.recalibrate(this)
        }
    }

    fun jumpCursorToTopNavbar() {
        cursorX = screenWidth / 2f
        cursorY = (screenHeight * 0.045f).coerceAtLeast(24f)
        cursorView.edgeZone = if (isCameraApp(currentForegroundPkg, "")) 0 else 2
        cursorView.updateCursor(cursorX, cursorY)
    }

    fun moveCursorBy(dx: Float, dy: Float) {
        cursorX = (cursorX + dx).coerceIn(12f, screenWidth - 12f)
        cursorY = (cursorY + dy).coerceIn(12f, screenHeight - 12f)
        cursorView.edgeZone = when {
            isCameraApp(currentForegroundPkg, "") -> 0
            cursorY <= screenHeight * 0.07f -> 2
            cursorX <= screenWidth * 0.07f -> -1
            cursorX >= screenWidth * 0.93f -> 1
            else -> 0
        }
        cursorView.updateCursor(cursorX, cursorY)
    }

    fun performCameraTriggerTap(label: String) {
        mainHandler.post {
            vibrate(25L)
            performTap(cursorX, cursorY)
            showBanner(label, "Posisi (${cursorX.toInt()}, ${cursorY.toInt()})")
        }
    }

    fun performHandAirGesture(gesture: AirHandGesture) {
        mainHandler.post {
            vibrate(22L)
            when (gesture) {
                AirHandGesture.SWIPE_RIGHT -> {
                    performSwipeRight()
                    showBanner("TANGAN → SWIPE KANAN", "Geser ke kanan")
                }
                AirHandGesture.SWIPE_LEFT -> {
                    performSwipeLeft()
                    showBanner("TANGAN ← SWIPE KIRI", "Geser ke kiri")
                }
                AirHandGesture.SWIPE_UP -> {
                    performReelsSwipeUp()
                    showBanner("TANGAN ↑ SWIPE ATAS", "Scroll bawah / lanjut")
                }
                AirHandGesture.SWIPE_DOWN -> {
                    performScrollUp()
                    showBanner("TANGAN ↓ SWIPE BAWAH", "Scroll atas / sebelumnya")
                }
                AirHandGesture.PINCH_CLICK -> {
                    performTap(cursorX, cursorY)
                    showBanner("TANGAN: PINCH → KLIK", "Tap di (${cursorX.toInt()}, ${cursorY.toInt()})")
                }
            }
        }
    }

    fun onCameraError(msg: String) {
        mainHandler.post {
            val lower = msg.lowercase(Locale.ROOT)
            if (lower.contains("in_use") || lower.contains("in use") || lower.contains("disconnected") || lower.contains("max_cameras")) {
                suspendCameraForExternalApp("Kamera dipakai app lain")
            } else {
                showBanner("KAMERA ERROR", msg)
                applyControlMode(ControlMode.GYRO, announce = false)
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false
        }

        // Track both volume buttons for chord detection (Vol+ + Vol- together = switch mode)
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount > 0) {
                return config.controlMode != ControlMode.PAUSED || chordConsumed
            }
            if (code == KeyEvent.KEYCODE_VOLUME_UP) volUpPressed = true
            if (code == KeyEvent.KEYCODE_VOLUME_DOWN) volDownPressed = true

            if (volUpPressed && volDownPressed) {
                chordConsumed = true
                mainHandler.removeCallbacks(volUpLongRunnable)
                mainHandler.removeCallbacks(volDownLongRunnable)
                mainHandler.removeCallbacks(volUpTapCommitRunnable)
                mainHandler.removeCallbacks(volDownTapCommitRunnable)
                volUpTapCount = 0
                volDownTapCount = 0
                cycleControlMode()
                return true
            }

            // In PAUSED mode, let volume buttons behave like normal Android volume!
            if (config.controlMode == ControlMode.PAUSED) {
                return false
            }

            if (code == KeyEvent.KEYCODE_VOLUME_UP) {
                volUpLongFired = false
                mainHandler.postDelayed(volUpLongRunnable, 550L)
            } else {
                volDownLongFired = false
                mainHandler.postDelayed(volDownLongRunnable, 550L)
            }
            return true
        }

        if (event.action == KeyEvent.ACTION_UP) {
            if (code == KeyEvent.KEYCODE_VOLUME_UP) {
                volUpPressed = false
                mainHandler.removeCallbacks(volUpLongRunnable)
            } else {
                volDownPressed = false
                mainHandler.removeCallbacks(volDownLongRunnable)
            }

            if (chordConsumed) {
                if (!volUpPressed && !volDownPressed) {
                    chordConsumed = false
                }
                return true
            }

            if (config.controlMode == ControlMode.PAUSED) {
                // Allow normal volume adjustment, but detect 3x quick Vol+ to wake AirControl back up!
                if (code == KeyEvent.KEYCODE_VOLUME_UP) {
                    val now = SystemClock.uptimeMillis()
                    pausedVolUpTimestamps.addLast(now)
                    while (pausedVolUpTimestamps.isNotEmpty() && now - pausedVolUpTimestamps.first() > 950L) {
                        pausedVolUpTimestamps.removeFirst()
                    }
                    if (pausedVolUpTimestamps.size >= 3) {
                        pausedVolUpTimestamps.clear()
                        applyControlMode(ControlMode.GYRO, announce = true, keepSuspended = true)
                        showBanner("AIRCONTROL AKTIF", "Vol+ 3x → Kembali ke Mode GYRO")
                    }
                }
                return false
            }

            if (code == KeyEvent.KEYCODE_VOLUME_UP && !volUpLongFired) {
                volUpTapCount++
                mainHandler.removeCallbacks(volUpTapCommitRunnable)
                mainHandler.postDelayed(volUpTapCommitRunnable, 290L)
            } else if (code == KeyEvent.KEYCODE_VOLUME_DOWN && !volDownLongFired) {
                volDownTapCount++
                mainHandler.removeCallbacks(volDownTapCommitRunnable)
                mainHandler.postDelayed(volDownTapCommitRunnable, 290L)
            }
            return true
        }
        return false
    }

    fun performTap(x: Float, y: Float) {
        cursorView.triggerClickFlash()
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 55L)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun performLongPress(x: Float, y: Float) {
        cursorView.triggerClickFlash()
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 650L)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun performSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 280L) {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun performScrollDown() {
        performSwipe(screenWidth * 0.5f, screenHeight * 0.75f, screenWidth * 0.5f, screenHeight * 0.25f, 260L)
    }

    fun performReelsSwipeUp() {
        performSwipe(screenWidth * 0.5f, screenHeight * 0.80f, screenWidth * 0.5f, screenHeight * 0.18f, 220L)
    }

    fun performReadScrollDown() {
        performSwipe(screenWidth * 0.5f, screenHeight * 0.66f, screenWidth * 0.5f, screenHeight * 0.36f, 450L)
    }

    fun performScrollUp() {
        performSwipe(screenWidth * 0.5f, screenHeight * 0.28f, screenWidth * 0.5f, screenHeight * 0.78f, 260L)
    }

    fun performSwipeLeft() {
        performSwipe(screenWidth * 0.82f, screenHeight * 0.5f, screenWidth * 0.18f, screenHeight * 0.5f, 240L)
    }

    fun performSwipeRight() {
        performSwipe(screenWidth * 0.18f, screenHeight * 0.5f, screenWidth * 0.82f, screenHeight * 0.5f, 240L)
    }

    fun handleVoiceCommand(rawText: String) {
        val text = rawText.lowercase(Locale.ROOT).trim()
        showBanner("SUARA: \"$rawText\"", "Memproses perintah...")

        when {
            text.startsWith("ketik ") || text.startsWith("tulis ") -> {
                val content = rawText.substringAfter(" ").trim()
                if (typeTextIntoFocusedField(content)) {
                    showBanner("DIKETIK", "\"$content\"")
                } else {
                    showBanner("GAGAL KETIK", "Klik kolom teks dulu baru bilang 'ketik ...'")
                }
            }
            text.startsWith("buka ") || text.startsWith("open ") -> {
                val appQuery = text.substringAfter(" ").trim()
                if (launchAppByName(appQuery)) {
                    showBanner("BUKA APP", appQuery)
                } else {
                    showBanner("APP TIDAK KETEMU", appQuery)
                }
            }
            text.startsWith("klik ") || text.startsWith("tekan ") || text.startsWith("pilih ") || text.startsWith("tap ") -> {
                val target = text.substringAfter(" ").trim()
                if (clickNodeByText(target)) {
                    showBanner("KLIK TEKS", target)
                } else {
                    showBanner("TIDAK KETEMU", "\"$target\" tidak ada di layar")
                }
            }
            text == "foto" || text == "jepret" || text == "potret" || text == "rekam" || text == "shutter" -> {
                if (clickCameraShutter()) {
                    showBanner("SHUTTER JEPRET!", "Perintah suara: $rawText")
                } else {
                    performTap(cursorX, cursorY)
                    showBanner("TAP SHUTTER", "Di posisi kursor")
                }
            }
            text == "klik" || text == "tekan" || text == "tap" || text == "pilih" -> {
                performTap(cursorX, cursorY)
                showBanner("KLIK KURSOR", "(${cursorX.toInt()}, ${cursorY.toInt()})")
            }
            text.contains("tahan") || text.contains("long press") -> {
                performLongPress(cursorX, cursorY)
                showBanner("TAHAN KURSOR", "(${cursorX.toInt()}, ${cursorY.toInt()})")
            }
            text == "kirim" || text == "send" -> {
                if (!clickNodeByText("kirim") && !clickNodeByText("send")) {
                    performTap(cursorX, cursorY)
                }
                showBanner("KIRIM", "Tombol kirim ditekan")
            }
            text.contains("berhenti") || text.contains("stop") || text == "pause" -> {
                autoScrollController.stop()
                voiceController.stopListening()
                showBanner("BERHENTI", "Auto-scroll & mic dimatikan")
            }
            text.contains("tiktok") || text.contains("reels") || text.contains("shorts") || text.contains("auto video") -> {
                autoScrollController.start(AutoScrollMode.REELS_SWIPE)
                showBanner("AUTO-SCROLL VIDEO", "Geser tiap ${config.reelsIntervalSec} detik")
            }
            text.contains("auto scroll") || text.contains("mulai scroll") || text.contains("auto baca") -> {
                autoScrollController.start(AutoScrollMode.READ_SMOOTH)
                showBanner("AUTO-SCROLL BACA", "Geser tiap ${config.readIntervalSec} detik")
            }
            text.contains("bawah") || text.contains("turun") || text == "lanjut" || text == "next" -> {
                performScrollDown()
                showBanner("SCROLL BAWAH", "OK")
            }
            text.contains("atas") || text.contains("naik") -> {
                performScrollUp()
                showBanner("SCROLL ATAS", "OK")
            }
            text.contains("kiri") -> {
                performSwipeLeft()
                showBanner("GESER KIRI", "OK")
            }
            text.contains("kanan") -> {
                performSwipeRight()
                showBanner("GESER KANAN", "OK")
            }
            text.contains("kembali") || text == "back" || text == "balik" -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
                showBanner("KEMBALI", "Back")
            }
            text.contains("beranda") || text == "home" || text == "utama" -> {
                performGlobalAction(GLOBAL_ACTION_HOME)
                showBanner("BERANDA", "Home")
            }
            text.contains("aplikasi") || text.contains("recent") || text.contains("riwayat") -> {
                performGlobalAction(GLOBAL_ACTION_RECENTS)
                showBanner("RECENT APPS", "OK")
            }
            text.contains("quick setting") || text.contains("pengaturan cepat") || text.contains("panel cepat") || text == "senter" -> {
                performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                showBanner("QUICK SETTINGS", "OK")
            }
            text.contains("notifikasi") || text.contains("notif") -> {
                performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                showBanner("NOTIFIKASI", "OK")
            }
            text.contains("mode gyro") || text == "gyro" || text == "giro" -> {
                applyControlMode(ControlMode.GYRO)
            }
            text.contains("mode tangan") || text.contains("gesture tangan") || text == "tangan" -> {
                applyControlMode(ControlMode.HAND_GESTURE)
            }
            text.contains("mode kamera") || text == "kamera" || text.contains("wajah") -> {
                applyControlMode(ControlMode.CAMERA)
            }
            text.contains("mode normal") || text.contains("mode volume") || text == "diam" -> {
                applyControlMode(ControlMode.PAUSED)
            }
            text.contains("tengah") || text.contains("reset") -> {
                recenterCursor()
                showBanner("RESET KURSOR", "Ke tengah layar")
            }
            text.contains("kunci layar") || text == "tidur" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                }
            }
            else -> {
                // Fallback: try clicking whatever text was spoken!
                if (clickNodeByText(text)) {
                    showBanner("KLIK OTOMATIS", "\"$rawText\"")
                } else {
                    showBanner("TIDAK DIKENALI", "\"$rawText\"")
                }
            }
        }
    }

    private fun clickCameraShutter(): Boolean {
        val root = rootInActiveWindow ?: return false
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val keywords = listOf(
            "shutter", "take photo", "ambil foto", "take picture",
            "capture", "record video", "start video", "stop video",
            "mulai merekam", "berhenti merekam", "rekam"
        )
        var best: AccessibilityNodeInfo? = null
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val id = node.viewIdResourceName?.lowercase(Locale.ROOT) ?: ""
            val cd = node.contentDescription?.toString()?.lowercase(Locale.ROOT) ?: ""
            val tx = node.text?.toString()?.lowercase(Locale.ROOT) ?: ""
            if (id.contains("shutter") || id.contains("take_photo") ||
                keywords.any { cd.contains(it) || tx.contains(it) }
            ) {
                best = node
                if (id.contains("shutter")) break
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        val match = best ?: return false
        var clickable: AccessibilityNodeInfo? = match
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val rect = Rect()
        match.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            performTap(rect.exactCenterX(), rect.exactCenterY())
            return true
        }
        return false
    }

    private fun clickNodeByText(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val q = query.lowercase(Locale.ROOT)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var bestNode: AccessibilityNodeInfo? = null

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val t = node.text?.toString()?.lowercase(Locale.ROOT) ?: ""
            val cd = node.contentDescription?.toString()?.lowercase(Locale.ROOT) ?: ""
            if ((t.isNotEmpty() && t.contains(q)) || (cd.isNotEmpty() && cd.contains(q))) {
                bestNode = node
                if (t == q || cd == q) break
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }

        val match = bestNode ?: return false
        var clickable: AccessibilityNodeInfo? = match
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val rect = Rect()
        match.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            cursorX = rect.exactCenterX().coerceIn(12f, screenWidth - 12f)
            cursorY = rect.exactCenterY().coerceIn(12f, screenHeight - 12f)
            cursorView.updateCursor(cursorX, cursorY)
            performTap(cursorX, cursorY)
            return true
        }
        return false
    }

    private fun typeTextIntoFocusedField(content: String): Boolean {
        val root = rootInActiveWindow ?: return false
        var target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (target == null || !target.isEditable) {
            // Find first editable EditText on screen
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                if (node.isEditable && node.isVisibleToUser) {
                    target = node
                    break
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            }
        }
        val editNode = target ?: return false
        val existing = editNode.text?.toString().orEmpty()
        val combined = if (existing.isBlank()) content else "$existing $content"
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, combined)
        }
        return editNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun launchAppByName(rawQuery: String): Boolean {
        val aliases = mapOf(
            "wa" to "whatsapp",
            "ig" to "instagram",
            "yt" to "youtube",
            "fb" to "facebook",
            "pengaturan" to "settings",
            "setelan" to "settings",
            "playstore" to "play store",
            "pesan" to "messages",
            "telepon" to "phone",
            "galeri" to "photos"
        )
        val q = aliases[rawQuery] ?: rawQuery
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)

        val match = apps.firstOrNull {
            val label = it.loadLabel(pm).toString().lowercase(Locale.ROOT)
            label == q
        } ?: apps.firstOrNull {
            val label = it.loadLabel(pm).toString().lowercase(Locale.ROOT)
            label.contains(q) || it.activityInfo.packageName.lowercase(Locale.ROOT).contains(q)
        } ?: return false

        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launch)
        return true
    }

    private fun showBanner(title: String, subtitle: String) {
        val accent = when {
            voiceController.isListening -> Color.parseColor("#FF5252")
            autoScrollController.currentMode != AutoScrollMode.OFF -> Color.parseColor("#FFD600")
            config.controlMode == ControlMode.HAND_GESTURE -> Color.parseColor("#FF9100")
            config.controlMode == ControlMode.CAMERA -> Color.parseColor("#00E676")
            config.controlMode == ControlMode.PAUSED -> Color.parseColor("#90A4AE")
            else -> Color.parseColor("#00E5FF")
        }
        cursorView.updateStatus(title, subtitle, accent, voiceController.isListening, subtle = false)
        mainHandler.removeCallbacks(resetHudRunnable)
        mainHandler.postDelayed(resetHudRunnable, 1500L)
    }

    private val resetHudRunnable = Runnable { refreshHud() }

    private fun refreshHud(listening: Boolean = voiceController.isListening) {
        val scrollTag = if (autoScrollController.currentMode != AutoScrollMode.OFF) " • AUTO" else ""
        val micTag = if (listening) " • MIC" else ""

        val inCameraApp = isCameraApp(currentForegroundPkg, "")
        val (title, accent, subtle) = when (config.controlMode) {
            ControlMode.GYRO -> Triple(
                if (inCameraApp) "GYRO CAM$micTag"
                else "GYRO$scrollTag$micTag",
                if (listening) Color.parseColor("#FF5252") else Color.parseColor("#00E5FF"),
                false
            )
            ControlMode.HAND_GESTURE -> Triple(
                "TANGAN$scrollTag$micTag",
                if (listening) Color.parseColor("#FF5252") else Color.parseColor("#FF9100"),
                false
            )
            ControlMode.CAMERA -> Triple(
                "WAJAH$scrollTag$micTag",
                if (listening) Color.parseColor("#FF5252") else Color.parseColor("#00E676"),
                false
            )
            ControlMode.PAUSED -> Triple(
                "VOL",
                Color.parseColor("#90A4AE"),
                true
            )
        }
        cursorView.updateStatus(title, "", accent, listening, subtle)
    }

    private fun vibrate(ms: Long) {
        runCatching {
            @Suppress("DEPRECATION")
            val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        }
    }

    private fun isCameraApp(pkg: String, cls: String): Boolean {
        val p = pkg.lowercase(Locale.ROOT)
        val c = cls.lowercase(Locale.ROOT)
        if (p == packageName) return false
        return p.contains("googlecamera") ||
            p.contains(".camera") ||
            p.contains("camscanner") ||
            p.contains("opencamera") ||
            c.contains("cameraactivity") ||
            c.contains("cameracapture") ||
            c.contains("qrscanner") ||
            c.contains("qris") ||
            c.contains("voipactivity") ||
            c.contains("videocall")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString().orEmpty()
        // Ignore system UI / IME windows so camera doesn't bounce
        if (pkg == "com.android.systemui" || pkg.contains("inputmethod")) return

        currentForegroundPkg = pkg
        if (isCameraApp(pkg, cls)) {
            if (config.controlMode == ControlMode.HAND_GESTURE || config.controlMode == ControlMode.CAMERA) {
                suspendCameraForExternalApp("Buka kamera")
            } else {
                refreshHud()
            }
        } else if (suspendedCameraMode != null) {
            mainHandler.removeCallbacks(resumeCameraRunnable)
            mainHandler.postDelayed(resumeCameraRunnable, 1000L)
        } else {
            refreshHud()
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        runCatching { unregisterReceiver(systemReceiver) }
        runCatching { cameraManager?.unregisterAvailabilityCallback(cameraAvailabilityCallback) }
        mainHandler.removeCallbacks(resumeCameraRunnable)
        gyroController.stop()
        autoScrollController.stop()
        voiceController.stopListening()
        CameraHeadService.stop(this)
        HandGestureService.stop(this)
        runCatching { windowManager.removeView(cursorView) }
        AirControlBridge.detachService()
        super.onDestroy()
    }

    companion object {
        const val ACTION_CMD = "com.herjati.aircontrol.ACTION_CMD"
    }
}
