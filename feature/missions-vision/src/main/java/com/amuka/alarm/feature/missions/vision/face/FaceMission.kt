package com.amuka.alarm.feature.missions.vision.face

import com.amuka.alarm.feature.missions.Mission
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** UI model published while the face challenges run. */
data class FaceUiState(
    val challenges: List<FaceChallenge>,
    /** Index of the challenge currently being attempted. */
    val currentIndex: Int = 0,
    /** Consecutive qualifying frames on the current challenge. */
    val streak: Int = 0,
    /** Consecutive frames required to pass a challenge (REQ-052). */
    val needed: Int = 8,
    /** Sustained low light detected — UI shows the helper + brightens. */
    val tooDark: Boolean = false,
)

/**
 * Face check mission (T-0705): randomized ≥2 challenges incl. ≥1 motion
 * (REQ-051/AMB-05), each needing [needed] consecutive qualifying frames
 * (REQ-052). Sustained dim light raises [FaceUiState.tooDark] so the screen
 * can brighten + prompt (REQ-055). params:
 *   timeoutSec    — give up after this long, default 180
 *   challenges    — number of challenges, default 2
 *   consecFrames  — consecutive qualifying frames per challenge, default 8
 *
 * Detection and liveness only — no frames or templates are stored (REQ-056).
 */
class FaceMission(
    private val source: FaceScanSource,
    private val hasPermission: () -> Boolean = { true },
    private val challenges: (count: Int) -> List<FaceChallenge> = FaceChallengeEvaluator::pick,
) : Mission {

    override val type = "face"

    override suspend fun run(ctx: MissionContext): MissionResult = coroutineScope {
        if (!hasPermission()) return@coroutineScope MissionResult.Unavailable("camera_permission")
        val timeoutMs = ctx.params.int("timeoutSec", 180).coerceAtLeast(10) * 1000L
        val needed = ctx.params.int("consecFrames", 8).coerceAtLeast(1)
        val set = challenges(ctx.params.int("challenges", 2).coerceIn(1, 3))

        val checking = async {
            try {
                withTimeoutOrNull(timeoutMs) {
                    var index = 0
                    var streak = 0
                    var darkStreak = 0
                    ctx.publish(FaceUiState(set, needed = needed))
                    source.frames().first { frame ->
                        darkStreak =
                            if (frame.luminance < FaceChallengeEvaluator.TOO_DARK_LUMA) {
                                darkStreak + 1
                            } else 0
                        val tooDark = darkStreak >= FaceChallengeEvaluator.TOO_DARK_FRAMES

                        val challenge = set[index]
                        streak = if (FaceChallengeEvaluator.qualifies(challenge, frame)) {
                            streak + 1
                        } else 0

                        if (streak >= needed) {
                            index++
                            streak = 0
                        }
                        ctx.reportProgress(
                            (index + streak.toFloat() / needed) / set.size,
                        )
                        ctx.publish(
                            FaceUiState(
                                set, index.coerceAtMost(set.lastIndex),
                                streak, needed, tooDark,
                            ),
                        )
                        index >= set.size
                    }
                    MissionResult.Passed
                } ?: MissionResult.Failed("face_timeout")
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
            checking.onAwait { it }
            bail.onAwait { it }
        }
        checking.cancel()
        bail.cancel()
        result
    }
}
