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
import com.amuka.alarm.core.data.local.RoutineStepEntity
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
    var newRoutineId by remember { mutableStateOf<Long?>(null) }
    var routineSteps by remember { mutableStateOf<List<RoutineStepEntity>>(emptyList()) }
    var showAddStep by remember { mutableStateOf(false) }
    var pendingExertion by remember { mutableStateOf<String?>(null) }
    var exertionSeen by remember { mutableStateOf(true) }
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
        exertionSeen = SettingsStore(context).exertionWarningSeen.first()
        if (alarmId > 0) {
            existing = db.alarmDao().byId(alarmId)?.also { a ->
                timeState.hour = a.hour
                timeState.minute = a.minute
                days = NextTrigger.daysOf(a.daysMask).toSet()
                label = a.label
                toneUri = a.toneUri
                enabled = a.enabled
                routineRepo.withSteps(a.routineId)?.let { rws ->
                    routineSteps = rws.steps.sortedBy { it.position }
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

    // New alarms create their routine lazily (Edit routine tap); refresh the
    // summary once it exists so the real steps show.
    LaunchedEffect(newRoutineId) {
        newRoutineId?.let { id ->
            routineRepo.withSteps(id)?.let { rws ->
                routineSteps = rws.steps.sortedBy { it.position }
                routineSummary = context.getString(
                    R.string.routine_summary_fmt,
                    rws.routine.name,
                    rws.steps.size,
                    rws.steps.joinToString(" → ") { it.type },
                )
            }
        }
    }

    fun appendStep(type: String) {
        routineSteps = routineSteps + RoutineStepEntity(
            routineId = -1,
            position = routineSteps.size,
            type = type,
            paramsJson = defaultParamsJson(type),
        )
    }

    val canSchedule = scheduler.canSchedule()

    // Step-type picker — the same six missions the builder offers.
    if (showAddStep) {
        AlertDialog(
            onDismissRequest = { showAddStep = false },
            title = { Text(stringResource(R.string.add_step_title)) },
            text = {
                Column {
                    STEP_TYPES.forEach { type ->
                        TextButton(
                            onClick = {
                                if (type in EXERTION_TYPES && !exertionSeen) {
                                    pendingExertion = type
                                } else {
                                    appendStep(type)
                                    showAddStep = false
                                }
                            },
                        ) { Text(stepTypeLabel(type)) }
                    }
                }
            },
            confirmButton = {},
        )
    }

    // T-1402: first exertion step surfaces the health warning once.
    pendingExertion?.let { type ->
        AlertDialog(
            onDismissRequest = {
                pendingExertion = null
                appendStep(type)
                showAddStep = false
            },
            title = { Text(stringResource(R.string.exertion_title)) },
            text = { Text(stringResource(R.string.exertion_warning, stepTypeLabel(type))) },
            confirmButton = {
                TextButton(onClick = {
                    pendingExertion = null
                    scope.launch {
                        SettingsStore(context).setExertionWarningSeen()
                        exertionSeen = true
                    }
                    appendStep(type)
                    showAddStep = false
                }) { Text(stringResource(R.string.got_it)) }
            },
        )
    }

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
            Text(
                "%02d:%02d".format(timeState.hour, timeState.minute),
                style = MaterialTheme.typography.displayLarge,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            TimePicker(state = timeState, modifier = Modifier.align(Alignment.CenterHorizontally))
        }

        SectionCard(title = stringResource(R.string.repeat_section)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayOfWeek.entries.forEach { day ->
                    DayCircle(
                        selected = day in days,
                        onClick = {
                            days = if (day in days) days - day else days + day
                        },
                        label = day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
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
                val shown = routineSteps.ifEmpty {
                    listOf(
                        RoutineStepEntity(
                            routineId = -1, position = 0, type = "math",
                            paramsJson = """{"problems":3,"difficulty":"medium"}""",
                        ),
                    )
                }
                shown.forEachIndexed { i, step ->
                    StepRow(
                        number = i + 1,
                        type = step.type,
                        paramsJson = step.paramsJson,
                        onRemove = if (routineSteps.size > 1) {
                            {
                                routineSteps = routineSteps.toMutableList()
                                    .apply { removeAt(i) }
                            }
                        } else {
                            null
                        },
                    )
                    if (i < shown.lastIndex) Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    stringResource(R.string.add_step),
                    onClick = { showAddStep = true },
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    stringResource(R.string.edit_routine),
                    onClick = {
                        scope.launch {
                            val rid = existing?.routineId ?: newRoutineId ?: routineRepo.create(
                                context.getString(R.string.default_routine_name),
                                listOf(
                                    RoutineRepository.StepSpec(
                                        "math",
                                        """{"problems":3,"difficulty":"medium"}""",
                                    ),
                                ),
                            ).also { newRoutineId = it }
                            onEditRoutine(rid)
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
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
                    val specs = routineSteps.map {
                        RoutineRepository.StepSpec(it.type, it.paramsJson)
                    }
                    // Steps picked inline apply at save: rewrite an existing
                    // routine, or create a fresh one carrying the chosen steps.
                    val routineId = (existing?.routineId ?: newRoutineId)?.also { rid ->
                        if (specs.isNotEmpty()) routineRepo.replaceSteps(rid, specs)
                    } ?: routineRepo.create(
                        context.getString(R.string.default_routine_name),
                        specs.ifEmpty {
                            listOf(
                                RoutineRepository.StepSpec(
                                    "math",
                                    """{"problems":3,"difficulty":"medium"}""",
                                ),
                            )
                        },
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

/** Circular day-of-week toggle — mock's S M T W T F S dots. */
@Composable
private fun DayCircle(selected: Boolean, onClick: () -> Unit, label: String) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = androidx.compose.foundation.shape.CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier.padding(2.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

/** Numbered routine step row — mock's "1 · Face check" lines, optional ✕. */
@Composable
private fun StepRow(number: Int, type: String, paramsJson: String?, onRemove: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Surface(
            shape = androidx.compose.foundation.shape.CircleShape,
            color = MaterialTheme.colorScheme.primary,
        ) {
            Text(
                "$number",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(stepTypeLabel(type), style = MaterialTheme.typography.titleSmall)
            stepTypeSummary(type, paramsJson)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        onRemove?.let {
            TextButton(onClick = it) {
                Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun stepTypeLabel(type: String): String = when (type) {
    "math" -> stringResource(R.string.step_math)
    "steps" -> stringResource(R.string.step_steps)
    "qr" -> stringResource(R.string.step_qr)
    "face" -> stringResource(R.string.step_face)
    "dance" -> stringResource(R.string.step_dance)
    "seated" -> stringResource(R.string.step_seated)
    else -> type
}

@Composable
private fun stepTypeSummary(type: String, paramsJson: String?): String? {
    val p = com.amuka.alarm.feature.missions.MissionParams.parse(paramsJson)
    return when (type) {
        "math" -> stringResource(R.string.step_sub_math, p.int("problems", 3))
        "steps" -> stringResource(R.string.step_sub_steps, p.int("steps", 30))
        "qr" -> p.str("spot", "").ifBlank { null }
            ?.let { stringResource(R.string.step_sub_qr_spot, it) }
            ?: stringResource(R.string.step_sub_qr_any)
        "face" -> stringResource(R.string.step_sub_face, p.int("challenges", 2))
        "dance", "seated" -> stringResource(R.string.step_sub_movement, p.int("durationSec", 30))
        else -> null
    }
}

private val STEP_TYPES = listOf("math", "steps", "qr", "face", "dance", "seated")
private val EXERTION_TYPES = setOf("steps", "dance", "seated")

/** Sensible defaults per type — mirror of the builder's StepSpec defaults. */
private fun defaultParamsJson(type: String): String = when (type) {
    "math" -> """{"problems":3,"difficulty":"medium"}"""
    "steps" -> """{"steps":30,"timeoutSec":300}"""
    "qr" -> """{"timeoutSec":180}"""
    "face" -> """{"challenges":2,"consecFrames":8,"timeoutSec":180}"""
    "dance", "seated" -> """{"durationSec":30,"timeoutSec":300}"""
    else -> "{}"
}

private fun toneTitle(context: android.content.Context, toneUri: String?): String {
    val uri = toneUri?.let(Uri::parse)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ?: return context.getString(R.string.tone_default)
    return runCatching {
        RingtoneManager.getRingtone(context, uri)?.getTitle(context)
    }.getOrNull() ?: context.getString(R.string.tone_default)
}
