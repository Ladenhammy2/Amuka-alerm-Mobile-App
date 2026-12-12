package com.amuka.alarm.feature.missions.vision.pose

import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionParams
import com.amuka.alarm.feature.missions.MissionResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun landmarks(
    base: Pair<Float, Float> = 0.5f to 0.5f,
    torso: Float = 100f,
    likelihood: Float = 0.9f,
    jitter: Map<String, Pair<Float, Float>> = emptyMap(),
): Map<String, PosePoint> {
    // Torso ~100px between shoulders (y) and hips (y+100); joints at rest.
    val (cx, cy) = base
    fun p(dx: Float, dy: Float, joint: String) =
        jitter[joint]?.let { PosePoint(cx + dx + it.first, cy + dy + it.second, likelihood) }
            ?: PosePoint(cx + dx, cy + dy, likelihood)
    return mapOf(
        PoseJoints.LEFT_SHOULDER to p(-30f, 0f, PoseJoints.LEFT_SHOULDER),
        PoseJoints.RIGHT_SHOULDER to p(30f, 0f, PoseJoints.RIGHT_SHOULDER),
        PoseJoints.LEFT_ELBOW to p(-40f, 40f, PoseJoints.LEFT_ELBOW),
        PoseJoints.RIGHT_ELBOW to p(40f, 40f, PoseJoints.RIGHT_ELBOW),
        PoseJoints.LEFT_WRIST to p(-45f, 80f, PoseJoints.LEFT_WRIST),
        PoseJoints.RIGHT_WRIST to p(45f, 80f, PoseJoints.RIGHT_WRIST),
        PoseJoints.LEFT_HIP to p(-20f, torso, PoseJoints.LEFT_HIP),
        PoseJoints.RIGHT_HIP to p(20f, torso, PoseJoints.RIGHT_HIP),
        PoseJoints.LEFT_KNEE to p(-22f, torso + 60f, PoseJoints.LEFT_KNEE),
        PoseJoints.RIGHT_KNEE to p(22f, torso + 60f, PoseJoints.RIGHT_KNEE),
        PoseJoints.LEFT_ANKLE to p(-24f, torso + 120f, PoseJoints.LEFT_ANKLE),
        PoseJoints.RIGHT_ANKLE to p(24f, torso + 120f, PoseJoints.RIGHT_ANKLE),
    )
}

class DanceScorerTest {

    private fun frameAt(ms: Long, vararg jitters: Pair<String, Pair<Float, Float>>) =
        PoseFrame(ms, landmarks(jitter = jitters.toMap()))

    @Test
    fun `still body is not active`() {
        val s = DanceScorer()
        repeat(10) { s.update(frameAt(it * 50L)) }
        assertEquals(0, s.activeMs)
    }

    @Test
    fun `arms and legs swinging counts active time`() {
        val s = DanceScorer()
        var active = 0
        // Alternate limbs up/down by ~30px each 50ms frame → residual >> ENERGY_MIN
        repeat(60) { i ->
            val dir = if (i % 2 == 0) 30f else -30f
            val tick = s.update(
                frameAt(
                    i * 50L,
                    PoseJoints.LEFT_WRIST to (0f to dir),
                    PoseJoints.RIGHT_WRIST to (0f to dir),
                    PoseJoints.LEFT_ANKLE to (0f to -dir),
                    PoseJoints.RIGHT_ANKLE to (0f to -dir),
                ),
            )
            if (tick.active) active++
        }
        assertTrue("expected most frames active, got $active/60", active > 30)
        assertTrue(s.activeMs > 0)
    }

    @Test
    fun `arms-only movement does not count`() {
        val s = DanceScorer()
        var active = 0
        repeat(40) { i ->
            val dir = if (i % 2 == 0) 40f else -40f
            if (s.update(
                    frameAt(
                        i * 50L,
                        PoseJoints.LEFT_WRIST to (0f to dir),
                        PoseJoints.RIGHT_WRIST to (0f to dir),
                    ),
                ).active
            ) {
                active++
            }
        }
        assertEquals(0, active)
    }

    @Test
    fun `whole-frame translation is rejected`() {
        val s = DanceScorer()
        var active = 0
        // Every joint shifts identically — phone shake / video replay.
        repeat(40) { i ->
            val shift = (i % 2) * 40f
            val marks = landmarks(base = 0.5f + shift / 1000f to 0.5f + shift / 1000f)
                .mapValues { it.value.copy(x = it.value.x + shift, y = it.value.y + shift) }
            if (s.update(PoseFrame(i * 50L, marks)).active) active++
        }
        assertEquals(0, active)
    }

    @Test
    fun `partial body reports need-full-body and scores nothing`() {
        val s = DanceScorer()
        val partial = landmarks(likelihood = 0.3f)
        val tick = s.update(PoseFrame(0, partial))
        assertTrue(!tick.fullBody)
        assertTrue(!tick.active)
        assertEquals(0, s.activeMs)
    }
}

class DanceMissionTest {

    private class FakeSource(private val frames: List<PoseFrame>) : PoseScanSource {
        override fun poses(): Flow<PoseFrame> = flowOf(*frames.toTypedArray())
    }

    private fun ctx(params: Map<String, Any?> = emptyMap()) =
        MissionContext(MissionParams(params))

    @Test
    fun `passes once enough active movement accumulates`() = runTest {
        val frames = (0 until 200).map { i ->
            val dir = if (i % 2 == 0) 30f else -30f
            PoseFrame(
                i * 50L,
                landmarks(
                    jitter = mapOf(
                        PoseJoints.LEFT_WRIST to (0f to dir),
                        PoseJoints.RIGHT_WRIST to (0f to dir),
                        PoseJoints.LEFT_ANKLE to (0f to -dir),
                        PoseJoints.RIGHT_ANKLE to (0f to -dir),
                    ),
                ),
            )
        }
        val mission = DanceMission(FakeSource(frames))
        // 6s of active time needed (param floor is 5s); ~200 frames ≈ 10s
        val result = mission.run(ctx(mapOf("durationSec" to 6)))
        assertEquals(MissionResult.Passed, result)
    }

    @Test
    fun `times out when user stays still`() = runTest {
        val src = object : PoseScanSource {
            override fun poses(): Flow<PoseFrame> = flow {
                var t = 0L
                while (true) {
                    emit(PoseFrame(t, landmarks()))
                    t += 50
                    kotlinx.coroutines.delay(50)
                }
            }
        }
        val mission = DanceMission(src)
        val result = mission.run(ctx(mapOf("timeoutSec" to 30, "durationSec" to 30)))
        assertTrue(result is MissionResult.Failed)
    }

    @Test
    fun `no camera permission is unavailable`() = runTest {
        val mission = DanceMission(FakeSource(emptyList()), hasPermission = { false })
        assertEquals(MissionResult.Unavailable("camera_permission"), mission.run(ctx()))
    }

    @Test
    fun `fallback request returns Fallback`() = runTest {
        val src = object : PoseScanSource {
            val poses = MutableSharedFlow<PoseFrame>()
            override fun poses() = poses
        }
        val mission = DanceMission(src)
        val c = ctx()
        val job = launch { c.requestFallback() }
        val result = mission.run(c)
        job.join()
        assertEquals(MissionResult.Fallback, result)
    }
}
