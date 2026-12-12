package com.amuka.alarm.feature.setup

import com.amuka.alarm.core.data.local.AlarmEventEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupLogicTest {

    @Test fun `transsion brands map to phone master guide`() {
        listOf("TECNO", "Infinix", "itel").forEach { brand ->
            val g = OemGuide.guideFor(brand, brand)
            assertTrue(
                "$brand missing autostart step",
                g.steps.any { it == R.string.oem_step_phone_master_toolbox || it == R.string.oem_step_phone_master_autostart },
            )
            assertTrue("$brand missing battery step", R.string.oem_step_battery_management in g.steps)
        }
    }

    @Test fun `xiaomi samsung generic covered`() {
        assertEquals("Xiaomi", OemGuide.guideFor("Xiaomi", "POCO").vendor)
        assertEquals("Samsung", OemGuide.guideFor("samsung", "SM-A").vendor)
        assertEquals("Android", OemGuide.guideFor("unknown-oem", "x").vendor)
        assertTrue(OemGuide.guideFor("unknown-oem", "x").steps.isNotEmpty())
    }

    private fun event(outcome: String?, lateByMs: Long?, firedAt: Long = 1000) =
        AlarmEventEntity(alarmId = 1, firedAt = firedAt, outcome = outcome, lateByMs = lateByMs)

    @Test fun `diagnostics flags late fire over 30s`() {
        val h = Diagnostics.diagnose(listOf(event("COMPLETED", 45_000)))
        assertEquals(Diagnostics.Hint.LateFire(45_000), h)
    }

    @Test fun `diagnostics flags unfinished outcomes`() {
        assertEquals(Diagnostics.Hint.UnfinishedRun, Diagnostics.diagnose(listOf(event("TIMED_OUT", null))))
        assertEquals(Diagnostics.Hint.UnfinishedRun, Diagnostics.diagnose(listOf(event("MISSED", null))))
    }

    @Test fun `diagnostics passes healthy and empty history`() {
        assertEquals(null, Diagnostics.diagnose(emptyList()))
        assertEquals(null, Diagnostics.diagnose(listOf(event("COMPLETED", 5_000))))
        assertEquals(null, Diagnostics.diagnose(listOf(event("FALLBACK", null))))
    }

    @Test fun `diagnostics uses most recent event`() {
        val h = Diagnostics.diagnose(
            listOf(event("COMPLETED", 90_000, firedAt = 1), event("COMPLETED", 2_000, firedAt = 2)),
        )
        assertEquals(null, h)
    }
}
