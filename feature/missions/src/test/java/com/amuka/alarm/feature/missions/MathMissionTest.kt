package com.amuka.alarm.feature.missions

import com.amuka.alarm.feature.missions.math.MathMission
import kotlin.random.Random
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathMissionTest {

    @Test
    fun `generator respects count and answers are correct`() {
        val problems = MathMission.generate("medium", 5, Random(42))
        assertEquals(5, problems.size)
        problems.forEach { p ->
            val expected = when (p.op) {
                '+' -> p.a + p.b
                '-' -> p.a - p.b
                else -> p.a * p.b
            }
            assertEquals(expected, p.answer)
            if (p.op == '-') assertTrue(p.answer >= 0)
        }
    }

    @Test
    fun `mission passes when all answers correct`() = runBlocking {
        val mission = MathMission(Random(1))
        val ctx = MissionContext(MissionParams.parse("""{"problems":2,"difficulty":"easy"}"""))
        val job = launch {
            repeat(2) { i ->
                // feed correct answers: read the generated problems deterministically
                val problems = MathMission.generate("easy", 2, Random(1))
                ctx.submit(problems[i].answer.toString())
            }
        }
        val result = mission.run(ctx)
        job.join()
        assertTrue(result is MissionResult.Passed)
    }

    @Test
    fun `mission fails after too many wrong attempts`() = runBlocking {
        val mission = MathMission(Random(1))
        val ctx = MissionContext(MissionParams.parse("""{"problems":1,"maxAttempts":2}"""))
        val job = launch {
            ctx.submit("wrong")
            ctx.submit("also wrong")
        }
        val result = mission.run(ctx)
        job.join()
        assertEquals(MissionResult.Failed("too_many_attempts"), result)
    }
}
