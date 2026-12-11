package com.amuka.alarm.feature.missions.vision.qr

import android.content.Context
import android.content.pm.PackageManager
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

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

    val cameraPresent: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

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
                val scanner = BarcodeScanning.getClient(
                    com.google.mlkit.vision.barcode.BarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                        .build(),
                )
                this.scanner = scanner

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(ContextCompat.getMainExecutor(context)) { proxy ->
                    val media = proxy.image
                    if (media == null) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    scanner.process(
                        InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees),
                    ).addOnSuccessListener { barcodes ->
                        barcodes.forEach { it.rawValue?.let(_scans::tryEmit) }
                    }.addOnCompleteListener { proxy.close() }
                }

                val preview = Preview.Builder().build()
                    .also { it.surfaceProvider = surfaceProvider }
                provider.unbindAll()
                provider.bindToLifecycle(
                    owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis,
                )
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun unbind() {
        provider?.unbindAll()
        provider = null
        scanner?.close()
        scanner = null
    }
}
