package com.amuka.alarm.feature.missions.vision.pose

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.vision.R

/**
 * Mission screen for the dance step (T-0706): camera preview + skeleton
 * overlay, energy meter (floor = ENERGY_MIN), accumulated active-time
 * progress, and the NEED_FULL_BODY "step back" prompt (REQ-061).
 */
@Composable
fun DanceMissionScreen(
    ctx: MissionContext,
    controller: PoseCameraController,
    modifier: Modifier = Modifier,
    seated: Boolean = false,
) {
    val ui by ctx.uiState.collectAsState()
    val state = ui as? DanceUiState
    val owner = LocalLifecycleOwner.current

    var granted by remember { mutableStateOf(controller.permissionGranted) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted = controller.permissionGranted }
    val scanReady by controller.scanReady.collectAsState()
    val scanError by controller.scanError.collectAsState()

    DisposableEffect(Unit) {
        onDispose { controller.unbind() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(if (seated) R.string.seated_title else R.string.dance_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (granted) {
                AndroidView(
                    factory = { context ->
                        PreviewView(context).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            controller.bind(owner, surfaceProvider)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                state?.landmarks?.let { SkeletonOverlay(it, Modifier.fillMaxSize()) }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.camera_needed),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    }) { Text(stringResource(R.string.grant_camera)) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (granted && !scanReady) {
            Text(
                scanError?.let { stringResource(R.string.detector_error, it) }
                    ?: stringResource(R.string.detector_preparing),
                style = MaterialTheme.typography.bodySmall,
                color = if (scanError != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.height(8.dp))
        }

        if (state?.needFullBody == true) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(R.string.dance_step_back),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        Text(
            stringResource(R.string.dance_energy),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinearProgressIndicator(
            progress = {
                ((state?.energy ?: 0f) / (state?.energyMin ?: 1f)).coerceIn(0f, 1f)
            },
            modifier = Modifier.fillMaxWidth().height(8.dp),
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(
                stringResource(if (seated) R.string.dance_arms else R.string.dance_arms_legs),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(
                    R.string.dance_progress,
                    (state?.activeMs ?: 0) / 1000,
                    (state?.needMs ?: 0) / 1000,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private val SKELETON_EDGES = listOf(
    PoseJoints.LEFT_SHOULDER to PoseJoints.RIGHT_SHOULDER,
    PoseJoints.LEFT_SHOULDER to PoseJoints.LEFT_ELBOW,
    PoseJoints.RIGHT_SHOULDER to PoseJoints.RIGHT_ELBOW,
    PoseJoints.LEFT_ELBOW to PoseJoints.LEFT_WRIST,
    PoseJoints.RIGHT_ELBOW to PoseJoints.RIGHT_WRIST,
    PoseJoints.LEFT_SHOULDER to PoseJoints.LEFT_HIP,
    PoseJoints.RIGHT_SHOULDER to PoseJoints.RIGHT_HIP,
    PoseJoints.LEFT_HIP to PoseJoints.RIGHT_HIP,
    PoseJoints.LEFT_HIP to PoseJoints.LEFT_KNEE,
    PoseJoints.RIGHT_HIP to PoseJoints.RIGHT_KNEE,
    PoseJoints.LEFT_KNEE to PoseJoints.LEFT_ANKLE,
    PoseJoints.RIGHT_KNEE to PoseJoints.RIGHT_ANKLE,
)

/** Wire-frame overlay over the preview — landmarks arrive normalized 0..1. */
@Composable
private fun SkeletonOverlay(landmarks: Map<String, PosePoint>, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        SKELETON_EDGES.forEach { (a, b) ->
            val pa = landmarks[a]
            val pb = landmarks[b]
            if (pa != null && pb != null &&
                pa.likelihood > 0.3f && pb.likelihood > 0.3f
            ) {
                drawLine(
                    color = Color(0xFF4CAF50),
                    start = Offset(pa.x * w, pa.y * h),
                    end = Offset(pb.x * w, pb.y * h),
                    strokeWidth = 6f,
                )
            }
        }
    }
}
