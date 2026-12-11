package com.amuka.alarm.feature.missions.steps

import com.amuka.alarm.feature.missions.Mission
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** UI model published while counting. */
data class StepsUiState(val walked: Int, val target: Int)

/**
 * Steps mission (T-0603): take N real steps. params:
 *   steps      — target count, default 30
 *   timeoutSec — give up after this long, default 300
 *
 * TYPE_STEP_COUNTER is cumulative-since-boot, so the mission measures a
 * delta from the first reading (baseline), not the absolute value.
 * No counter on the device → Unavailable → runner falls back (REQ-046).
 * "I can't do this now" races the count via ctx.fallbackRequested.
 */
class StepsMission(private val source: StepSource) : Mission {

    override val type = "steps"

    override suspend fun run(ctx: MissionContext): MissionResult = coroutineScope {
        val target = ctx.params.int("steps", 30).coerceIn(1, 10_000)
        val timeoutMs = ctx.params.int("timeoutSec", 300).coerceAtLeast(10) * 1000L

        val counting = async {
            try {
                withTimeoutOrNull(timeoutMs) {
                    val flow = source.steps()
                    val baseline = flow.first()
                    flow.first { cumulative ->
                        val walked = (cumulative - baseline).coerceAtLeast(0)
                        ctx.reportProgress(walked.toFloat() / target)
                        ctx.publish(StepsUiState(walked, target))
                        walked >= target
                    }
                    MissionResult.Passed
                } ?: MissionResult.Failed("steps_timeout")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                MissionResult.Unavailable("no_step_counter")
            }
        }
        val bail = async {
            ctx.fallbackRequested.first { it }
            MissionResult.Fallback
        }

        val result = select {
            counting.onAwait { it }
            bail.onAwait { it }
        }
        counting.cancel()
        bail.cancel()
        result
    }
}
