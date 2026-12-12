package com.amuka.alarm.feature.routine.ui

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.amuka.alarm.core.common.EntitlementProvider
import com.amuka.alarm.core.common.AllUnlockedProvider
import androidx.compose.ui.platform.LocalContext
import com.amuka.alarm.core.data.SettingsStore
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.repository.QrSpotRepository
import com.amuka.alarm.core.data.repository.RoutineRepository
import com.amuka.alarm.core.designsystem.components.PrimaryButton
import com.amuka.alarm.core.designsystem.components.SectionCard
import com.amuka.alarm.core.designsystem.components.SecondaryButton
import com.amuka.alarm.feature.missions.MissionParams
import com.amuka.alarm.feature.routine.R
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Routine builder (T-0204): ordered wake-up steps with per-step config.
 * Step types offered match the registered mission set; face/dance arrive
 * with the vision missions in P4. Entitlement is read via the T-1200 stub
 * (all unlocked) so the paywall lands as config later.
 */

private data class EditableStep(
    val type: String,
    val params: SnapshotStateMap<String, Any?>,
)

private val STEP_TYPES = listOf("math", "steps", "qr", "face", "dance", "seated")

/** Physical-exertion types — adding one surfaces the health warning (T-1402). */
private val EXERTION_TYPES = setOf("steps", "dance", "seated")

@Composable
fun RoutineBuilderScreen(
    db: AmukaDatabase,
    routineId: Long,
    onBack: () -> Unit,
    entitlements: EntitlementProvider = AllUnlockedProvider,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val repo = remember { RoutineRepository(db.routineDao()) }
    val qrSpots = remember { QrSpotRepository(db.qrRegistrationDao()) }

    var loaded by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val steps = remember { mutableListOf<EditableStep>().toMutableStateList() }
    var spotLabels by remember { mutableStateOf<List<String>>(emptyList()) }
    var editingIndex by remember { mutableIntStateOf(-1) }
    var showAddStep by remember { mutableStateOf(false) }
    var pendingExertion by remember { mutableStateOf<String?>(null) }
    var exertionSeen by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(routineId) {
        repo.withSteps(routineId)?.let { rws ->
            name = rws.routine.name
            steps.clear()
            steps.addAll(
                rws.steps.sortedBy { it.position }.map { s ->
                    EditableStep(
                        s.type,
                        mutableStateMapOf<String, Any?>().apply {
                            putAll(MissionParams.parse(s.paramsJson).values)
                        },
                    )
                },
            )
        }
        spotLabels = qrSpots.all().map { it.label }
        exertionSeen = SettingsStore(context).exertionWarningSeen.first()
        loaded = true
    }

    fun addStep(type: String) {
        steps.add(
            EditableStep(
                type,
                mutableStateMapOf<String, Any?>().apply { putAll(defaultParams(type)) },
            ),
        )
    }

    // T-1402: first exertion step surfaces the health warning once.
    pendingExertion?.let { type ->
        AlertDialog(
            onDismissRequest = {
                pendingExertion = null
                addStep(type)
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
                    addStep(type)
                    showAddStep = false
                }) { Text(stringResource(R.string.got_it)) }
            },
        )
    }

    if (!loaded) {
        Surface(Modifier.fillMaxSize()) {}
        return
    }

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
                                    addStep(type)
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

    if (editingIndex in steps.indices) {
        StepConfigDialog(
            step = steps[editingIndex],
            spotLabels = spotLabels,
            onDismiss = { editingIndex = -1 },
        )
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.edit_routine_title), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text(stringResource(R.string.routine_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))

            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(steps, key = { i, s -> "${s.type}-$i" }) { i, step ->
                    SectionCard(
                        modifier = Modifier.clickable { editingIndex = i },
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.step_row_fmt, i + 1, stepTypeLabel(step.type)),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    stepSummary(step),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val upDesc = stringResource(R.string.step_move_up)
                            val downDesc = stringResource(R.string.step_move_down)
                            val removeDesc = stringResource(R.string.step_remove)
                            Column {
                                TextButton(
                                    onClick = { if (i > 0) steps.move(i, i - 1) },
                                    enabled = i > 0,
                                    modifier = Modifier.semantics { contentDescription = upDesc },
                                ) { Text("↑") }
                                TextButton(
                                    onClick = { if (i < steps.lastIndex) steps.move(i, i + 1) },
                                    enabled = i < steps.lastIndex,
                                    modifier = Modifier.semantics { contentDescription = downDesc },
                                ) { Text("↓") }
                            }
                            TextButton(
                                onClick = { steps.removeAt(i) },
                                enabled = steps.size > 1,
                                modifier = Modifier.semantics { contentDescription = removeDesc },
                            ) { Text("✕", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }

            SecondaryButton(
                stringResource(R.string.add_step),
                onClick = { showAddStep = true },
                enabled = entitlements.isUnlocked("extra_step"),
            )
            Spacer(Modifier.height(8.dp))
            PrimaryButton(
                text = stringResource(R.string.save_routine),
                enabled = !saving && name.isNotBlank() && steps.isNotEmpty(),
                onClick = {
                    scope.launch {
                        saving = true
                        repo.rename(routineId, name.trim())
                        repo.replaceSteps(
                            routineId,
                            steps.map { RoutineRepository.StepSpec(it.type, flatJson(it.params)) },
                        )
                        saving = false
                        onBack()
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun MutableList<EditableStep>.move(from: Int, to: Int) {
    add(to, removeAt(from))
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
private fun stepSummary(step: EditableStep): String {
    val p = MissionParams(step.params)
    return when (step.type) {
        "math" -> stringResource(
            R.string.summary_math,
            p.int("problems", 3),
            difficultyLabel(p.str("difficulty", "medium")),
        )
        "steps" -> stringResource(R.string.summary_steps, p.int("steps", 30), p.int("timeoutSec", 300))
        "qr" -> p.str("spot", "").ifBlank { null } ?: stringResource(R.string.summary_qr_any)
        "face" -> stringResource(
            R.string.summary_face,
            p.int("challenges", 2),
            p.int("consecFrames", 8),
        )
        "dance", "seated" -> stringResource(
            R.string.summary_movement,
            p.int("durationSec", 30),
            p.int("timeoutSec", 300),
        )
        else -> step.params.entries.joinToString { "${it.key}=${it.value}" }
    }
}

@Composable
private fun difficultyLabel(key: String): String = when (key) {
    "easy" -> stringResource(R.string.diff_easy)
    "hard" -> stringResource(R.string.diff_hard)
    else -> stringResource(R.string.diff_medium)
}

private fun defaultParams(type: String): Map<String, Any?> = when (type) {
    "math" -> mapOf("problems" to 3, "difficulty" to "medium")
    "steps" -> mapOf("steps" to 30, "timeoutSec" to 300)
    "qr" -> mapOf("timeoutSec" to 180)
    "face" -> mapOf("challenges" to 2, "consecFrames" to 8, "timeoutSec" to 180)
    "dance", "seated" -> mapOf("durationSec" to 30, "timeoutSec" to 300)
    else -> emptyMap()
}

/** Flat-JSON writer mirroring MissionParams.parse's grammar. */
private fun flatJson(map: Map<String, Any?>): String =
    map.entries.joinToString(",", "{", "}") { (k, v) ->
        "\"$k\":" + when (v) {
            null -> "null"
            is String -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
            else -> v.toString()
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepConfigDialog(
    step: EditableStep,
    spotLabels: List<String>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stepTypeLabel(step.type)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step.type) {
                    "math" -> {
                        val problems = rememberSliderState(
                            value = (step.params["problems"] as? Number)?.toFloat() ?: 3f,
                            trackRange = 1f..10f,
                        )
                        LaunchedEffect(problems.value) {
                            step.params["problems"] = problems.value.roundToInt()
                        }
                        Text(stringResource(R.string.cfg_problems, problems.value.roundToInt()))
                        Slider(
                            state = problems,
                            onValueChange = { problems.value = it.roundToInt().toFloat() },
                        )
                        Text(stringResource(R.string.cfg_difficulty))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("easy", "medium", "hard").forEach { d ->
                                FilterChip(
                                    selected = step.params["difficulty"] == d,
                                    onClick = { step.params["difficulty"] = d },
                                    label = { Text(difficultyLabel(d)) },
                                )
                            }
                        }
                    }
                    "steps" -> {
                        val count = rememberSliderState(
                            value = (step.params["steps"] as? Number)?.toFloat() ?: 30f,
                            trackRange = 10f..200f,
                        )
                        val timeout = rememberSliderState(
                            value = (step.params["timeoutSec"] as? Number)?.toFloat() ?: 300f,
                            trackRange = 30f..600f,
                        )
                        LaunchedEffect(count.value) {
                            step.params["steps"] = count.value.roundToInt()
                        }
                        LaunchedEffect(timeout.value) {
                            step.params["timeoutSec"] = timeout.value.roundToInt()
                        }
                        Text(stringResource(R.string.cfg_steps, count.value.roundToInt()))
                        Slider(
                            state = count,
                            onValueChange = { count.value = it.roundToInt().toFloat() },
                        )
                        Text(stringResource(R.string.cfg_time_limit, timeout.value.roundToInt()))
                        Slider(
                            state = timeout,
                            onValueChange = { timeout.value = it.roundToInt().toFloat() },
                        )
                    }
                    "qr" -> {
                        val current = step.params["spot"] as? String ?: ""
                        Text(stringResource(R.string.cfg_target_spot))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = current.isBlank(),
                                onClick = { step.params.remove("spot") },
                                label = { Text(stringResource(R.string.cfg_any_spot)) },
                            )
                            spotLabels.forEach { spot ->
                                FilterChip(
                                    selected = current == spot,
                                    onClick = { step.params["spot"] = spot },
                                    label = { Text(spot) },
                                )
                            }
                        }
                        if (spotLabels.isEmpty()) {
                            Text(
                                stringResource(R.string.cfg_no_spots),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    "face" -> {
                        val count = rememberSliderState(
                            value = (step.params["challenges"] as? Number)?.toFloat() ?: 2f,
                            trackRange = 1f..3f,
                        )
                        val consec = rememberSliderState(
                            value = (step.params["consecFrames"] as? Number)?.toFloat() ?: 8f,
                            trackRange = 4f..20f,
                        )
                        LaunchedEffect(count.value) {
                            step.params["challenges"] = count.value.roundToInt()
                        }
                        LaunchedEffect(consec.value) {
                            step.params["consecFrames"] = consec.value.roundToInt()
                        }
                        Text(stringResource(R.string.cfg_challenges, count.value.roundToInt()))
                        Slider(
                            state = count,
                            onValueChange = { count.value = it.roundToInt().toFloat() },
                        )
                        Text(stringResource(R.string.cfg_hold_frames, consec.value.roundToInt()))
                        Slider(
                            state = consec,
                            onValueChange = { consec.value = it.roundToInt().toFloat() },
                        )
                    }
                    "dance", "seated" -> {
                        val duration = rememberSliderState(
                            value = (step.params["durationSec"] as? Number)?.toFloat() ?: 30f,
                            trackRange = 10f..120f,
                        )
                        val timeout = rememberSliderState(
                            value = (step.params["timeoutSec"] as? Number)?.toFloat() ?: 300f,
                            trackRange = 60f..600f,
                        )
                        LaunchedEffect(duration.value) {
                            step.params["durationSec"] = duration.value.roundToInt()
                        }
                        LaunchedEffect(timeout.value) {
                            step.params["timeoutSec"] = timeout.value.roundToInt()
                        }
                        Text(stringResource(R.string.cfg_movement_required, duration.value.roundToInt()))
                        Slider(
                            state = duration,
                            onValueChange = { duration.value = it.roundToInt().toFloat() },
                        )
                        Text(stringResource(R.string.cfg_time_limit, timeout.value.roundToInt()))
                        Slider(
                            state = timeout,
                            onValueChange = { timeout.value = it.roundToInt().toFloat() },
                        )
                    }
                    else -> Text(stringResource(R.string.cfg_no_options))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
        },
    )
}
