package com.amuka.alarm.feature.missions.vision.pose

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
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * CameraX + ML Kit pose bridge (T-0706): binds Preview + ImageAnalysis on
 * the FRONT camera (user props the phone up and steps back), emits per-frame
 * tracked landmarks to [poses]. STREAM mode keeps latency low for the
 * energy meter. Bundled model — beta artifact, already isolated to this
 * module per the architecture rule.
 */
class PoseCameraController(private val context: Context) : PoseScanSource {

    private val _poses = MutableSharedFlow<PoseFrame>(extraBufferCapacity = 8)
    override fun poses(): Flow<PoseFrame> = _poses

    private var provider: ProcessCameraProvider? = null
    private var detector: PoseDetector? = null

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
                val detector = PoseDetection.getClient(
                    PoseDetectorOptions.Builder()
                        .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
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
                    val w = media.width.toFloat()
                    val h = media.height.toFloat()
                    detector.process(
                        InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees),
                    ).addOnSuccessListener { pose ->
                        val marks = mutableMapOf<String, PosePoint>()
                        JOINT_MAP.forEach { (key, type) ->
                            pose.getPoseLandmark(type)?.let { lm ->
                                marks[key] = PosePoint(
                                    x = lm.position.x / w,
                                    y = lm.position.y / h,
                                    likelihood = lm.inFrameLikelihood,
                                )
                            }
                        }
                        _poses.tryEmit(
                            PoseFrame(System.currentTimeMillis(), marks),
                        )
                    }.addOnCompleteListener { proxy.close() }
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

    private companion object {
        val JOINT_MAP: Map<String, Int> = mapOf(
            PoseJoints.LEFT_SHOULDER to PoseLandmark.LEFT_SHOULDER,
            PoseJoints.RIGHT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
            PoseJoints.LEFT_ELBOW to PoseLandmark.LEFT_ELBOW,
            PoseJoints.RIGHT_ELBOW to PoseLandmark.RIGHT_ELBOW,
            PoseJoints.LEFT_WRIST to PoseLandmark.LEFT_WRIST,
            PoseJoints.RIGHT_WRIST to PoseLandmark.RIGHT_WRIST,
            PoseJoints.LEFT_HIP to PoseLandmark.LEFT_HIP,
            PoseJoints.RIGHT_HIP to PoseLandmark.RIGHT_HIP,
            PoseJoints.LEFT_KNEE to PoseLandmark.LEFT_KNEE,
            PoseJoints.RIGHT_KNEE to PoseLandmark.RIGHT_KNEE,
            PoseJoints.LEFT_ANKLE to PoseLandmark.LEFT_ANKLE,
            PoseJoints.RIGHT_ANKLE to PoseLandmark.RIGHT_ANKLE,
        )
    }
}
