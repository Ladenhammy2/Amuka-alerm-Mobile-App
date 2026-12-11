package com.amuka.alarm.feature.missions.math

import com.amuka.alarm.feature.missions.Mission
import com.amuka.alarm.feature.missions.MissionContext
import com.amuka.alarm.feature.missions.MissionResult
import kotlin.random.Random

/** UI model published on MissionContext.uiState while a problem is live. */
data class MathUiState(
    val problem: MathProblem,
    val index: Int,
    val total: Int,
    val attemptsLeft: Int,
)

data class MathProblem(val a: Int, val b: Int, val op: Char) {
    val answer: Int
        get() = when (op) {
            '+' -> a + b
            '-' -> a - b
            '×' -> a * b
            else -> error("unknown op $op")
        }

    val display: String get() = "$a $op $b = ?"
}

/**
 * Math mission (T-0602): solve N arithmetic problems. params:
 *   problems  — count, default 3
 *   difficulty — easy|medium|hard, default medium
 *   maxAttempts — wrong tries allowed per problem, default 3
 */
class MathMission(private val rng: Random = Random) : Mission {

    override val type = "math"

    override suspend fun run(ctx: MissionContext): MissionResult {
        val count = ctx.params.int("problems", 3).coerceIn(1, 20)
        val maxAttempts = ctx.params.int("maxAttempts", 3).coerceAtLeast(1)
        val problems = generate(ctx.params.str("difficulty", "medium"), count, rng)

        problems.forEachIndexed { i, problem ->
            var attempts = 0
            while (true) {
                ctx.reportProgress(i.toFloat() / count)
                ctx.publish(
                    MathUiState(
                        problem = problem,
                        index = i,
                        total = count,
                        attemptsLeft = maxAttempts - attempts,
                    ),
                )
                val input = ctx.awaitInput()
                if (input == MissionContext.FALLBACK_INPUT) return MissionResult.Fallback
                if (input.toIntOrNull() == problem.answer) break
                if (++attempts >= maxAttempts) {
                    return MissionResult.Failed("too_many_attempts")
                }
            }
        }
        ctx.reportProgress(1f)
        return MissionResult.Passed
    }

    companion object {
        fun generate(difficulty: String, count: Int, rng: Random = Random): List<MathProblem> =
            List(count) { problem(difficulty, rng) }

        private fun problem(difficulty: String, rng: Random): MathProblem = when (difficulty) {
            "easy" -> addSub(rng, 1..9)
            "hard" -> when (rng.nextInt(3)) {
                0 -> MathProblem(rng.nextInt(11, 99), rng.nextInt(11, 99), '+')
                1 -> sub(rng, 10..99)
                else -> MathProblem(rng.nextInt(3, 13), rng.nextInt(3, 13), '×')
            }
            else -> when (rng.nextInt(3)) { // medium
                0 -> MathProblem(rng.nextInt(10, 50), rng.nextInt(10, 50), '+')
                1 -> sub(rng, 10..50)
                else -> MathProblem(rng.nextInt(2, 10), rng.nextInt(2, 10), '×')
            }
        }

        private fun addSub(rng: Random, range: IntRange): MathProblem =
            if (rng.nextBoolean()) {
                MathProblem(
                    rng.nextInt(range.first, range.last + 1),
                    rng.nextInt(range.first, range.last + 1),
                    '+',
                )
            } else {
                sub(rng, range)
            }

        private fun sub(rng: Random, range: IntRange): MathProblem {
            val a = rng.nextInt(range.first, range.last + 1)
            val b = rng.nextInt(range.first, a + 1) // keep answers non-negative
            return MathProblem(a, b, '-')
        }
    }
}
