package com.amuka.alarm.feature.missions.vision.pose

import com.amuka.alarm.feature.missions.Mission
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** UI model published while dancing. */
data class DanceUiState(
    /** Rolling movement energy, torso-lengths per second. */
    val energy: Float = 0f,
    /** Energy floor for "active" frames. */
    val energyMin: Float = DanceScorer.ENERGY_MIN,
    /** Accumulated qualifying movement so far. */
    val activeMs: Long = 0,
    /** Active movement required to pass (REQ-063). */
    val needMs: Long = 30_000,
    /** Not all joints visible — "step back" prompt (REQ-061). */
    val needFullBody: Boolean = false,
    /** Latest landmarks for the skeleton overlay (normalized 0..1 coords). */
    val landmarks: Map<String, PosePoint>? = null,
)

/**
 * Dance mission (T-0706): move with both arms and legs for [needMs] of
 * accumulated active time. Scoring is delegated to [DanceScorer] so the
 * mission stays unit-testable. params:
 *   timeoutSec  — give up after this long, default 300
 *   durationSec — required active-movement seconds, default 30 (REQ-063)
 */
class DanceMission(
    private val source: PoseScanSource,
    private val hasPermission: () -> Boolean = { true },
    private val scorerFactory: () -> DanceScorer = ::DanceScorer,
    private val typeName: String = "dance",
) : Mission {

    override val type = typeName

    override suspend fun run(ctx: MissionContext): MissionResult = coroutineScope {
        if (!hasPermission()) return@coroutineScope MissionResult.Unavailable("camera_permission")
        val timeoutMs = ctx.params.int("timeoutSec", 300).coerceAtLeast(30) * 1000L
        val needMs = ctx.params.int("durationSec", 30).coerceAtLeast(5) * 1000L

        val dancing = async {
            try {
                withTimeoutOrNull(timeoutMs) {
                    val scorer = scorerFactory()
                    ctx.publish(DanceUiState(energyMin = scorer.energyMin, needMs = needMs))
                    source.poses().first { frame ->
                        val tick = scorer.update(frame)
                        ctx.reportProgress(
                            (tick.activeMs.toFloat() / needMs).coerceAtMost(1f),
                        )
                        ctx.publish(
                            DanceUiState(
                                energy = tick.energy,
                                energyMin = scorer.energyMin,
                                activeMs = tick.activeMs,
                                needMs = needMs,
                                needFullBody = !tick.fullBody,
                                landmarks = frame.landmarks,
                            ),
                        )
                        tick.activeMs >= needMs
                    }
                    MissionResult.Passed
                } ?: MissionResult.Failed("dance_timeout")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                MissionResult.Unavailable("camera_fail")
            }
        }
        val bail = async {
            ctx.fallbackRequested.first { it }
            MissionResult.Fallback
        }

        val result = select {
            dancing.onAwait { it }
            bail.onAwait { it }
        }
        dancing.cancel()
        bail.cancel()
        result
    }
}
