package com.amuka.alarm.feature.missions.vision.face

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * CameraX + ML Kit face bridge (T-0705): binds Preview + ImageAnalysis on
 * the FRONT camera, emits per-frame face features to [frames]. Detector
 * runs PERFORMANCE_MODE_FAST + CLASSIFICATION_MODE_ALL (needed for the
 * smile/eye-open probabilities and head euler angles — REQ-050).
 */
class FaceCameraController(private val context: Context) : FaceScanSource {

    private val _frames = MutableSharedFlow<FaceFrame>(extraBufferCapacity = 8)
    override fun frames(): Flow<FaceFrame> = _frames

    private var provider: ProcessCameraProvider? = null
    private var detector: FaceDetector? = null
    private var active = false
    private var bindAttempts = 0
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analyzerExecutor = Executors.newSingleThreadExecutor()

    /** True once the first frame scans without throwing — UI shows "preparing" until then. */
    val scanReady = MutableStateFlow(false)
    /** Last failure class while scanning — null when healthy. */
    val scanError = MutableStateFlow<String?>(null)

    val cameraPresent: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)

    val permissionGranted: Boolean
        get() = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED

    fun bind(owner: LifecycleOwner, surfaceProvider: Preview.SurfaceProvider) {
        if (!permissionGranted) {
            Log.w(TAG, "bind skipped — camera permission not granted")
            return
        }
        active = true
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                runCatching {
                    val provider = future.get()
                    this.provider = provider

                    // Preview + analysis bind FIRST — the feed must appear even
                    // while Play Services is still delivering the thin model.
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(analyzerExecutor) { proxy ->
                        // proxy.image can throw (frame raced a close) — an
                        // uncaught throw here kills the analyzer permanently,
                        // so every access is guarded.
                        val media = runCatching { proxy.image }.getOrNull()
                        if (media == null) {
                            proxy.close()
                            return@setAnalyzer
                        }
                        val d = detector ?: runCatching {
                            FaceDetection.getClient(
                                FaceDetectorOptions.Builder()
                                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                                    .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                                    .build(),
                            ).also { detector = it }
                        }.onFailure {
                            Log.w(TAG, "face detector not ready: ${it.message}")
                            scanError.value = "detector: ${it.javaClass.simpleName}"
                        }.getOrNull()
                        if (d == null) {
                            proxy.close()
                            return@setAnalyzer
                        }
                        val luma = sampleLuminance(media.planes[0].buffer)
                        val rotation = proxy.imageInfo.rotationDegrees
                        runCatching {
                            d.process(InputImage.fromMediaImage(media, rotation))
                                .addOnSuccessListener { faces ->
                            scanReady.value = true
                            scanError.value = null
                            val face = faces.firstOrNull()
                            _frames.tryEmit(
                                FaceFrame(
                                    detected = face != null,
                                    eulerY = face?.headEulerAngleY ?: 0f,
                                    leftEyeOpen = face?.leftEyeOpenProbability ?: 0f,
                                    rightEyeOpen = face?.rightEyeOpenProbability ?: 0f,
                                    smiling = face?.smilingProbability ?: 0f,
                                    luminance = luma,
                                    timestampMs = System.currentTimeMillis(),
                                ),
                            )
                                }
                                .addOnCompleteListener { proxy.close() }
                        }.onFailure {
                            Log.w(TAG, "face scan failed: ${it.message}")
                            scanError.value = "scan: ${it.javaClass.simpleName}"
                            proxy.close()
                        }
                    }

                    val preview = Preview.Builder().build()
                        .also { it.surfaceProvider = surfaceProvider }
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis,
                    )
                    bindAttempts = 0
                }.onFailure {
                    Log.e(TAG, "camera bind failed", it)
                    if (active && bindAttempts < MAX_BIND_ATTEMPTS) {
                        bindAttempts++
                        mainHandler.postDelayed(
                            { bind(owner, surfaceProvider) },
                            BIND_RETRY_MS,
                        )
                    }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun unbind() {
        active = false
        bindAttempts = 0
        scanReady.value = false
        scanError.value = null
        mainHandler.removeCallbacksAndMessages(null)
        provider?.unbindAll()
        provider = null
        detector?.close()
        detector = null
    }

    private companion object {
        const val TAG = "FaceCameraController"
        const val MAX_BIND_ATTEMPTS = 3
        const val BIND_RETRY_MS = 700L
    }
}

/** Cheap mean of the Y plane — samples every 16th byte, good enough for a dark/bright call. */
private fun sampleLuminance(buffer: ByteBuffer): Int {
    val dup = buffer.duplicate()
    var sum = 0L
    var count = 0
    while (dup.remaining() > 0) {
        sum += dup.get().toInt() and 0xFF
        count++
        val skip = minOf(15, dup.remaining())
        dup.position(dup.position() + skip)
    }
    return if (count == 0) 255 else (sum / count).toInt()
}
