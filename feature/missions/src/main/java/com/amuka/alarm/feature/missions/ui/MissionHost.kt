package com.amuka.alarm.feature.missions.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amuka.alarm.core.designsystem.components.SecondaryButton
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionRunner

/**
 * Routes MissionRunner.state to the right mission screen (T-0601 host).
 * onDone: chain completed — caller stops the ring. onEmergency: user bails.
 * "I can't do this now" (REQ-093 affordance) + emergency control stay visible
 * on every mission screen per GAP-22.
 *
 * [extraScreens] maps step types to screens living in modules this one can't
 * see (e.g. camera missions in :feature:missions-vision).
 */
@Composable
fun MissionHost(
    runner: MissionRunner,
    onDone: () -> Unit,
    onEmergency: () -> Unit,
    modifier: Modifier = Modifier,
    extraScreens: Map<String, @Composable (MissionContext, Modifier) -> Unit> = emptyMap(),
) {
    val state by runner.state.collectAsState()
    val ctx = runner.currentContext
    var confirmEmergency by remember { mutableStateOf(false) }

    if (confirmEmergency) {
        AlertDialog(
            onDismissRequest = { confirmEmergency = false },
            title = { Text("Emergency dismiss?") },
            text = { Text("This stops the alarm without finishing the routine. It's counted in your stats.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmergency = false
                    onEmergency()
                }) { Text("Dismiss alarm") }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmergency = false }) { Text("Keep going") }
            },
        )
    }

    Surface(modifier = modifier.fillMaxSize()) {
        when (val s = state) {
            is MissionRunner.State.AtStep -> {
                Column(Modifier.fillMaxSize()) {
                    LinearProgressIndicator(
                        progress = { (s.index + s.progress) / s.total },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .height(6.dp),
                    )
                    when (s.type) {
                        "math" -> ctx?.let { MathMissionScreen(it, Modifier.weight(1f)) }
                        "steps" -> ctx?.let { StepsMissionScreen(it, Modifier.weight(1f)) }
                        else -> {
                            val screen = extraScreens[s.type]
                            if (screen != null && ctx != null) {
                                screen(ctx, Modifier.weight(1f))
                            } else {
                                CenteredText("Mission: ${s.type}", Modifier.weight(1f))
                            }
                        }
                    }
                    BailBar(
                        onFallback = { runner.currentContext?.requestFallback() },
                        onEmergency = { confirmEmergency = true },
                    )
                }
            }
            is MissionRunner.State.Fallback -> {
                Column(Modifier.fillMaxSize()) {
                    CenteredText("Switching to backup task…", Modifier.weight(1f))
                    BailBar(
                        onFallback = { runner.currentContext?.requestFallback() },
                        onEmergency = { confirmEmergency = true },
                    )
                }
            }
            is MissionRunner.State.Failed -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Mission failed", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    "${s.type}: ${s.reason}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(32.dp))
                SecondaryButton("Emergency dismiss", onClick = { confirmEmergency = true })
            }
            MissionRunner.State.Done -> {
                LaunchedEffect(Unit) { onDone() }
                CenteredText("Done — waking up!")
            }
            MissionRunner.State.Idle -> CenteredText("Preparing missions…")
        }
    }
}

@Composable
private fun BailBar(onFallback: () -> Unit, onEmergency: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SecondaryButton(
            "I can't do this now",
            onClick = onFallback,
            modifier = Modifier.weight(1f),
        )
        SecondaryButton(
            "Emergency",
            onClick = onEmergency,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CenteredText(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, style = MaterialTheme.typography.headlineMedium)
    }
}
