package com.amuka.alarm.feature.missions.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.amuka.alarm.core.designsystem.components.SecondaryButton
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionParams
import com.amuka.alarm.feature.missions.MissionResult
import com.amuka.alarm.feature.missions.MissionRunner
import com.amuka.alarm.feature.missions.R
import com.amuka.alarm.feature.missions.math.MathMission
import kotlinx.coroutines.launch

/**
 * Routes MissionRunner.state to the right mission screen (T-0601 host).
 * onDone: chain completed — caller stops the ring. onEmergency: user bails.
 * stringResource(R.string.ring_cant_do) (REQ-093 affordance) + emergency control stay visible
 * on every mission screen per GAP-22.
 *
 * [extraScreens] maps step types to screens living in modules this one can't
 * see (e.g. camera missions in :feature:missions-vision).
 */
@Composable
fun MissionHost(
    runner: MissionRunner,
    onDone: () -> Unit,
    onEmergency: () -> Unit,
    modifier: Modifier = Modifier,
    alarmLabel: String = "ALARM",
    alarmTime: String = "",
    extraScreens: Map<String, @Composable (MissionContext, Modifier) -> Unit> = emptyMap(),
    announce: (String) -> Unit = {},
) {
    val state by runner.state.collectAsState()
    val ctx = runner.currentContext
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var confirmEmergency by remember { mutableStateOf(false) }

    // Emergency dismiss is gated behind 5 math problems — regardless of the
    // alarm's own routine (per product ask). The challenge runs as a real
    // MathMission so keypad/locale/attempts behave identically.
    var emergencyCtx by remember { mutableStateOf<MissionContext?>(null) }
    var emergencyFailed by remember { mutableStateOf(false) }
    var emergencyJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun startEmergencyMath() {
        emergencyJob?.cancel()
        val gate = MissionContext(
            MissionParams(
                mapOf("problems" to 5, "difficulty" to "medium", "maxAttempts" to 3),
            ),
        )
        emergencyCtx = gate
        emergencyFailed = false
        emergencyJob = scope.launch {
            when (MathMission().run(gate)) {
                MissionResult.Passed -> onEmergency()
                else -> emergencyFailed = true
            }
        }
    }

    // T-1401: haptic on transitions + announce step changes (TTS hook).
    // Announcement text is resolved in composition so step names localize.
    val announcement: String? = when (val s = state) {
        is MissionRunner.State.AtStep -> stringResource(
            R.string.tts_step_fmt, s.index + 1, s.total, stepTypeName(s.type),
        )
        is MissionRunner.State.Fallback -> stringResource(R.string.tts_switching)
        is MissionRunner.State.Failed -> stringResource(R.string.tts_failed)
        else -> null
    }
    LaunchedEffect(announcement) { announcement?.let { announce(it) } }
    LaunchedEffect(state) {
        when (state) {
            is MissionRunner.State.AtStep ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            is MissionRunner.State.Fallback, is MissionRunner.State.Failed ->
                haptics.performHapticFeedback(HapticFeedbackType.Reject)
            else -> {}
        }
    }

    if (confirmEmergency) {
        AlertDialog(
            onDismissRequest = { confirmEmergency = false },
            title = { Text(stringResource(R.string.ring_emergency_confirm_title)) },
            text = { Text(stringResource(R.string.ring_emergency_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmergency = false
                    startEmergencyMath()
                }) { Text(stringResource(R.string.ring_dismiss_alarm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmergency = false }) { Text(stringResource(R.string.ring_keep_going)) }
            },
        )
    }

    // Math gate replaces the whole ring UI until solved or abandoned.
    emergencyCtx?.let { gate ->
        Surface(modifier = modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text(
                    stringResource(R.string.ring_emergency_math_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                if (emergencyFailed) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.ring_emergency_math_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
                MathMissionScreen(gate, Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (emergencyFailed) {
                        SecondaryButton(
                            stringResource(R.string.ring_emergency_try_again),
                            onClick = { startEmergencyMath() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SecondaryButton(
                        stringResource(R.string.ring_back_to_missions),
                        onClick = {
                            emergencyJob?.cancel()
                            emergencyCtx = null
                            emergencyFailed = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        return
    }

    Surface(modifier = modifier.fillMaxSize()) {
        when (val s = state) {
            is MissionRunner.State.AtStep -> {
                Column(Modifier.fillMaxSize()) {
                    StepPreviewHeader(
                        label = alarmLabel,
                        time = alarmTime,
                        plan = runner.stepPlan,
                        index = s.index,
                        total = s.total,
                    )
                    LinearProgressIndicator(
                        progress = { (s.index + s.progress) / s.total },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .height(6.dp),
                    )
                    when (s.type) {
                        "math" -> ctx?.let { MathMissionScreen(it, Modifier.weight(1f)) }
                        "steps" -> ctx?.let { StepsMissionScreen(it, Modifier.weight(1f)) }
                        else -> {
                            val screen = extraScreens[s.type]
                            if (screen != null && ctx != null) {
                                screen(ctx, Modifier.weight(1f))
                            } else {
                                CenteredText(stringResource(R.string.mission_generic, s.type), Modifier.weight(1f))
                            }
                        }
                    }
                    BailBar(
                        onFallback = { runner.currentContext?.requestFallback() },
                        onEmergency = { confirmEmergency = true },
                    )
                }
            }
            is MissionRunner.State.Fallback -> {
                Column(Modifier.fillMaxSize()) {
                    CenteredText(stringResource(R.string.ring_switching_backup), Modifier.weight(1f))
                    BailBar(
                        onFallback = { runner.currentContext?.requestFallback() },
                        onEmergency = { confirmEmergency = true },
                    )
                }
            }
            is MissionRunner.State.Failed -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(stringResource(R.string.ring_mission_failed), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.ring_mission_failed_reason, s.type, s.reason),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(32.dp))
                SecondaryButton(stringResource(R.string.ring_emergency_dismiss), onClick = { confirmEmergency = true })
            }
            MissionRunner.State.Done -> {
                LaunchedEffect(Unit) { onDone() }
                CenteredText(stringResource(R.string.ring_done))
            }
            MissionRunner.State.Idle -> CenteredText(stringResource(R.string.ring_preparing))
        }
    }
}

/**
 * T-0205 ring shell header: "ALARM – {label}", big time, "Finish N steps"
 * counter, and the ordered step preview — current step highlighted,
 * completed steps dimmed, upcoming steps as "Then …" chips (REQ-044).
 */
@Composable
private fun StepPreviewHeader(
    label: String,
    time: String,
    plan: List<String>,
    index: Int,
    total: Int,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.ring_alarm_label, label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            if (time.isNotEmpty()) {
                Text(time, style = MaterialTheme.typography.displaySmall)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.ring_finish_steps, (total - index).coerceAtLeast(0)),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (plan.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                plan.forEachIndexed { i, type ->
                    val (bg, fg) = when {
                        i < index -> MaterialTheme.colorScheme.surfaceVariant to
                            MaterialTheme.colorScheme.onSurfaceVariant
                        i == index -> MaterialTheme.colorScheme.primaryContainer to
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.surface to
                            MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val stepState = when {
                        i < index -> stringResource(R.string.ring_step_state_done)
                        i == index -> stringResource(R.string.ring_step_state_current)
                        else -> stringResource(R.string.ring_step_state_upcoming)
                    }
                    Surface(
                        color = bg,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.semantics { stateDescription = stepState },
                    ) {
                        Text(
                            text = stringResource(R.string.step_row_fmt, i + 1, stepTypeName(type)),
                            style = MaterialTheme.typography.labelSmall,
                            color = fg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BailBar(onFallback: () -> Unit, onEmergency: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SecondaryButton(
            stringResource(R.string.ring_cant_do),
            onClick = onFallback,
            modifier = Modifier.weight(1f),
        )
        SecondaryButton(
            stringResource(R.string.ring_emergency_dismiss),
            onClick = onEmergency,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun stepTypeName(type: String): String = when (type) {
    "math" -> stringResource(R.string.step_type_math)
    "steps" -> stringResource(R.string.step_type_steps)
    "qr" -> stringResource(R.string.step_type_qr)
    "face" -> stringResource(R.string.step_type_face)
    "dance" -> stringResource(R.string.step_type_dance)
    "seated" -> stringResource(R.string.step_type_seated)
    else -> type
}

@Composable
private fun CenteredText(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, style = MaterialTheme.typography.headlineMedium)
    }
}
