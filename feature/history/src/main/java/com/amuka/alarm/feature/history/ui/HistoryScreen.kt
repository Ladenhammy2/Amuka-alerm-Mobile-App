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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.amuka.alarm.core.common.Streaks
import com.amuka.alarm.core.data.local.AlarmEventEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.designsystem.components.SectionCard
import com.amuka.alarm.feature.history.HistoryStats
import com.amuka.alarm.feature.history.R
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

private val FILTER_KEYS = listOf<String?>(
    null, "COMPLETED", "FALLBACK", "EMERGENCY_OFF", "MISSED",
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
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.history_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
        }

        if (!loaded) return@Column

        SectionCard(title = stringResource(R.string.streak_section)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (streak == 1) {
                        stringResource(R.string.streak_one_day)
                    } else {
                        stringResource(R.string.streak_days, streak)
                    },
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
            SectionCard(title = stringResource(R.string.stats_window_title, WINDOW_DAYS)) {
                StatRow(
                    stringResource(R.string.stat_on_time),
                    s.onTimeRate?.let { "${(it * 100).toInt()}%" }
                        ?: stringResource(R.string.stat_no_data),
                )
                StatRow(
                    stringResource(R.string.stat_completed),
                    "${s.completed} (${(s.completionRate * 100).toInt()}%)",
                )
                StatRow(
                    stringResource(R.string.stat_fallback),
                    "${s.fallback} (${(s.fallbackRate * 100).toInt()}%)",
                )
                StatRow(
                    stringResource(R.string.stat_emergency_off),
                    "${s.emergencyOff} (${(s.emergencyRate * 100).toInt()}%)",
                )
                if (s.missed > 0 || s.dismissed > 0 || s.pending > 0) {
                    StatRow(
                        stringResource(R.string.stat_other),
                        listOfNotNull(
                            if (s.missed > 0) stringResource(R.string.stat_missed_count, s.missed) else null,
                            if (s.dismissed > 0) stringResource(R.string.stat_dismissed_count, s.dismissed) else null,
                            if (s.pending > 0) stringResource(R.string.stat_pending_count, s.pending) else null,
                        ).joinToString(" · "),
                    )
                }
                if (s.dropOffByStep.size > 1) {
                    val dropoff = s.dropOffByStep.entries
                        .map { stringResource(R.string.stat_dropoff_step, it.key + 1, it.value) }
                        .joinToString(" · ")
                    StatRow(stringResource(R.string.stat_dropoff), dropoff)
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FILTER_KEYS.forEach { key ->
                FilterChip(
                    selected = filter == key,
                    onClick = { filter = key },
                    label = { Text(outcomeLabel(key)) },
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
                    EventRow(event, labels[event.alarmId] ?: stringResource(R.string.default_alarm_label))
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
        LocalDate.now() -> stringResource(R.string.today)
        LocalDate.now().minusDays(1) -> stringResource(R.string.yesterday)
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
                    stringResource(R.string.event_row_detail, it / 1000, event.stepsDone),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutcomeBadge(event.outcome)
    }
}

@Composable
private fun outcomeLabel(outcome: String?): String = when (outcome) {
    null -> stringResource(R.string.filter_all)
    "COMPLETED" -> stringResource(R.string.outcome_done)
    "FALLBACK" -> stringResource(R.string.outcome_fallback)
    "EMERGENCY_OFF" -> stringResource(R.string.outcome_emergency)
    "MISSED" -> stringResource(R.string.outcome_missed)
    "DISMISSED" -> stringResource(R.string.outcome_dismissed)
    else -> stringResource(R.string.outcome_ringing)
}

@Composable
private fun OutcomeBadge(outcome: String?) {
    val text = outcomeLabel(outcome)
    val (fg, bg) = when (outcome) {
        "COMPLETED" -> Pair(
            MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.primaryContainer,
        )
        "FALLBACK" -> Pair(
            MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer,
        )
        "EMERGENCY_OFF", "MISSED" -> Pair(
            MaterialTheme.colorScheme.onErrorContainer,
            MaterialTheme.colorScheme.errorContainer,
        )
        else -> Pair(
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
