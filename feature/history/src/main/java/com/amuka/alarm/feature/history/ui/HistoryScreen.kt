package com.amuka.alarm.feature.history.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.amuka.alarm.core.common.Streaks
import com.amuka.alarm.core.data.local.AlarmEventEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.designsystem.components.SectionCard
import com.amuka.alarm.feature.history.HistoryStats
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.first

/**
 * History screen (T-1002/T-1003): current streak, 90-day stats summary,
 * filterable event log with outcome badges, grouped by day.
 */
private const val WINDOW_DAYS = 90L

private val FILTERS = listOf(
    null to "All",
    "COMPLETED" to "Done",
    "FALLBACK" to "Fallback",
    "EMERGENCY_OFF" to "Emergency",
    "MISSED" to "Missed",
)

@Composable
fun HistoryScreen(db: AmukaDatabase, onBack: () -> Unit) {
    var loaded by remember { mutableStateOf(false) }
    var events by remember { mutableStateOf<List<AlarmEventEntity>>(emptyList()) }
    var labels by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var stats by remember { mutableStateOf<HistoryStats?>(null) }
    var streak by remember { mutableIntStateOf(0) }
    var dots by remember { mutableStateOf(List(7) { false }) }
    var filter by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val since = System.currentTimeMillis() - WINDOW_DAYS * 24 * 3600 * 1000
        val evts = db.alarmEventDao().since(since)
        events = evts
        labels = db.alarmDao().observeAll().first()
            .associate { it.alarmId to it.label }
        stats = HistoryStats.compute(evts)
        val zone = ZoneId.systemDefault()
        val byDay = Streaks.outcomesByDay(evts.map { it.firedAt to it.outcome }, zone)
        val today = LocalDate.now(zone)
        streak = Streaks.compute(byDay, today)
        dots = Streaks.weekDots(byDay, today)
        loaded = true
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Spacer(Modifier.weight(1f))
            Text("History", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
        }

        if (!loaded) return@Column

        SectionCard(title = "Streak") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (streak == 1) "1 day" else "$streak days",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    dots.forEach { counted ->
                        Surface(
                            modifier = Modifier.size(10.dp),
                            shape = CircleShape,
                            color = if (counted) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                        ) {}
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        stats?.takeIf { it.total > 0 }?.let { s ->
            SectionCard(title = "Last $WINDOW_DAYS days") {
                StatRow(
                    "On-time", s.onTimeRate?.let { "${(it * 100).toInt()}%" } ?: "no data",
                )
                StatRow("Completed", "${s.completed} (${(s.completionRate * 100).toInt()}%)")
                StatRow("Fallback", "${s.fallback} (${(s.fallbackRate * 100).toInt()}%)")
                StatRow("Emergency off", "${s.emergencyOff} (${(s.emergencyRate * 100).toInt()}%)")
                if (s.missed > 0 || s.dismissed > 0 || s.pending > 0) {
                    StatRow(
                        "Other",
                        listOfNotNull(
                            if (s.missed > 0) "${s.missed} missed" else null,
                            if (s.dismissed > 0) "${s.dismissed} dismissed" else null,
                            if (s.pending > 0) "${s.pending} pending" else null,
                        ).joinToString(" · "),
                    )
                }
                if (s.dropOffByStep.size > 1) {
                    StatRow(
                        "Drop-off",
                        s.dropOffByStep.entries.joinToString(" · ") {
                            "step ${it.key + 1}: ${it.value}"
                        },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FILTERS.forEach { (key, label) ->
                FilterChip(
                    selected = filter == key,
                    onClick = { filter = key },
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        val zone = ZoneId.systemDefault()
        val shown = events.filter { filter == null || it.outcome == filter }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            var lastDay: LocalDate? = null
            shown.forEach { event ->
                val day = Instant.ofEpochMilli(event.firedAt).atZone(zone).toLocalDate()
                if (day != lastDay) {
                    lastDay = day
                    item(key = "h$day") { DayHeader(day) }
                }
                item(key = event.eventId) {
                    EventRow(event, labels[event.alarmId] ?: "Alarm")
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun DayHeader(day: LocalDate) {
    val text = when (day) {
        LocalDate.now() -> "Today"
        LocalDate.now().minusDays(1) -> "Yesterday"
        else -> "${day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())}, " +
            day.format(DateTimeFormatter.ofPattern("MMM d"))
    }
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun EventRow(event: AlarmEventEntity, label: String) {
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(event.firedAt).atZone(zone)
        .format(DateTimeFormatter.ofPattern("HH:mm"))
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("$time · $label", style = MaterialTheme.typography.bodyLarge)
            event.durationMs?.let {
                Text(
                    "took ${it / 1000}s · ${event.stepsDone} step(s) done",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutcomeBadge(event.outcome)
    }
}

@Composable
private fun OutcomeBadge(outcome: String?) {
    val (text, fg, bg) = when (outcome) {
        "COMPLETED" -> Triple(
            "Done",
            MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.primaryContainer,
        )
        "FALLBACK" -> Triple(
            "Fallback",
            MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer,
        )
        "EMERGENCY_OFF" -> Triple(
            "Emergency",
            MaterialTheme.colorScheme.onErrorContainer,
            MaterialTheme.colorScheme.errorContainer,
        )
        "MISSED" -> Triple(
            "Missed",
            MaterialTheme.colorScheme.onErrorContainer,
            MaterialTheme.colorScheme.errorContainer,
        )
        "DISMISSED" -> Triple(
            "Dismissed",
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant,
        )
        else -> Triple(
            "Ringing",
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant,
        )
    }
    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
