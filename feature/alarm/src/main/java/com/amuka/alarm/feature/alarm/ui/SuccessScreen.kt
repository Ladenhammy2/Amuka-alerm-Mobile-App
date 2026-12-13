package com.amuka.alarm.feature.alarm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amuka.alarm.core.common.Streaks
import com.amuka.alarm.feature.alarm.R
import com.amuka.alarm.core.data.local.AlarmEventEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.designsystem.components.PrimaryButton
import java.time.ZoneId

/**
 * Post-routine success screen (T-0207): outcome, duration, streak with
 * 7-dot week view per D-05 semantics. "Start my day" ends the ring.
 */
@Composable
fun SuccessScreen(
    db: AmukaDatabase,
    alarmId: Long,
    onDone: () -> Unit,
) {
    var event by remember { mutableStateOf<AlarmEventEntity?>(null) }
    var streak by remember { mutableIntStateOf(0) }
    var dots by remember { mutableStateOf(List(7) { false }) }

    LaunchedEffect(alarmId) {
        val dao = db.alarmEventDao()
        event = dao.latestFor(alarmId)
        val zone = ZoneId.systemDefault()
        val byDay = Streaks.outcomesByDay(
            dao.recent(400).map { it.firedAt to it.outcome },
            zone,
        )
        val today = java.time.LocalDate.now(zone)
        streak = Streaks.compute(byDay, today)
        dots = Streaks.weekDots(byDay, today)
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(96.dp),
            ) {
                Text(
                    "✓",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(16.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.success_header), style = MaterialTheme.typography.headlineMedium)
            event?.let { e ->
                Spacer(Modifier.height(8.dp))
                Text(
                    buildString {
                        append(stringResource(R.string.success_routine_duration, formatDuration(e.durationMs)))
                        if (e.outcome == "FALLBACK") append(stringResource(R.string.success_backup_suffix))
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.success_streak_label), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (streak == 1) stringResource(R.string.success_streak_one)
                else stringResource(R.string.success_streak_many, streak),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(8.dp))
            val weekDesc = stringResource(R.string.success_week_description, dots.count { it })
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.semantics { contentDescription = weekDesc },
            ) {
                dots.forEach { counted ->
                    Surface(
                        modifier = Modifier.size(12.dp),
                        shape = CircleShape,
                        color = if (counted) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ) {}
                }
            }
            Spacer(Modifier.height(32.dp))
            PrimaryButton(text = stringResource(R.string.success_start_day), onClick = onDone)
        }
    }
}

private fun formatDuration(ms: Long?): String {
    if (ms == null || ms <= 0) return "—"
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return if (min > 0) "${min} min ${sec} s" else "$sec s"
}
