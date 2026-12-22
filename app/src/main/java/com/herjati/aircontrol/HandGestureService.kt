package com.herjati.aircontrol

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.hypot

enum class AirHandGesture {
    SWIPE_RIGHT,
    SWIPE_LEFT,
    SWIPE_UP,
    SWIPE_DOWN,
    PINCH_CLICK
}

class HandGestureService : LifecycleService() {

    private data class HandSample(val tMs: Long, val x: Float, val y: Float)

    private lateinit var config: ControlConfig
    private lateinit var cameraExecutor: ExecutorService
    private var handLandmarker: HandLandmarker? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private val isProcessing = AtomicBoolean(false)

    private val trajectory = ArrayDeque<HandSample>()
    private var cooldownUntilMs = 0L
    private var pinchStartMs = 0L
    private var lastFrameMs = 0L

    override fun onCreate() {
        super.onCreate()
        config = ControlConfig(this)
        cameraExecutor = Executors.newSingleThreadExecutor()

        startForegroundNotification()
        initHandLandmarker()
        startCameraAnalysis()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "air_control_hand"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Pixel3 AirControl Gesture Tangan",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notif: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Pixel3 AirControl — Gesture Tangan Aktif")
            .setContentText("Lambaikan tangan Atas/Bawah/Kiri/Kanan atau Pinch untuk klik")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun initHandLandmarker() {
        runCatching {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("hand_landmarker.task")
                .build()
            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(1)
                .setMinHandDetectionConfidence(0.55f)
                .setMinHandPresenceConfidence(0.50f)
                .setMinTrackingConfidence(0.50f)
                .setResultListener { result, _ ->
                    isProcessing.set(false)
                    handleResult(result)
                }
                .setErrorListener { err ->
                    isProcessing.set(false)
                    AirControlBridge.getService()?.onCameraError(err.message ?: "HandLandmarker error")
                }
                .build()
            handLandmarker = HandLandmarker.createFromOptions(this, options)
        }.onFailure { err ->
            AirControlBridge.getService()?.onCameraError(err.message ?: "Gagal load model tangan")
            stopSelf()
        }
    }

    private fun startCameraAnalysis() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            runCatching {
                val provider = future.get()
                cameraProvider = provider
                provider.unbindAll()

                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(320, 240),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    processImageProxy(imageProxy)
                }

                val camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                camera.cameraInfo.cameraState.observe(this) { state ->
                    val err = state.error
                    if (err != null) {
                        AirControlBridge.getService()?.suspendCameraForExternalApp("Kamera dipakai app lain")
                        stopSelf()
                    }
                }
            }.onFailure { err ->
                AirControlBridge.getService()?.onCameraError(err.message ?: "Kamera gagal dibuka")
                stopSelf()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun processImageProxy(imageProxy: ImageProxy) {
        val landmarker = handLandmarker
        val now = SystemClock.uptimeMillis()
        // Cap inference at ~16 FPS for smooth tracking & lower heat on Pixel 3
        if (landmarker == null || now - lastFrameMs < 60L || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        lastFrameMs = now

        try {
            val rawBitmap = imageProxy.toBitmap()
            val rot = imageProxy.imageInfo.rotationDegrees.toFloat()
            val matrix = Matrix().apply {
                postRotate(rot)
                // Mirror horizontally so moving your real hand right -> x increases
                postScale(-1f, 1f, rawBitmap.width / 2f, rawBitmap.height / 2f)
            }
            val uprightBitmap = Bitmap.createBitmap(
                rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, false
            )
            if (uprightBitmap != rawBitmap) {
                rawBitmap.recycle()
            }
            val mpImage = BitmapImageBuilder(uprightBitmap).build()
            landmarker.detectAsync(mpImage, now)
        } catch (e: Exception) {
            isProcessing.set(false)
        } finally {
            imageProxy.close()
        }
    }

    private fun handleResult(result: HandLandmarkerResult) {
        val now = SystemClock.uptimeMillis()
        val hands = result.landmarks()
        if (hands.isEmpty()) {
            // Reset if hand left camera view for >300ms
            if (trajectory.isNotEmpty() && now - trajectory.last().tMs > 300L) {
                trajectory.clear()
            }
            pinchStartMs = 0L
            return
        }

        val lm = hands[0]
        if (lm.size < 21) return

        // Stable palm center = average of wrist (0), index MCP (5), middle MCP (9), pinky MCP (17)
        val palmX = (lm[0].x() + lm[5].x() + lm[9].x() + lm[17].x()) / 4f
        val palmY = (lm[0].y() + lm[5].y() + lm[9].y() + lm[17].y()) / 4f

        if (now < cooldownUntilMs) {
            trajectory.clear()
            pinchStartMs = 0L
            return
        }

        trajectory.addLast(HandSample(now, palmX, palmY))
        while (trajectory.isNotEmpty() && now - trajectory.first().tMs > 380L) {
            trajectory.removeFirst()
        }

        // Check 4-way swipe over sliding window (at least 100ms elapsed)
        val oldest = trajectory.firstOrNull()
        if (oldest != null && now - oldest.tMs >= 100L) {
            val dx = palmX - oldest.x
            val dy = palmY - oldest.y
            // Lower threshold = more sensitive; sensitivity 1.0 -> 0.21f
            val threshold = (0.24f / config.handSwipeSensitivity).coerceIn(0.11f, 0.34f)

            if (abs(dx) >= threshold && abs(dx) > abs(dy) * 1.45f) {
                val gesture = if (dx > 0f) AirHandGesture.SWIPE_RIGHT else AirHandGesture.SWIPE_LEFT
                fireGesture(gesture, now, cooldownMs = 800L)
                return
            }
            if (abs(dy) >= threshold && abs(dy) > abs(dx) * 1.45f) {
                val gesture = if (dy < 0f) AirHandGesture.SWIPE_UP else AirHandGesture.SWIPE_DOWN
                fireGesture(gesture, now, cooldownMs = 800L)
                return
            }
        }

        // Check Pinch Click (thumb tip #4 + index tip #8 close together while hand steady)
        if (config.handPinchClickEnabled) {
            val pinchDist = hypot((lm[4].x() - lm[8].x()).toDouble(), (lm[4].y() - lm[8].y()).toDouble()).toFloat()
            val steady = oldest == null || (abs(palmX - oldest.x) < 0.09f && abs(palmY - oldest.y) < 0.09f)
            if (steady && pinchDist < 0.055f) {
                if (pinchStartMs == 0L) pinchStartMs = now
                if (now - pinchStartMs >= 190L) {
                    fireGesture(AirHandGesture.PINCH_CLICK, now, cooldownMs = 950L)
                }
            } else {
                pinchStartMs = 0L
            }
        }
    }

    private fun fireGesture(gesture: AirHandGesture, now: Long, cooldownMs: Long) {
        cooldownUntilMs = now + cooldownMs
        trajectory.clear()
        pinchStartMs = 0L
        AirControlBridge.getService()?.performHandAirGesture(gesture)
    }

    override fun onDestroy() {
        runCatching { cameraProvider?.unbindAll() }
        runCatching { handLandmarker?.close() }
        handLandmarker = null
        cameraExecutor.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val NOTIF_ID = 2027

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, HandGestureService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, HandGestureService::class.java))
        }
    }
}
