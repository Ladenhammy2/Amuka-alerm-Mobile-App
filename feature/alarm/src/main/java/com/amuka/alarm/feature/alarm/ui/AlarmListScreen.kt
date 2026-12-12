package com.amuka.alarm.feature.alarm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.amuka.alarm.core.common.NextTrigger
import com.amuka.alarm.core.data.local.AlarmEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.repository.AlarmRepository
import com.amuka.alarm.core.designsystem.components.PrimaryButton
import com.amuka.alarm.core.designsystem.components.SectionCard
import com.amuka.alarm.core.designsystem.components.SecondaryButton
import com.amuka.alarm.feature.alarm.AlarmScheduler
import com.amuka.alarm.feature.alarm.PipelineSelfCheck
import kotlinx.coroutines.launch

/** Home screen: alarm list with enable toggles + add-alarm button. */
@Composable
fun AlarmListScreen(
    db: AmukaDatabase,
    scheduler: AlarmScheduler,
    modifier: Modifier = Modifier,
    onEdit: (Long) -> Unit = {},
    onAdd: () -> Unit = {},
    onHistory: () -> Unit = {},
    onSettings: () -> Unit = {},
    onSetup: () -> Unit = {},
) {
    val context = LocalContext.current
    val alarms by db.alarmDao().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val alarmRepo = remember { AlarmRepository(db.alarmDao(), db.alarmEventDao()) }
    var showExactAlarmHint by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Alarms", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSetup) { Text("Setup") }
            TextButton(onClick = onHistory) { Text("History") }
            TextButton(onClick = onSettings) { Text("Settings") }
        }
        Spacer(Modifier.height(8.dp))

        if (showExactAlarmHint) {
            SectionCard {
                Text(
                    "Exact-alarm permission is off — this alarm can't fire.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    "Open settings",
                    onClick = {
                        context.startActivity(
                            PipelineSelfCheck.settingsIntent("exact_alarm", context),
                        )
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        if (alarms.isEmpty()) {
            Text(
                "No alarms yet — add your first wake-up.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(alarms, key = { it.alarmId }) { alarm ->
                AlarmCard(
                    alarm = alarm,
                    onClick = { onEdit(alarm.alarmId) },
                    onToggle = { enabled ->
                        if (enabled && !scheduler.canSchedule()) {
                            showExactAlarmHint = true
                        } else {
                            showExactAlarmHint = false
                            scope.launch {
                                alarmRepo.setEnabled(alarm.alarmId, enabled)
                                if (enabled) {
                                    scheduler.scheduleNext(
                                        alarm.copy(enabled = true),
                                        scheduler.showIntent(context),
                                    )
                                } else {
                                    scheduler.cancel(alarm.alarmId)
                                }
                            }
                        }
                    },
                )
            }
        }
        PrimaryButton(text = "+ New alarm", onClick = onAdd)
    }
}

@Composable
private fun AlarmCard(alarm: AlarmEntity, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val time = "%02d:%02d".format(alarm.hour, alarm.minute)
    SectionCard(
        modifier = Modifier
            .clickable(onClick = onClick)
            .semantics {
                contentDescription =
                    "Alarm $time, ${alarmDays(alarm.daysMask)}" +
                    (if (alarm.label.isNotBlank()) ", ${alarm.label}" else "") +
                    ". Double-tap to edit."
            },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "%02d:%02d".format(alarm.hour, alarm.minute),
                    style = MaterialTheme.typography.displayMedium,
                )
                Text(
                    alarmDays(alarm.daysMask),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (alarm.label.isNotBlank() && alarm.label != alarmDays(alarm.daysMask)) {
                    Text(
                        alarm.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                checked = alarm.enabled,
                onCheckedChange = { onToggle(it) },
                modifier = Modifier.semantics { contentDescription = "Enable alarm $time" },
            )
        }
    }
}

private fun alarmDays(mask: Int): String =
    if (mask == 0) "Once"
    else NextTrigger.daysOf(mask)
        .sortedBy { it.value }
        .joinToString(" ") { it.name.take(3) }
