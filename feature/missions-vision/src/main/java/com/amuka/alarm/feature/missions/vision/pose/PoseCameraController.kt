package com.amuka.alarm.feature.missions.vision.pose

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
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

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

                    // Preview + analysis bind FIRST so the feed shows immediately;
                    // the detector is created lazily per frame below.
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
                            PoseDetection.getClient(
                                PoseDetectorOptions.Builder()
                                    .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
                                    .build(),
                            ).also { detector = it }
                        }.onFailure {
                            Log.w(TAG, "pose detector not ready: ${it.message}")
                            scanError.value = "detector: ${it.javaClass.simpleName}"
                        }.getOrNull()
                        if (d == null) {
                            proxy.close()
                            return@setAnalyzer
                        }
                        val w = media.width.toFloat()
                        val h = media.height.toFloat()
                        runCatching {
                            d.process(
                                InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees),
                            ).addOnSuccessListener { pose ->
                        scanReady.value = true
                        scanError.value = null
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
                        }.onFailure {
                            Log.w(TAG, "pose scan failed: ${it.message}")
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
        const val TAG = "PoseCameraController"
        const val MAX_BIND_ATTEMPTS = 3
        const val BIND_RETRY_MS = 700L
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
