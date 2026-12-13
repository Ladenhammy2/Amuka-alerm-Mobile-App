package com.amuka.alarm.feature.settings.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.SettingsStore
import com.amuka.alarm.core.data.local.AlarmEntity
import com.amuka.alarm.core.data.repository.AlarmRepository
import com.amuka.alarm.core.data.repository.RoutineRepository
import com.amuka.alarm.core.data.repository.RoutineRepository.StepSpec
import com.amuka.alarm.core.designsystem.components.SecondaryButton
import com.amuka.alarm.core.designsystem.components.SectionCard
import com.amuka.alarm.feature.settings.BackupCodec
import com.amuka.alarm.feature.settings.BackupCodec.BackupAlarm
import com.amuka.alarm.feature.settings.BackupCodec.BackupStep
import com.amuka.alarm.feature.settings.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Settings (T-1101, REQ-113): wake defaults, reliability, accessibility,
 * data controls (export/import/delete-all — REQ-114/123).
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val settings = remember { SettingsStore(context) }
    val scope = rememberCoroutineScope()

    // Sliders capture their seed once — load stored values first, then create
    // SliderState inside the non-null branch (same pattern as AlarmEditScreen).
    var emergencyMin by remember { mutableStateOf<Int?>(null) }
    var rampSec by remember { mutableStateOf<Int?>(null) }
    var alarmVolume by remember { mutableStateOf<Int?>(null) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val alarmStreamMax = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1) }
    LaunchedEffect(Unit) {
        emergencyMin = settings.defaultEmergencyOffMinutes.first()
        rampSec = settings.defaultVolumeRampSec.first()
        alarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
    }
    val toneUri by settings.defaultToneUri.collectAsState(initial = null)
    val watchdog by settings.watchdogEnabled.collectAsState(initial = true)
    val haptics by settings.hapticsOnRing.collectAsState(initial = true)
    val diagnostics by settings.diagnosticsOptIn.collectAsState(initial = false)

    var status by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val tonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            scope.launch { settings.setDefaultToneUri(uri?.toString()) }
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            status = runCatching { exportAlarms(context, uri) }
                .fold(
                    { context.getString(R.string.exported_fmt, it) },
                    { context.getString(R.string.export_failed, it.message) },
                )
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            status = runCatching { importAlarms(context, uri) }
                .fold(
                    { context.getString(R.string.imported_fmt, it) },
                    { context.getString(R.string.import_failed, it.message) },
                )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }

        SectionCard(title = stringResource(R.string.new_alarm_defaults)) {
            Text(stringResource(R.string.tone_label), style = MaterialTheme.typography.titleSmall)
            SecondaryButton(
                text = stringResource(
                    if (toneUri == null) R.string.pick_default_tone else R.string.change_default_tone,
                ),
                onClick = {
                    tonePicker.launch(
                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, toneUri?.let(Uri::parse)),
                    )
                },
            )
            if (toneUri != null) {
                TextButton(onClick = { scope.launch { settings.setDefaultToneUri(null) } }) {
                    Text(stringResource(R.string.reset_system_default))
                }
            }

            alarmVolume?.let { seed ->
                val volume = rememberSliderState(
                    value = seed.toFloat(),
                    trackRange = 0f..alarmStreamMax.toFloat(),
                )
                Text(
                    stringResource(
                        R.string.alarm_volume_pct,
                        (volume.value / alarmStreamMax * 100).roundToInt(),
                    ),
                    style = MaterialTheme.typography.titleSmall,
                )
                Slider(
                    state = volume,
                    onValueChange = {
                        volume.value = it.roundToInt().toFloat()
                        audioManager.setStreamVolume(
                            AudioManager.STREAM_ALARM,
                            volume.value.roundToInt(),
                            0,
                        )
                    },
                )
            }

            emergencyMin?.let { seed ->
                val emergency = rememberSliderState(value = seed.toFloat())
                Text(
                    stringResource(R.string.auto_dismiss_min, emergency.value.roundToInt()),
                    style = MaterialTheme.typography.titleSmall,
                )
                Slider(
                    state = emergency,
                    onValueChange = {
                        emergency.value = it.roundToInt().toFloat()
                        scope.launch { settings.setDefaultEmergencyOffMinutes(emergency.value.roundToInt()) }
                    },
                )
            }
            rampSec?.let { seed ->
                val ramp = rememberSliderState(value = seed.toFloat())
                Text(
                    stringResource(R.string.volume_ramp_s, ramp.value.roundToInt()),
                    style = MaterialTheme.typography.titleSmall,
                )
                Slider(
                    state = ramp,
                    onValueChange = {
                        ramp.value = it.roundToInt().toFloat()
                        scope.launch { settings.setDefaultVolumeRampSec(ramp.value.roundToInt()) }
                    },
                )
            }
        }

        SectionCard(title = stringResource(R.string.reliability_section)) {
            SettingSwitch(
                title = stringResource(R.string.watchdog_title),
                subtitle = stringResource(R.string.watchdog_subtitle),
                checked = watchdog,
            ) { scope.launch { settings.setWatchdogEnabled(it) } }

            val fallback by settings.fallbackType.collectAsState(initial = SettingsStore.FALLBACK_MATH)
            Text(stringResource(R.string.fallback_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.fallback_subtitle), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = fallback == SettingsStore.FALLBACK_MATH,
                    onClick = { scope.launch { settings.setFallbackType(SettingsStore.FALLBACK_MATH) } },
                    label = { Text(stringResource(R.string.fallback_math)) },
                )
                FilterChip(
                    selected = fallback == SettingsStore.FALLBACK_STEPS,
                    onClick = { scope.launch { settings.setFallbackType(SettingsStore.FALLBACK_STEPS) } },
                    label = { Text(stringResource(R.string.fallback_steps)) },
                )
            }
        }

        SectionCard(title = stringResource(R.string.accessibility_section)) {
            SettingSwitch(
                title = stringResource(R.string.vibrate_title),
                subtitle = stringResource(R.string.vibrate_subtitle),
                checked = haptics,
            ) { scope.launch { settings.setHapticsOnRing(it) } }
            val voice by settings.voicePrompts.collectAsState(initial = true)
            SettingSwitch(
                title = stringResource(R.string.voice_title),
                subtitle = stringResource(R.string.voice_subtitle),
                checked = voice,
            ) { scope.launch { settings.setVoicePrompts(it) } }
        }

        SectionCard(title = stringResource(R.string.data_section)) {
            SettingSwitch(
                title = stringResource(R.string.share_diagnostics_title),
                subtitle = stringResource(R.string.share_diagnostics_subtitle),
                checked = diagnostics,
            ) { scope.launch { settings.setDiagnosticsOptIn(it) } }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(text = stringResource(R.string.export), onClick = { exporter.launch("amuka-alarms.json") })
                SecondaryButton(
                    text = stringResource(R.string.action_import),
                    onClick = { importer.launch(arrayOf("application/json", "text/*", "*/*")) },
                )
            }
            TextButton(onClick = { confirmDelete = true }) {
                Text(stringResource(R.string.delete_all_data), color = MaterialTheme.colorScheme.error)
            }
        }

        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_all_title)) },
            text = { Text(stringResource(R.string.delete_all_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            AmukaDatabase.getInstance(context).clearAllTables()
                            settings.clearAll()
                        }
                        status = context.getString(R.string.data_deleted)
                    }
                }) {
                    Text(stringResource(R.string.delete_everything), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private suspend fun exportAlarms(context: android.content.Context, uri: Uri): Int = withContext(Dispatchers.IO) {
    val db = AmukaDatabase.getInstance(context)
    val alarmRepo = AlarmRepository(db.alarmDao(), db.alarmEventDao())
    val routineRepo = RoutineRepository(db.routineDao())
    val alarms = alarmRepo.observeAll().first()
    val backup = alarms.map { alarm ->
        val r = routineRepo.withSteps(alarm.routineId)
        BackupAlarm(
            hour = alarm.hour, minute = alarm.minute, daysMask = alarm.daysMask,
            label = alarm.label, toneUri = alarm.toneUri, enabled = alarm.enabled,
            emergencyOffMinutes = alarm.emergencyOffMinutes,
            volumeRampSeconds = alarm.volumeRampSeconds,
            routineName = r?.routine?.name ?: context.getString(R.string.default_routine_name),
            steps = r?.steps?.map { BackupStep(it.type, it.paramsJson) } ?: emptyList(),
        )
    }
    context.contentResolver.openOutputStream(uri)?.use { it.write(BackupCodec.encode(backup).toByteArray()) }
        ?: error("cannot open export target")
    backup.size
}

private suspend fun importAlarms(context: android.content.Context, uri: Uri): Int = withContext(Dispatchers.IO) {
    val json = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        ?: error("cannot open import file")
    val items = BackupCodec.decode(json)
    val db = AmukaDatabase.getInstance(context)
    val alarmRepo = AlarmRepository(db.alarmDao(), db.alarmEventDao())
    val routineRepo = RoutineRepository(db.routineDao())
    items.forEach { b ->
        val routineId = routineRepo.create(b.routineName, b.steps.map { StepSpec(it.type, it.paramsJson) })
        alarmRepo.upsert(
            AlarmEntity(
                hour = b.hour, minute = b.minute, daysMask = b.daysMask, label = b.label,
                toneUri = b.toneUri, enabled = b.enabled, routineId = routineId,
                emergencyOffMinutes = b.emergencyOffMinutes, volumeRampSeconds = b.volumeRampSeconds,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }
    items.size
}
