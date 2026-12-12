package com.amuka.alarm.feature.missions.vision.face

import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionParams
import com.amuka.alarm.feature.missions.MissionResult
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceChallengeEvaluatorTest {

    private fun frame(
        eulerY: Float = 0f,
        leftEye: Float = 1f,
        rightEye: Float = 1f,
        smile: Float = 0f,
        luma: Int = 200,
    ) = FaceFrame(
        detected = true, eulerY = eulerY, leftEyeOpen = leftEye,
        rightEyeOpen = rightEye, smiling = smile, luminance = luma,
    )

    @Test
    fun `head turn qualifies past 25 degrees`() {
        assertTrue(FaceChallengeEvaluator.qualifies(FaceChallenge.HEAD_TURN, frame(eulerY = 30f)))
        assertTrue(FaceChallengeEvaluator.qualifies(FaceChallenge.HEAD_TURN, frame(eulerY = -30f)))
        assertTrue(!FaceChallengeEvaluator.qualifies(FaceChallenge.HEAD_TURN, frame(eulerY = 10f)))
    }

    @Test
    fun `no face means nothing qualifies`() {
        val f = frame().copy(detected = false, eulerY = 60f, smiling = 1f)
        FaceChallenge.entries.forEach {
            assertTrue(!FaceChallengeEvaluator.qualifies(it, f))
        }
    }

    @Test
    fun `pick returns distinct challenges with at least one motion`() {
        repeat(50) {
            val set = FaceChallengeEvaluator.pick(2, Random(it))
            assertEquals(2, set.size)
            assertEquals(set.distinct().size, set.size)
            assertTrue(set.any { it.motion })
        }
    }

    @Test
    fun `pick of 3 covers all challenge types`() {
        val set = FaceChallengeEvaluator.pick(3, Random(1))
        assertEquals(FaceChallenge.entries.toSet(), set.toSet())
    }
}

class FaceMissionTest {

    private class FakeSource : FaceScanSource {
        val frames = MutableSharedFlow<FaceFrame>(extraBufferCapacity = 64)
        override fun frames(): Flow<FaceFrame> = frames
    }

    private fun ctx(params: Map<String, Any?> = emptyMap()) =
        MissionContext(MissionParams(params))

    private fun qualifying(challenge: FaceChallenge, streak: Int, luma: Int = 200) = flow {
        repeat(streak) {
            emit(
                when (challenge) {
                    FaceChallenge.HEAD_TURN -> FaceFrame(true, eulerY = 40f, luminance = luma)
                    FaceChallenge.SMILE -> FaceFrame(true, smiling = 0.9f, luminance = luma)
                    FaceChallenge.EYES_OPEN ->
                        FaceFrame(true, leftEyeOpen = 0.9f, rightEyeOpen = 0.9f, luminance = luma)
                },
            )
        }
    }

    @Test
    fun `passes after each challenge hits the consecutive-frame bar`() = runTest {
        val mission = FaceMission(
            source = object : FaceScanSource {
                override fun frames(): Flow<FaceFrame> = flow {
                    repeat(10) { emit(FaceFrame(true, smiling = 0.9f)) }
                    repeat(10) { emit(FaceFrame(true, eulerY = 40f)) }
                }
            },
            challenges = { listOf(FaceChallenge.SMILE, FaceChallenge.HEAD_TURN) },
        )
        val result = mission.run(ctx())
        assertEquals(MissionResult.Passed, result)
    }

    @Test
    fun `streak resets on a non-qualifying frame`() = runTest {
        val mission = FaceMission(
            source = object : FaceScanSource {
                override fun frames(): Flow<FaceFrame> = flow {
                    repeat(7) { emit(FaceFrame(true, smiling = 0.9f)) }
                    emit(FaceFrame(true, smiling = 0.1f)) // breaks the run
                    repeat(8) { emit(FaceFrame(true, smiling = 0.9f)) }
                    repeat(8) { emit(FaceFrame(true, eulerY = 40f)) }
                }
            },
            challenges = { listOf(FaceChallenge.SMILE, FaceChallenge.HEAD_TURN) },
        )
        assertEquals(MissionResult.Passed, mission.run(ctx()))
    }

    @Test
    fun `times out when the user never completes`() = runTest {
        val mission = FaceMission(
            source = object : FaceScanSource {
                override fun frames(): Flow<FaceFrame> = flow {
                    while (true) {
                        emit(FaceFrame(false))
                        kotlinx.coroutines.delay(100)
                    }
                }
            },
            challenges = { listOf(FaceChallenge.SMILE, FaceChallenge.HEAD_TURN) },
        )
        val result = mission.run(ctx(mapOf("timeoutSec" to 10)))
        assertTrue(result is MissionResult.Failed)
    }

    @Test
    fun `no camera permission is unavailable`() = runTest {
        val mission = FaceMission(
            source = FakeSource(),
            hasPermission = { false },
            challenges = { listOf(FaceChallenge.SMILE, FaceChallenge.HEAD_TURN) },
        )
        assertEquals(MissionResult.Unavailable("camera_permission"), mission.run(ctx()))
    }

    @Test
    fun `fallback request returns Fallback`() = runTest {
        val source = FakeSource()
        val mission = FaceMission(
            source = source,
            challenges = { listOf(FaceChallenge.SMILE, FaceChallenge.HEAD_TURN) },
        )
        val c = ctx()
        val job = launch {
            c.requestFallback()
        }
        val result = mission.run(c)
        job.join()
        assertEquals(MissionResult.Fallback, result)
    }
}
