package com.amuka.alarm.feature.missions.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.R
import com.amuka.alarm.feature.missions.steps.StepsUiState

/** Steps mission screen: progress ring + live count. Mission self-completes. */
@Composable
fun StepsMissionScreen(ctx: MissionContext, modifier: Modifier = Modifier) {
    val progress by ctx.progress.collectAsState()
    val ui by ctx.uiState.collectAsState()
    val state = ui as? StepsUiState

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.steps_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(32.dp))
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(180.dp),
                strokeWidth = 10.dp,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${state?.walked ?: 0}",
                    style = MaterialTheme.typography.displayMedium,
                )
                Text(
                    stringResource(R.string.steps_of, state?.target?.toString() ?: "…"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(32.dp))
        Text(
            stringResource(R.string.steps_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
