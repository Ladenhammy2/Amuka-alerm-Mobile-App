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

private fun step(id: Long, type: String) =
    RoutineStepEntity(stepId = id, routineId = 1, position = id.toInt(), type = type)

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
    fun `stops on first failure and reports step index`() = runBlocking {
        val a = FakeMission("a", MissionResult.Failed("nope"))
        val b = FakeMission("b")
        val runner = MissionRunner(MissionRegistry().register(a).register(b))

        val result = runner.run(1, listOf(step(1, "a"), step(2, "b")))

        assertEquals(MissionResult.Failed("nope"), result)
        assertTrue(!b.ran)
        assertEquals(MissionRunner.State.Failed(0, "a", "nope"), runner.state.value)
    }

    @Test
    fun `unknown mission type fails fast`() = runBlocking {
        val runner = MissionRunner(MissionRegistry())
        val result = runner.run(1, listOf(step(1, "ghost")))
        assertEquals(MissionResult.Failed("unknown_mission:ghost"), result)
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
        val job = launch { runner.run(1, listOf(step(1, "echo"))) }
        kotlinx.coroutines.yield()
        runner.currentContext!!.submit("ok")
        job.join()
        assertEquals(MissionRunner.State.Done, runner.state.value)
    }
}
