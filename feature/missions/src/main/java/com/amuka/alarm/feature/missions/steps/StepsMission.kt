package com.amuka.alarm.feature.missions.steps

import com.amuka.alarm.feature.missions.Mission
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Steps mission (T-0603): take N real steps. params:
 *   steps      — target count, default 30
 *   timeoutSec — give up after this long, default 300
 *
 * TYPE_STEP_COUNTER is cumulative-since-boot, so the mission measures a
 * delta from the first reading (baseline), not the absolute value.
 */
/** UI model published while counting. */
data class StepsUiState(val walked: Int, val target: Int)

class StepsMission(private val source: StepSource) : Mission {

    override val type = "steps"

    override suspend fun run(ctx: MissionContext): MissionResult {
        val target = ctx.params.int("steps", 30).coerceIn(1, 10_000)
        val timeoutMs = ctx.params.int("timeoutSec", 300).coerceAtLeast(10) * 1000L

        val done = try {
            withTimeoutOrNull(timeoutMs) {
                val flow = source.steps()
                val baseline = flow.first()
                flow.first { cumulative ->
                    val walked = (cumulative - baseline).coerceAtLeast(0)
                    ctx.reportProgress(walked.toFloat() / target)
                    ctx.publish(StepsUiState(walked, target))
                    walked >= target
                }
                true
            } ?: false
        } catch (e: NoSuchElementException) {
            false // flow ended before target reached
        }

        return if (done) MissionResult.Passed else MissionResult.Failed("steps_timeout")
    }
}
