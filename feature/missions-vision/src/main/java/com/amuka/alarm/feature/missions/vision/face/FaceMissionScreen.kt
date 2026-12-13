package com.amuka.alarm.feature.missions.vision.face

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ComponentActivity
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.vision.R

/**
 * Mission screen for the face step (T-0705): camera preview + checklist
 * rows per challenge + low-light helper (REQ-055: banner, white fill
 * around preview, screen-brighten while [FaceUiState.tooDark]).
 */
@Composable
fun FaceMissionScreen(
    ctx: MissionContext,
    controller: FaceCameraController,
    modifier: Modifier = Modifier,
) {
    val ui by ctx.uiState.collectAsState()
    val state = ui as? FaceUiState
    val owner = LocalLifecycleOwner.current
    val activity = LocalContext.current as? ComponentActivity

    var granted by remember { mutableStateOf(controller.permissionGranted) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted = controller.permissionGranted }
    val scanReady by controller.scanReady.collectAsState()
    val scanError by controller.scanError.collectAsState()

    // Low-light helper (REQ-055): max screen brightness while too dark,
    // restore when it clears or we leave.
    DisposableEffect(state?.tooDark) {
        val window = activity?.window ?: return@DisposableEffect onDispose { }
        val prev = window.attributes.screenBrightness
        if (state?.tooDark == true) {
            window.attributes = window.attributes.apply { screenBrightness = 1f }
        }
        onDispose {
            window.attributes = window.attributes.apply { screenBrightness = prev }
        }
    }
    DisposableEffect(Unit) {
        onDispose { controller.unbind() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.face_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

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
            } else {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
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
            // Dashed oval face frame (mock: "put your face here").
            androidx.compose.foundation.Canvas(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(220.dp, 290.dp),
            ) {
                drawOval(
                    color = Color(0xFFF5A623),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 3.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                            floatArrayOf(20f, 14f),
                        ),
                    ),
                )
            }
            // White fill border — adds light on the face in dim rooms (REQ-055).
            if (state?.tooDark == true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .border(24.dp, Color.White, RoundedCornerShape(8.dp)),
                )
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

        if (state?.tooDark == true) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(R.string.face_too_dark),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        state?.challenges?.forEachIndexed { i, challenge ->
            ChallengeRow(
                label = stringResource(challenge.labelRes),
                status = when {
                    i < state.currentIndex -> ChallengeStatus.DONE
                    i == state.currentIndex -> if (state.streak > 0) {
                        ChallengeStatus.PROGRESS
                    } else ChallengeStatus.CURRENT
                    else -> ChallengeStatus.PENDING
                },
            )
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.face_hold),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private enum class ChallengeStatus { DONE, CURRENT, PROGRESS, PENDING }

@Composable
private fun ChallengeRow(label: String, status: ChallengeStatus) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                when (status) {
                    ChallengeStatus.DONE, ChallengeStatus.PROGRESS ->
                        MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            when (status) {
                ChallengeStatus.DONE -> "✓"
                ChallengeStatus.PROGRESS -> "…"
                else -> "○"
            },
        )
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
