package com.amuka.alarm.feature.missions.vision.face

import android.content.Context
import android.content.pm.PackageManager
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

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

    val cameraPresent: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)

    val permissionGranted: Boolean
        get() = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED

    fun bind(owner: LifecycleOwner, surfaceProvider: Preview.SurfaceProvider) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                val provider = future.get()
                this.provider = provider
                val detector = FaceDetection.getClient(
                    FaceDetectorOptions.Builder()
                        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                        .build(),
                )
                this.detector = detector

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(ContextCompat.getMainExecutor(context)) { proxy ->
                    val media = proxy.image
                    if (media == null) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    val luma = sampleLuminance(media.planes[0].buffer)
                    val rotation = proxy.imageInfo.rotationDegrees
                    detector.process(InputImage.fromMediaImage(media, rotation))
                        .addOnSuccessListener { faces ->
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
                }

                val preview = Preview.Builder().build()
                    .also { it.surfaceProvider = surfaceProvider }
                provider.unbindAll()
                provider.bindToLifecycle(
                    owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis,
                )
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun unbind() {
        provider?.unbindAll()
        provider = null
        detector?.close()
        detector = null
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
