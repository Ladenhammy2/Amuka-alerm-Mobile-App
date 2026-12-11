package com.amuka.alarm.feature.missions.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.amuka.alarm.feature.missions.MissionRunner
import com.amuka.alarm.core.designsystem.components.SecondaryButton

/**
 * Routes MissionRunner.state to the right mission screen (T-0601 host).
 * onDone: chain completed — caller stops the ring. onEmergency: user bails.
 */
@Composable
fun MissionHost(
    runner: MissionRunner,
    onDone: () -> Unit,
    onEmergency: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by runner.state.collectAsState()
    val ctx = runner.currentContext

    Surface(modifier = modifier.fillMaxSize()) {
        when (val s = state) {
            is MissionRunner.State.AtStep -> {
                Column(Modifier.fillMaxSize()) {
                    LinearProgressIndicator(
                        progress = { (s.index + s.progress) / s.total },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                            .height(6.dp),
                    )
                    when (s.type) {
                        "math" -> ctx?.let { MathMissionScreen(it, Modifier.weight(1f)) }
                        "steps" -> ctx?.let { StepsMissionScreen(it, Modifier.weight(1f)) }
                        else -> CenteredText("Mission: ${s.type}", Modifier.weight(1f))
                    }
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
                SecondaryButton("Emergency dismiss", onClick = onEmergency)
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
