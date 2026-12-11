package com.amuka.alarm.feature.alarm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.amuka.alarm.core.common.NextTrigger
import com.amuka.alarm.core.data.local.AlarmEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.repository.AlarmRepository
import com.amuka.alarm.core.data.repository.RoutineRepository
import com.amuka.alarm.core.designsystem.components.SectionCard
import com.amuka.alarm.feature.alarm.AlarmScheduler
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** Home screen: alarm list with enable toggles + add-alarm button. */
@Composable
fun AlarmListScreen(db: AmukaDatabase, scheduler: AlarmScheduler, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val alarms by db.alarmDao().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val alarmRepo = AlarmRepository(db.alarmDao(), db.alarmEventDao())
    val routineRepo = RoutineRepository(db.routineDao())

    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Alarms", style = MaterialTheme.typography.headlineMedium)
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
                    onToggle = { enabled ->
                        scope.launch {
                            alarmRepo.setEnabled(alarm.alarmId, enabled)
                            if (enabled) {
                                scheduler.scheduleNext(alarm.copy(enabled = true), scheduler.showIntent(context))
                            } else {
                                scheduler.cancel(alarm.alarmId)
                            }
                        }
                    },
                )
            }
        }
        Button(
            onClick = {
                scope.launch {
                    val routineId = routineRepo.withSteps(1)?.routine?.routineId
                        ?: routineRepo.create(
                            "Wake up",
                            listOf(RoutineRepository.StepSpec("math", """{"problems":3,"difficulty":"medium"}""")),
                        )
                    val id = alarmRepo.upsert(
                        AlarmEntity(
                            hour = 7, minute = 0,
                            daysMask = NextTrigger.maskOf(DayOfWeek.entries),
                            label = "Wake up", toneUri = null,
                            enabled = true, routineId = routineId,
                            createdAt = System.currentTimeMillis(),
                        ),
                    )
                    alarmRepo.byId(id)?.let { scheduler.scheduleNext(it, scheduler.showIntent(context)) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("+ New alarm") }
    }
}

@Composable
private fun AlarmCard(alarm: AlarmEntity, onToggle: (Boolean) -> Unit) {
    SectionCard {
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
            }
            Switch(checked = alarm.enabled, onCheckedChange = onToggle)
        }
    }
}

private fun alarmDays(mask: Int): String =
    if (mask == 0) "Once"
    else NextTrigger.daysOf(mask)
        .sortedBy { it.value }
        .joinToString(" ") { it.name.take(3) }
