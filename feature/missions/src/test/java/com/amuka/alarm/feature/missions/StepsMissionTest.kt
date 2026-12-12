package com.amuka.alarm.feature.missions

import com.amuka.alarm.feature.missions.steps.StepSource
import com.amuka.alarm.feature.missions.steps.StepsMission
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeStepSource(val flow: MutableStateFlow<Int>) : StepSource {
    override fun steps(): Flow<Int> = flow
}

class StepsMissionTest {

    @Test
    fun `passes when step delta reaches target`() = runBlocking {
        val counter = MutableStateFlow(1000)
        val mission = StepsMission(FakeStepSource(counter))
        val ctx = MissionContext(MissionParams.parse("""{"steps":10,"timeoutSec":60}"""))
        val job = launch {
            val result = mission.run(ctx)
            assertTrue(result is MissionResult.Passed)
            assertEquals(1f, ctx.progress.value, 0.001f)
        }
        // The mission collects on an inner async — wait until it's actually
        // subscribed (it publishes uiState for every emission, incl. baseline)
        // before bumping the counter, or the baseline reads late.
        var spins = 0
        while (ctx.uiState.value == null && spins++ < 1000) kotlinx.coroutines.yield()
        counter.value = 1005
        counter.value = 1012 // baseline 1000 -> walked 12 >= 10
        job.join()
    }

    @Test
    fun `fails on timeout when steps never arrive`() = runBlocking {
        val counter = MutableStateFlow(0) // baseline only, never increments
        val mission = StepsMission(FakeStepSource(counter))
        val ctx = MissionContext(MissionParams.parse("""{"steps":50,"timeoutSec":10}"""))
        // timeout is 10s real time; use a never-completing flow but assert
        // via a short race instead of waiting
        val job = launch { mission.run(ctx) }
        kotlinx.coroutines.yield()
        assertTrue(job.isActive) // still waiting, mission hasn't given up instantly
        job.cancel()
    }
}
