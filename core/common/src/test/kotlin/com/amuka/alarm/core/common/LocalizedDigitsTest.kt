package com.amuka.alarm.core.common

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizedDigitsTest {

    @Test
    fun `latin-digit locales are identity`() {
        listOf("en", "es", "so", "zh").forEach { tag ->
            val out = LocalizedDigits.localize("12 + 34 = ?", Locale.forLanguageTag(tag))
            assertEquals(tag, "12 + 34 = ?", out)
        }
    }

    @Test
    fun `arabic maps to arabic-indic digits`() {
        val out = LocalizedDigits.localize("12 + 34 = ?", Locale.forLanguageTag("ar"))
        assertEquals("١٢ + ٣٤ = ?", out)
    }

    @Test
    fun `farsi maps to extended arabic-indic digits`() {
        val out = LocalizedDigits.localize("12345", Locale.forLanguageTag("fa"))
        assertNotEquals("12345", out)
        // Extended Arabic-Indic block U+06F0..U+06F9
        out.forEach { c -> assertTrue(c.code in 0x06F0..0x06F9) }
    }

    @Test
    fun `urdu uses whatever CLDR digit set the platform ships`() {
        // CLDR ur numbering differs between ICU (arabext) and desktop JDK
        // (latn) — both are valid; only the mechanism is asserted.
        val out = LocalizedDigits.localize("12", Locale.forLanguageTag("ur"))
        assertTrue(
            out == "12" || out.all { it.code in 0x06F0..0x06F9 },
        )
    }

    @Test
    fun `non-digit characters pass through`() {
        val ar = LocalizedDigits.localize("x 9y", Locale.forLanguageTag("ar"))
        assertEquals("x ٩y", ar)
    }
}
