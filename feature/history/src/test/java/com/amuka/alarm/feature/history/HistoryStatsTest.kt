package com.amuka.alarm.feature.history

import com.amuka.alarm.core.data.local.AlarmEventEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryStatsTest {

    private fun event(
        outcome: String?,
        stepsDone: Int = 1,
        lateByMs: Long? = null,
    ) = AlarmEventEntity(
        alarmId = 1,
        firedAt = 0,
        outcome = outcome,
        stepsDone = stepsDone,
        lateByMs = lateByMs,
    )

    @Test
    fun `outcome distribution and rates`() {
        val s = HistoryStats.compute(
            listOf(
                event("COMPLETED"),
                event("COMPLETED"),
                event("FALLBACK"),
                event("EMERGENCY_OFF"),
            ),
        )
        assertEquals(4, s.total)
        assertEquals(2, s.completed)
        assertEquals(0.5f, s.completionRate)
        assertEquals(0.25f, s.fallbackRate)
        assertEquals(0.25f, s.emergencyRate)
        assertEquals(0, s.pending)
    }

    @Test
    fun `pending events have no outcome`() {
        val s = HistoryStats.compute(listOf(event(null), event("COMPLETED")))
        assertEquals(1, s.pending)
        assertEquals(1f, s.completionRate) // resolved-only denominator
    }

    @Test
    fun `on-time rate uses lateByMs within 60s`() {
        val s = HistoryStats.compute(
            listOf(
                event("COMPLETED", lateByMs = 5_000),
                event("COMPLETED", lateByMs = 120_000),
            ),
        )
        assertEquals(0.5f, s.onTimeRate)
    }

    @Test
    fun `no lateness data gives null on-time rate`() {
        assertNull(HistoryStats.compute(listOf(event("COMPLETED"))).onTimeRate)
    }

    @Test
    fun `drop-off buckets resolved events by stepsDone`() {
        val s = HistoryStats.compute(
            listOf(
                event("COMPLETED", stepsDone = 3),
                event("EMERGENCY_OFF", stepsDone = 0),
                event("FALLBACK", stepsDone = 1),
                event("EMERGENCY_OFF", stepsDone = 0),
                event(null, stepsDone = 0), // pending — excluded
            ),
        )
        assertEquals(mapOf(0 to 2, 1 to 1, 3 to 1), s.dropOffByStep)
    }

    @Test
    fun `empty log computes cleanly`() {
        val s = HistoryStats.compute(emptyList())
        assertEquals(0, s.total)
        assertEquals(0f, s.completionRate)
        assertNull(s.onTimeRate)
        assertEquals(emptyMap<Int, Int>(), s.dropOffByStep)
    }
}
