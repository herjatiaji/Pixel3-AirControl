package com.herjati.aircontrol

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs

class CameraHeadService : LifecycleService() {

    private lateinit var config: ControlConfig
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var faceDetector: FaceDetector
    private var cameraProvider: ProcessCameraProvider? = null

    private var neutralYaw = 0f
    private var neutralPitch = 0f
    private var calibrationSamples = 0
    private var calibrated = false

    private var smileStartMs = 0L
    private var blinkStartMs = 0L
    private var lastTriggerMs = 0L

    override fun onCreate() {
        super.onCreate()
        config = ControlConfig(this)
        cameraExecutor = Executors.newSingleThreadExecutor()

        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.2f)
            .build()
        faceDetector = FaceDetection.getClient(options)

        startForegroundNotification()
        startCameraAnalysis()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_RECALIBRATE) {
            calibrated = false
            calibrationSamples = 0
            neutralYaw = 0f
            neutralPitch = 0f
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "air_control_camera"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Pixel3 AirControl Kamera",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
        val notif: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Pixel3 AirControl — Mode Kamera Aktif")
            .setContentText("Gerakkan kepala untuk kursor, senyum/kedip lama untuk klik")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        } else {
            startForeground(NOTIF_ID, notif)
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

    @OptIn(ExperimentalGetImage::class)
    private fun processImageProxy(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        faceDetector.process(inputImage)
            .addOnSuccessListener { faces ->
                val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                if (face != null) {
                    handleFace(face)
                } else {
                    smileStartMs = 0L
                    blinkStartMs = 0L
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun handleFace(face: Face) {
        val yaw = face.headEulerAngleY   // Left/Right head turn (degrees)
        val pitch = face.headEulerAngleX // Up/Down head nod (degrees)

        if (!calibrated) {
            neutralYaw += yaw
            neutralPitch += pitch
            calibrationSamples++
            if (calibrationSamples >= 8) {
                neutralYaw /= calibrationSamples
                neutralPitch /= calibrationSamples
                calibrated = true
            }
            return
        }

        val relYaw = yaw - neutralYaw
        val relPitch = pitch - neutralPitch

        val yawDeadzone = 4.5f
        val pitchDeadzone = 4.0f

        val effYaw = if (abs(relYaw) < yawDeadzone) 0f else (relYaw - kotlin.math.sign(relYaw) * yawDeadzone)
        val effPitch = if (abs(relPitch) < pitchDeadzone) 0f else (relPitch - kotlin.math.sign(relPitch) * pitchDeadzone)

        if (effYaw != 0f || effPitch != 0f) {
            val gain = 2.6f * config.cameraSensitivity
            // Front camera mirror: turning head right gives negative yaw on ML Kit front cam
            val dx = -effYaw * gain
            val dy = -effPitch * gain * 1.15f
            AirControlBridge.getService()?.moveCursorBy(dx, dy)
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastTriggerMs < 1100L) return

        // Trigger 1: Big smile held >= 260ms -> Tap
        val smileProb = face.smilingProbability ?: -1f
        if (config.cameraSmileClickEnabled && smileProb > 0.78f) {
            if (smileStartMs == 0L) smileStartMs = now
            if (now - smileStartMs >= 260L) {
                lastTriggerMs = now
                smileStartMs = 0L
                AirControlBridge.getService()?.performCameraTriggerTap("Senyum → Klik")
                return
            }
        } else {
            smileStartMs = 0L
        }

        // Trigger 2: Deliberate long blink (both eyes closed >= 450ms) -> Tap
        val leftEye = face.leftEyeOpenProbability ?: -1f
        val rightEye = face.rightEyeOpenProbability ?: -1f
        if (config.cameraBlinkClickEnabled && leftEye in 0f..0.25f && rightEye in 0f..0.25f) {
            if (blinkStartMs == 0L) blinkStartMs = now
            if (now - blinkStartMs >= 450L) {
                lastTriggerMs = now
                blinkStartMs = 0L
                AirControlBridge.getService()?.performCameraTriggerTap("Kedip Lama → Klik")
            }
        } else {
            blinkStartMs = 0L
        }
    }

    override fun onDestroy() {
        runCatching { cameraProvider?.unbindAll() }
        runCatching { faceDetector.close() }
        cameraExecutor.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val NOTIF_ID = 2026
        const val ACTION_RECALIBRATE = "com.herjati.aircontrol.RECALIBRATE_CAMERA"

        fun start(context: Context) {
            val intent = Intent(context, CameraHeadService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun recalibrate(context: Context) {
            val intent = Intent(context, CameraHeadService::class.java).apply {
                action = ACTION_RECALIBRATE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CameraHeadService::class.java))
        }
    }
}
