package com.amuka.alarm.feature.alarm.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.amuka.alarm.core.common.NextTrigger
import com.amuka.alarm.core.data.SettingsStore
import com.amuka.alarm.core.data.local.AlarmEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.repository.AlarmRepository
import com.amuka.alarm.core.data.repository.RoutineRepository
import com.amuka.alarm.core.designsystem.components.PrimaryButton
import com.amuka.alarm.core.designsystem.components.SectionCard
import com.amuka.alarm.core.designsystem.components.SecondaryButton
import com.amuka.alarm.feature.alarm.AlarmScheduler
import com.amuka.alarm.feature.alarm.PipelineSelfCheck
import com.amuka.alarm.feature.alarm.R
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * New/edit alarm (T-0203): time, repeat days, label, tone, emergency-off
 * minutes, volume ramp. Saving an ENABLED alarm requires the exact-alarm
 * permission (T-0402) — when revoked the save is blocked and the banner
 * deep-links to system settings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmEditScreen(
    db: AmukaDatabase,
    scheduler: AlarmScheduler,
    alarmId: Long,
    onBack: () -> Unit,
    onManageSpots: () -> Unit = {},
    onEditRoutine: (Long) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val alarmRepo = remember { AlarmRepository(db.alarmDao(), db.alarmEventDao()) }
    val routineRepo = remember { RoutineRepository(db.routineDao()) }

    var loaded by remember { mutableStateOf(false) }
    var existing by remember { mutableStateOf<AlarmEntity?>(null) }
    var routineSummary by remember { mutableStateOf("") }
    var defaultEmergencyMin by remember { mutableStateOf(10) }
    var defaultRampSec by remember { mutableStateOf(30) }

    val timeState = rememberTimePickerState(7, 0, is24Hour = true)
    var days by remember { mutableStateOf(setOf<DayOfWeek>()) }
    var label by remember { mutableStateOf("") }
    var toneUri by remember { mutableStateOf<String?>(null) }
    var enabled by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(alarmId) {
        if (alarmId > 0) {
            existing = db.alarmDao().byId(alarmId)?.also { a ->
                timeState.hour = a.hour
                timeState.minute = a.minute
                days = NextTrigger.daysOf(a.daysMask).toSet()
                label = a.label
                toneUri = a.toneUri
                enabled = a.enabled
                routineRepo.withSteps(a.routineId)?.let { rws ->
                    routineSummary = context.getString(
                        R.string.routine_summary_fmt,
                        rws.routine.name,
                        rws.steps.size,
                        rws.steps.joinToString(" → ") { it.type },
                    )
                }
            }
        } else {
            // New alarm defaults: every day, "Wake up" routine (3 math problems).
            // Tone/timeout/ramp seed from Settings (T-1101).
            val prefs = SettingsStore(context)
            defaultEmergencyMin = prefs.defaultEmergencyOffMinutes.first()
            defaultRampSec = prefs.defaultVolumeRampSec.first()
            toneUri = prefs.defaultToneUri.first()
            days = DayOfWeek.entries.toSet()
            label = context.getString(R.string.default_routine_name)
            routineSummary = context.getString(
                R.string.routine_summary_fmt,
                context.getString(R.string.default_routine_name),
                1,
                context.getString(R.string.math_times_3),
            )
        }
        loaded = true
    }

    val canSchedule = scheduler.canSchedule()

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.alarm_delete_title)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        existing?.let { alarmRepo.delete(it); scheduler.cancel(it.alarmId) }
                        onBack()
                    }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (!loaded) {
        Surface(Modifier.fillMaxSize()) {}
        return
    }

    // Created after `loaded` so edits seed from the stored alarm (post-gate).
    val emergencySlider = rememberSliderState(
        value = (existing?.emergencyOffMinutes ?: defaultEmergencyMin).toFloat(),
        trackRange = 1f..120f,
    )
    val rampSlider = rememberSliderState(
        value = (existing?.volumeRampSeconds ?: defaultRampSec).toFloat(),
        trackRange = 0f..300f,
    )

    val tonePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            toneUri = uri?.toString()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(if (existing == null) R.string.alarm_new_title else R.string.alarm_edit_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.weight(1f))
            if (existing != null) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (!canSchedule) {
            SectionCard {
                Text(
                    stringResource(R.string.exact_alarm_off_banner),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    stringResource(R.string.open_settings),
                    onClick = {
                        context.startActivity(
                            PipelineSelfCheck.settingsIntent("exact_alarm", context),
                        )
                    },
                )
            }
        }

        SectionCard {
            TimePicker(state = timeState, modifier = Modifier.align(Alignment.CenterHorizontally))
        }

        SectionCard(title = stringResource(R.string.repeat_section)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayOfWeek.entries.forEach { day ->
                    FilterChip(
                        selected = day in days,
                        onClick = {
                            days = if (day in days) days - day else days + day
                        },
                        label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                    )
                }
            }
            Text(
                if (days.isEmpty()) {
                    stringResource(R.string.rings_once)
                } else {
                    stringResource(R.string.rings_days, days.size)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        SectionCard(title = stringResource(R.string.label_section)) {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it.take(60) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SectionCard(title = stringResource(R.string.alarm_sound_section)) {
            Text(
                remember(toneUri) { toneTitle(context, toneUri) },
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                stringResource(R.string.choose_sound),
                onClick = {
                    tonePicker.launch(
                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(
                                RingtoneManager.EXTRA_RINGTONE_TYPE,
                                RingtoneManager.TYPE_ALARM,
                            )
                            putExtra(
                                RingtoneManager.EXTRA_RINGTONE_TITLE,
                                context.getString(R.string.alarm_sound_section),
                            )
                            putExtra(
                                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                toneUri?.let(Uri::parse)
                                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                            )
                        },
                    )
                },
            )
        }

        SectionCard(title = stringResource(R.string.emergency_off_section)) {
            Text(
                stringResource(R.string.auto_dismiss_min, emergencySlider.value.roundToInt()),
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                state = emergencySlider,
                onValueChange = { emergencySlider.value = it.roundToInt().toFloat() },
            )
            Text(
                stringResource(R.string.volume_ramp_s, rampSlider.value.roundToInt()),
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                state = rampSlider,
                onValueChange = { rampSlider.value = it.roundToInt().toFloat() },
            )
        }

        if (routineSummary.isNotEmpty()) {
            SectionCard(title = stringResource(R.string.routine_section)) {
                Text(routineSummary, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                existing?.let { a ->
                    SecondaryButton(stringResource(R.string.edit_routine), onClick = { onEditRoutine(a.routineId) })
                    Spacer(Modifier.height(8.dp))
                }
                SecondaryButton(stringResource(R.string.manage_qr_spots), onClick = onManageSpots)
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.enabled_label), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.weight(1f))
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }

        PrimaryButton(
            text = stringResource(R.string.save_alarm),
            enabled = !saving && (!enabled || canSchedule),
            onClick = {
                scope.launch {
                    saving = true
                    val routineId = existing?.routineId
                        ?: routineRepo.withSteps(1)?.routine?.routineId
                        ?: routineRepo.create(
                            context.getString(R.string.default_routine_name),
                            listOf(
                                RoutineRepository.StepSpec(
                                    "math",
                                    """{"problems":3,"difficulty":"medium"}""",
                                ),
                            ),
                        )
                    val alarm = AlarmEntity(
                        alarmId = alarmId,
                        hour = timeState.hour,
                        minute = timeState.minute,
                        daysMask = NextTrigger.maskOf(days),
                        label = label.ifBlank { context.getString(R.string.default_alarm_label) },
                        toneUri = toneUri,
                        enabled = enabled,
                        routineId = routineId,
                        emergencyOffMinutes = emergencySlider.value.roundToInt().coerceIn(1, 120),
                        volumeRampSeconds = rampSlider.value.roundToInt().coerceIn(0, 300),
                        createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                    )
                    val id = alarmRepo.upsert(alarm)
                    if (enabled) {
                        scheduler.scheduleNext(
                            alarm.copy(alarmId = id),
                            scheduler.showIntent(context),
                        )
                    } else {
                        scheduler.cancel(id)
                    }
                    saving = false
                    onBack()
                }
            },
        )
        Spacer(Modifier.height(16.dp))
    }
}

private fun toneTitle(context: android.content.Context, toneUri: String?): String {
    val uri = toneUri?.let(Uri::parse)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ?: return context.getString(R.string.tone_default)
    return runCatching {
        RingtoneManager.getRingtone(context, uri)?.getTitle(context)
    }.getOrNull() ?: context.getString(R.string.tone_default)
}
