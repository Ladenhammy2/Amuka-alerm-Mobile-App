package com.amuka.alarm.core.common

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StreaksTest {

    private val today = LocalDate.of(2025, 12, 11)

    private fun map(vararg days: Pair<Int, List<String>>): Map<LocalDate, List<String>> =
        days.associate { (back, outcomes) -> today.minusDays(back.toLong()) to outcomes }

    @Test
    fun `completed today and yesterday counts 2`() {
        val m = map(0 to listOf("COMPLETED"), 1 to listOf("COMPLETED"))
        assertEquals(2, Streaks.compute(m, today))
    }

    @Test
    fun `fallback counts toward streak`() {
        val m = map(0 to listOf("FALLBACK"), 1 to listOf("COMPLETED"))
        assertEquals(2, Streaks.compute(m, today))
    }

    @Test
    fun `emergency off breaks the streak`() {
        val m = map(
            0 to listOf("COMPLETED"),
            1 to listOf("EMERGENCY_OFF"),
            2 to listOf("COMPLETED"),
        )
        assertEquals(1, Streaks.compute(m, today))
    }

    @Test
    fun `day with counting and breaking outcomes still counts`() {
        val m = map(
            0 to listOf("COMPLETED"),
            1 to listOf("EMERGENCY_OFF", "FALLBACK"),
            2 to listOf("COMPLETED"),
        )
        assertEquals(3, Streaks.compute(m, today))
    }

    @Test
    fun `days with no events are skipped`() {
        val m = map(0 to listOf("COMPLETED"), 3 to listOf("COMPLETED"))
        assertEquals(2, Streaks.compute(m, today))
    }

    @Test
    fun `no events today means streak ends yesterday`() {
        val m = map(1 to listOf("COMPLETED"), 2 to listOf("MISSED"), 3 to listOf("COMPLETED"))
        assertEquals(1, Streaks.compute(m, today))
    }

    @Test
    fun `empty history is zero`() {
        assertEquals(0, Streaks.compute(emptyMap(), today))
    }

    @Test
    fun `week dots mark counting days`() {
        val m = map(0 to listOf("COMPLETED"), 2 to listOf("FALLBACK"), 5 to listOf("EMERGENCY_OFF"))
        assertEquals(
            listOf(false, false, false, false, true, false, true),
            Streaks.weekDots(m, today),
        )
    }
}
