package com.amuka.alarm.feature.missions

import com.amuka.alarm.core.data.local.AlarmOutcome
import com.amuka.alarm.core.data.local.RoutineStepEntity
import com.amuka.alarm.core.data.local.RunState
import com.amuka.alarm.core.data.repository.AlarmRepository
import com.amuka.alarm.core.data.repository.RunRepository
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Executes a routine's steps in order and persists progress to alarm_run so
 * the watchdog can resume after process death (T-0601/T-0602).
 *
 * Failure semantics (REQ-043, REQ-046, AMB-01): a step that fails, times out
 * (params "timeoutSec", default 180 s), returns Fallback ("I can't do this
 * now") or Unavailable (sensor/camera/model gone) re-routes to the fallback
 * chain once — the alarm can never hard-block. The global ceiling
 * [ceilingDeadlineMs] (= ring start + emergencyOffMinutes) bounds everything.
 *
 * Terminal outcomes: Passed → COMPLETED event; a chain finished via the
 * fallback task → MissionResult.Fallback + FALLBACK event. A failed fallback
 * returns Failed and leaves the run open — the ring keeps going until the
 * service ceiling or the user's emergency control ends it.
 */
class MissionRunner(
    private val registry: MissionRegistry,
    private val runs: RunRepository? = null,
    private val events: AlarmRepository? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    sealed interface State {
        data object Idle : State
        data class AtStep(
            val index: Int,
            val total: Int,
            val type: String,
            val progress: Float,
        ) : State
        /** Transient: primary chain gave way, backup task is starting. */
        data class Fallback(val reason: String) : State
        data object Done : State
        data class Failed(val index: Int, val type: String, val reason: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    /** Context of the in-flight step — UI calls submit()/requestFallback() on it. */
    var currentContext: MissionContext? = null
        private set

    /** Ordered step types of the active chain — drives the ring-screen preview (T-0205). */
    var stepPlan: List<String> = emptyList()
        private set

    suspend fun run(
        runId: Long,
        steps: List<RoutineStepEntity>,
        alarmId: Long = -1L,
        ceilingDeadlineMs: Long = Long.MAX_VALUE,
        fallbackSteps: List<RoutineStepEntity> = DEFAULT_FALLBACK_STEPS,
    ): MissionResult {
        var stepsDone = 0
        var failState: State.Failed? = null
        stepPlan = steps.map { it.type }
        var result = executeChain(
            runId, steps, ceilingDeadlineMs,
            baseIndex = 0, total = steps.size,
            onStepPassed = { stepsDone++ },
            onStepFailed = { i, type, reason -> failState = State.Failed(i, type, reason) },
        )

        if (result !is MissionResult.Passed && fallbackSteps.isNotEmpty()) {
            _state.value = State.Fallback(result.reason())
            stepPlan = stepPlan + fallbackSteps.map { it.type }
            result = executeChain(
                runId, fallbackSteps, ceilingDeadlineMs,
                baseIndex = steps.size, total = steps.size + fallbackSteps.size,
                onStepPassed = {},
                onStepFailed = { i, type, reason -> failState = State.Failed(i, type, reason) },
            )
            if (result is MissionResult.Passed) result = MissionResult.Fallback
        }

        currentContext = null
        when (result) {
            is MissionResult.Passed -> terminate(runId, alarmId, AlarmOutcome.COMPLETED, stepsDone)
            is MissionResult.Fallback -> terminate(runId, alarmId, AlarmOutcome.FALLBACK, stepsDone)
            else -> {
                // Ring continues — service ceiling / emergency control ends the run.
                failState?.let { _state.value = it }
            }
        }
        return result
    }

    private suspend fun terminate(
        runId: Long,
        alarmId: Long,
        outcome: AlarmOutcome,
        stepsDone: Int,
    ) {
        _state.value = State.Done
        runs?.finish(runId)
        if (alarmId > 0) {
            events?.completeLatest(alarmId, outcome, stepsDone, durationMs(runId))
        }
    }

    private suspend fun durationMs(runId: Long): Long? =
        runs?.byId(runId)?.startedAt?.let { clock() - it }

    private suspend fun executeChain(
        runId: Long,
        steps: List<RoutineStepEntity>,
        ceilingDeadlineMs: Long,
        baseIndex: Int,
        total: Int,
        onStepPassed: () -> Unit,
        onStepFailed: (index: Int, type: String, reason: String) -> Unit,
    ): MissionResult {
        steps.forEachIndexed { i, step ->
            val mission = registry.forType(step.type)
                ?: return MissionResult.Unavailable("unknown_mission:${step.type}")
            val params = MissionParams.parse(step.paramsJson)
            val ctx = MissionContext(params)
            currentContext = ctx
            val index = baseIndex + i
            _state.value = State.AtStep(index, total, step.type, 0f)
            runs?.transition(runId, RunState.MISSION, index)

            val remaining = ceilingDeadlineMs - clock()
            if (remaining <= 0) return MissionResult.Failed("ceiling")
            val stepTimeoutMs = params.int("timeoutSec", DEFAULT_STEP_TIMEOUT_SEC) * 1000L

            val result = coroutineScope {
                val progressJob = launch {
                    ctx.progress.collectLatest { p ->
                        _state.value = State.AtStep(index, total, step.type, p)
                    }
                }
                try {
                    withTimeoutOrNull(minOf(stepTimeoutMs, remaining)) { mission.run(ctx) }
                        ?: MissionResult.Failed("timeout")
                } finally {
                    progressJob.cancel()
                }
            }

            when (result) {
                is MissionResult.Passed -> onStepPassed()
                else -> {
                    onStepFailed(index, step.type, result.reason())
                    return result
                }
            }
        }
        return MissionResult.Passed
    }

    private fun MissionResult.reason(): String = when (this) {
        is MissionResult.Failed -> reason
        is MissionResult.Unavailable -> reason
        MissionResult.Fallback -> "user_requested"
        MissionResult.Passed -> ""
    }

    companion object {
        const val DEFAULT_STEP_TIMEOUT_SEC = 180

        /** REQ-044 backup task: 3 medium math problems (never counts toward limits). */
        val DEFAULT_FALLBACK_STEPS = listOf(
            RoutineStepEntity(
                routineId = -1,
                position = 0,
                type = "math",
                paramsJson = """{"problems":3,"difficulty":"medium","timeoutSec":180}""",
            ),
        )
    }
}
