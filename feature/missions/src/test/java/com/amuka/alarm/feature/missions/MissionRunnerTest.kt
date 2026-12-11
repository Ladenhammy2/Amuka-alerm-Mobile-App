package com.amuka.alarm.feature.missions

import com.amuka.alarm.core.data.local.RoutineStepEntity
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeMission(
    override val type: String,
    private val result: MissionResult = MissionResult.Passed,
) : Mission {
    var ran = false
    override suspend fun run(ctx: MissionContext): MissionResult {
        ran = true
        ctx.reportProgress(1f)
        return result
    }
}

private fun step(id: Long, type: String, params: String? = null) =
    RoutineStepEntity(
        stepId = id,
        routineId = 1,
        position = id.toInt(),
        type = type,
        paramsJson = params,
    )

class MissionRunnerTest {

    @Test
    fun `runs steps in order and reports Done`() = runBlocking {
        val a = FakeMission("a")
        val b = FakeMission("b")
        val runner = MissionRunner(MissionRegistry().register(a).register(b))

        val result = runner.run(1, listOf(step(1, "a"), step(2, "b")))

        assertTrue(result is MissionResult.Passed)
        assertTrue(a.ran && b.ran)
        assertEquals(MissionRunner.State.Done, runner.state.value)
    }

    @Test
    fun `failure with no fallback configured reports step index`() = runBlocking {
        val a = FakeMission("a", MissionResult.Failed("nope"))
        val b = FakeMission("b")
        val runner = MissionRunner(MissionRegistry().register(a).register(b))

        val result = runner.run(
            1,
            listOf(step(1, "a"), step(2, "b")),
            fallbackSteps = emptyList(),
        )

        assertEquals(MissionResult.Failed("nope"), result)
        assertTrue(!b.ran)
        assertEquals(MissionRunner.State.Failed(0, "a", "nope"), runner.state.value)
    }

    @Test
    fun `primary failure routes to fallback chain and reports Fallback`() = runBlocking {
        val a = FakeMission("a", MissionResult.Failed("nope"))
        val math = FakeMission("math")
        val runner = MissionRunner(MissionRegistry().register(a).register(math))

        val result = runner.run(
            1,
            listOf(step(1, "a")),
            fallbackSteps = listOf(step(9, "math")),
        )

        assertEquals(MissionResult.Fallback, result)
        assertTrue(math.ran)
        assertEquals(MissionRunner.State.Done, runner.state.value)
    }

    @Test
    fun `unavailable mission routes to fallback`() = runBlocking {
        val cam = FakeMission("face", MissionResult.Unavailable("camera_busy"))
        val math = FakeMission("math")
        val runner = MissionRunner(MissionRegistry().register(cam).register(math))

        val result = runner.run(
            1,
            listOf(step(1, "face")),
            fallbackSteps = listOf(step(9, "math")),
        )

        assertEquals(MissionResult.Fallback, result)
    }

    @Test
    fun `unknown mission with no fallback reports terminal failure`() = runBlocking {
        val runner = MissionRunner(MissionRegistry())
        val result = runner.run(
            1,
            listOf(step(1, "ghost")),
            fallbackSteps = emptyList(),
        )
        assertEquals(MissionResult.Unavailable("unknown_mission:ghost"), result)
    }

    @Test
    fun `step timeout fails the step`() = runBlocking {
        val hanging = object : Mission {
            override val type = "hang"
            override suspend fun run(ctx: MissionContext): MissionResult = ctx.awaitInput().let {
                MissionResult.Passed
            }
        }
        val runner = MissionRunner(MissionRegistry().register(hanging))

        val result = runner.run(
            1,
            listOf(step(1, "hang", """{"timeoutSec":0}""")),
            fallbackSteps = emptyList(),
        )

        assertEquals(MissionResult.Failed("timeout"), result)
    }

    @Test
    fun `global ceiling expired fails before running steps`() = runBlocking {
        val a = FakeMission("a")
        val runner = MissionRunner(MissionRegistry().register(a))

        val result = runner.run(
            1,
            listOf(step(1, "a")),
            ceilingDeadlineMs = 0L,
            fallbackSteps = emptyList(),
        )

        assertEquals(MissionResult.Failed("ceiling"), result)
        assertTrue(!a.ran)
    }

    @Test
    fun `exposes context so ui can submit input`() = runBlocking {
        val echo = object : Mission {
            override val type = "echo"
            override suspend fun run(ctx: MissionContext): MissionResult {
                return if (ctx.awaitInput() == "ok") MissionResult.Passed
                else MissionResult.Failed("bad_input")
            }
        }
        val runner = MissionRunner(MissionRegistry().register(echo))
        val job = launch {
            runner.run(1, listOf(step(1, "echo")), fallbackSteps = emptyList())
        }
        kotlinx.coroutines.yield()
        runner.currentContext!!.submit("ok")
        job.join()
        assertEquals(MissionRunner.State.Done, runner.state.value)
    }

    @Test
    fun `requestFallback wakes awaiting mission and ends run`() = runBlocking {
        val echo = object : Mission {
            override val type = "echo"
            override suspend fun run(ctx: MissionContext): MissionResult =
                if (ctx.awaitInput() == MissionContext.FALLBACK_INPUT) MissionResult.Fallback
                else MissionResult.Failed("bad_input")
        }
        val runner = MissionRunner(MissionRegistry().register(echo))
        val job = launch {
            runner.run(1, listOf(step(1, "echo")), fallbackSteps = emptyList())
        }
        kotlinx.coroutines.yield()
        runner.currentContext!!.requestFallback()
        job.join()
        assertEquals(MissionRunner.State.Done, runner.state.value)
    }
}
