package com.amuka.alarm.feature.missions.vision.qr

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
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * CameraX + ML Kit barcode bridge (T-0704): binds Preview + ImageAnalysis on
 * the BACK camera, emits every detected QR payload to [scans]. The UI calls
 * [bind] when its PreviewView is ready; the mission consumes [scans] — they
 * never see each other directly.
 */
class QrCameraController(private val context: Context) : QrScanSource {

    private val _scans = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override fun scans(): Flow<String> = _scans

    private var provider: ProcessCameraProvider? = null
    private var scanner: BarcodeScanner? = null
    private var active = false
    private var bindAttempts = 0
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analyzerExecutor = Executors.newSingleThreadExecutor()

    /** True once the first frame scans without throwing — UI shows "preparing" until then. */
    val scanReady = MutableStateFlow(false)
    /** Last failure class while scanning — null when healthy. */
    val scanError = MutableStateFlow<String?>(null)

    val cameraPresent: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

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
                        // Client is created lazily per frame: thin artifacts throw
                        // MlKitException until the model module is downloaded, so
                        // every frame retries until scanning starts working.
                        val s = scanner ?: runCatching {
                            BarcodeScanning.getClient(
                                com.google.mlkit.vision.barcode.BarcodeScannerOptions.Builder()
                                    .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                                    .build(),
                            ).also { scanner = it }
                        }.onFailure {
                            Log.w(TAG, "scanner not ready: ${it.message}")
                            scanError.value = "scanner: ${it.javaClass.simpleName}"
                        }.getOrNull()
                        if (s == null) {
                            proxy.close()
                            return@setAnalyzer
                        }
                        runCatching {
                            s.process(
                                InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees),
                            ).addOnSuccessListener { barcodes ->
                                scanReady.value = true
                                scanError.value = null
                                barcodes.forEach { it.rawValue?.let(_scans::tryEmit) }
                            }.addOnCompleteListener { proxy.close() }
                        }.onFailure {
                            Log.w(TAG, "scan failed: ${it.message}")
                            scanError.value = "scan: ${it.javaClass.simpleName}"
                            proxy.close()
                        }
                    }

                    val preview = Preview.Builder().build()
                        .also { it.surfaceProvider = surfaceProvider }
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis,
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
        scanner?.close()
        scanner = null
    }

    private companion object {
        const val TAG = "QrCameraController"
        const val MAX_BIND_ATTEMPTS = 3
        const val BIND_RETRY_MS = 700L
    }
}
