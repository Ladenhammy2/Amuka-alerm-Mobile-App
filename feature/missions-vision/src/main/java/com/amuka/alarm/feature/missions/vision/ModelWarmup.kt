package com.amuka.alarm.feature.missions.vision

import android.graphics.Bitmap
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions

/**
 * ML Kit model warm-up (T-0707, REQ-105): run one inference per bundled model
 * at onboarding end so the first real mission doesn't pay interpreter init on
 * the ring path. Best-effort — failures log and move on.
 */
object ModelWarmup {

    suspend fun run() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val blank = InputImage.fromBitmap(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), 0)
        warm("face") {
            FaceDetection.getClient(
                FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                    .build(),
            ).process(blank)
        }
        warm("pose") {
            PoseDetection.getClient(
                PoseDetectorOptions.Builder()
                    .setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE)
                    .build(),
            ).process(blank)
        }
        warm("barcode") {
            BarcodeScanning.getClient(
                BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                    .build(),
            ).process(blank)
        }
    }

    private fun warm(name: String, task: () -> com.google.android.gms.tasks.Task<*>) {
        runCatching {
            Tasks.await(task())
            Log.d("ModelWarmup", "$name ready")
        }.onFailure { Log.w("ModelWarmup", "$name failed", it) }
    }
}
