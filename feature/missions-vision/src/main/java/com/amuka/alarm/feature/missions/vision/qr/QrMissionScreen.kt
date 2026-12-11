package com.amuka.alarm.feature.missions.vision.qr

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amuka.alarm.feature.missions.MissionContext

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
            "Scan your registered QR spot",
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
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
        }
        Spacer(Modifier.height(16.dp))
        when {
            state?.matchedLabel != null -> Text(
                "Matched: ${state.matchedLabel}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            state?.wrongCode == true -> Text(
                "That's not the registered code — try your QR spot",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
            else -> Text(
                "Point the camera at the QR code you registered",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
