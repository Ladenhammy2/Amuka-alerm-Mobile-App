package com.amuka.alarm.feature.missions.vision.qr

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.vision.R

/**
 * Mission screen for the QR step (T-0704): camera preview with a reticle
 * overlay + wrong-code feedback. The controller binds/unbinds with the
 * preview lifecycle; the mission itself just consumes payloads.
 */
@Composable
fun QrMissionScreen(
    ctx: MissionContext,
    controller: QrCameraController,
    modifier: Modifier = Modifier,
) {
    val ui by ctx.uiState.collectAsState()
    val state = ui as? QrUiState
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
            stringResource(R.string.qr_scan_lead),
            style = MaterialTheme.typography.headlineMedium,
        )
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
                Box(
                    modifier = Modifier
                        .size(220.dp)
                        .border(3.dp, Color.White, RoundedCornerShape(16.dp)),
                )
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
        Spacer(Modifier.height(16.dp))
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
        ctx.params.str("spot", "").takeIf { it.isNotBlank() }?.let {
            Text(
                stringResource(R.string.qr_registered_spot, it),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        when {
            state?.matchedLabel != null -> Text(
                stringResource(R.string.qr_matched, state.matchedLabel),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            state?.wrongCode == true -> Text(
                stringResource(R.string.qr_wrong),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
            else -> Text(
                stringResource(R.string.qr_point),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
