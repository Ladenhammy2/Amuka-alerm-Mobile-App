package com.amuka.alarm.feature.missions

import com.amuka.alarm.core.data.local.RoutineStepEntity
import com.amuka.alarm.core.data.local.RunState
import com.amuka.alarm.core.data.repository.RunRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope

/**
 * Executes a routine's steps in order and persists progress to alarm_run so
 * the watchdog can resume after process death (T-0601).
 */
class MissionRunner(
    private val registry: MissionRegistry,
    private val runs: RunRepository? = null,
) {
    sealed interface State {
        data object Idle : State
        data class AtStep(
            val index: Int,
            val total: Int,
            val type: String,
            val progress: Float,
        ) : State
        data object Done : State
        data class Failed(val index: Int, val type: String, val reason: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    /** Context of the in-flight step — UI calls submit() on it. */
    var currentContext: MissionContext? = null
        private set

    suspend fun run(runId: Long, steps: List<RoutineStepEntity>): MissionResult {
        steps.forEachIndexed { index, step ->
            val mission = registry.forType(step.type)
                ?: return MissionResult.Failed("unknown_mission:${step.type}")

            val ctx = MissionContext(MissionParams.parse(step.paramsJson))
            currentContext = ctx
            _state.value = State.AtStep(index, steps.size, step.type, 0f)
            runs?.transition(runId, RunState.MISSION, index)

            val result = coroutineScope {
                val progressJob = launch {
                    ctx.progress.collectLatest { p ->
                        _state.value = State.AtStep(index, steps.size, step.type, p)
                    }
                }
                try {
                    mission.run(ctx)
                } finally {
                    progressJob.cancel()
                }
            }

            when (result) {
                is MissionResult.Passed -> Unit
                is MissionResult.Failed -> {
                    _state.value = State.Failed(index, step.type, result.reason)
                    return result
                }
            }
        }
        currentContext = null
        _state.value = State.Done
        runs?.finish(runId)
        return MissionResult.Passed
    }
}
