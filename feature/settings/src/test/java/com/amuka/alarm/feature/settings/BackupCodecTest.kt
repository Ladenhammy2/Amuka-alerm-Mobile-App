package com.amuka.alarm.feature.settings

import com.amuka.alarm.feature.settings.BackupCodec.BackupAlarm
import com.amuka.alarm.feature.settings.BackupCodec.BackupStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupCodecTest {

    private val sample = listOf(
        BackupAlarm(
            hour = 7, minute = 30, daysMask = 0x7F, label = "Wake \"up\" \\ early\nline",
            toneUri = "content://media/xyz/1", enabled = true,
            emergencyOffMinutes = 15, volumeRampSeconds = 45,
            routineName = "Morning", steps = listOf(
                BackupStep("math", """{"count":3,"difficulty":"medium"}"""),
                BackupStep("steps", null),
            ),
        ),
        BackupAlarm(
            hour = 22, minute = 0, daysMask = 1, label = "Nap",
            toneUri = null, enabled = false,
            emergencyOffMinutes = 5, volumeRampSeconds = 0,
            routineName = "Quick", steps = emptyList(),
        ),
    )

    @Test fun `encode then decode round-trips all fields`() {
        assertEquals(sample, BackupCodec.decode(BackupCodec.encode(sample)))
    }

    @Test fun `decode tolerates unknown fields`() {
        val json = """{"version":1,"future":true,"alarms":[{"hour":6,"minute":15,"daysMask":127,"label":"X","enabled":true,"extra":{"nested":[1,2]},"routineName":"R","steps":[]}]}"""
        assertEquals(1, BackupCodec.decode(json).size)
        assertEquals(6, BackupCodec.decode(json)[0].hour)
    }

    @Test fun `decode rejects newer version`() {
        try {
            BackupCodec.decode("""{"version":99,"alarms":[]}""")
            error("should have thrown")
        } catch (e: BackupCodec.BackupFormatException) {
            assertEquals("unsupported backup version 99", e.message)
        }
    }

    @Test fun `decode rejects malformed input`() {
        listOf("", "not json", "[1,2]", """{"version":1,"alarms":[}""").forEach { bad ->
            try { BackupCodec.decode(bad); error("should throw for: $bad") } catch (_: Exception) { }
        }
    }

    @Test fun `missing optional fields use defaults`() {
        val a = BackupCodec.decode("""{"version":1,"alarms":[{}]}""").single()
        assertEquals("Alarm", a.label)
        assertNull(a.toneUri)
        assertEquals(0x7F, a.daysMask)
    }
}
