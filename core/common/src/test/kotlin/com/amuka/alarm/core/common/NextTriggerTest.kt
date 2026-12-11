package com.amuka.alarm.core.common

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NextTriggerTest {

    private val utc = ZoneId.of("UTC")
    private val newYork = ZoneId.of("America/New_York")

    private fun zdt(zone: ZoneId, y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        ZonedDateTime.of(LocalDateTime.of(y, mo, d, h, mi), zone)

    @Test
    fun `same day later time returns today`() {
        val now = zdt(utc, 2026, 1, 5, 6, 0) // Monday 06:00
        val next = NextTrigger.nextOccurrence(now, 7, 30, 0)
        assertEquals(now.toLocalDate(), next.toLocalDate())
        assertEquals(7, next.hour)
        assertEquals(30, next.minute)
    }

    @Test
    fun `passed time rolls to tomorrow (one-shot)`() {
        val now = zdt(utc, 2026, 1, 5, 8, 0) // Monday 08:00
        val next = NextTrigger.nextOccurrence(now, 7, 30, 0)
        assertEquals(now.toLocalDate().plusDays(1), next.toLocalDate())
    }

    @Test
    fun `exact-now time is not after now, rolls to tomorrow`() {
        val now = zdt(utc, 2026, 1, 5, 7, 30)
        val next = NextTrigger.nextOccurrence(now, 7, 30, 0)
        assertEquals(now.toLocalDate().plusDays(1), next.toLocalDate())
    }

    @Test
    fun `midnight edge - just after midnight rolls to tomorrow`() {
        val now = zdt(utc, 2026, 1, 5, 0, 30)
        val next = NextTrigger.nextOccurrence(now, 0, 0, 0)
        assertEquals(now.toLocalDate().plusDays(1), next.toLocalDate())
        assertEquals(0, next.hour)
    }

    @Test
    fun `days mask - picks next matching weekday`() {
        // Saturday 12:00, mask = Sunday only
        val now = zdt(utc, 2026, 1, 10, 12, 0) // Saturday
        assertEquals(DayOfWeek.SATURDAY, now.dayOfWeek)
        val mask = NextTrigger.maskOf(DayOfWeek.SUNDAY)
        val next = NextTrigger.nextOccurrence(now, 9, 0, mask)
        assertEquals(DayOfWeek.SUNDAY, next.dayOfWeek)
        assertEquals(now.toLocalDate().plusDays(1), next.toLocalDate())
    }

    @Test
    fun `days mask - same day earlier time wraps a full week`() {
        // Monday 10:00, mask = Monday only at 09:00 -> next Monday
        val now = zdt(utc, 2026, 1, 5, 10, 0) // Monday
        val mask = NextTrigger.maskOf(DayOfWeek.MONDAY)
        val next = NextTrigger.nextOccurrence(now, 9, 0, mask)
        assertEquals(now.toLocalDate().plusDays(7), next.toLocalDate())
    }

    @Test
    fun `days mask - weekdays skips weekend`() {
        // Friday 18:00, weekday mask, 08:00 -> next Monday
        val now = zdt(utc, 2026, 1, 9, 18, 0) // Friday
        val mask = NextTrigger.maskOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )
        val next = NextTrigger.nextOccurrence(now, 8, 0, mask)
        assertEquals(DayOfWeek.MONDAY, next.dayOfWeek)
        assertEquals(now.toLocalDate().plusDays(3), next.toLocalDate())
    }

    @Test
    fun `DST spring-forward gap - fires once shifted forward`() {
        // America/New_York 2026-03-08: 02:00 -> 03:00 (02:30 does not exist)
        val now = zdt(newYork, 2026, 3, 7, 12, 0) // Saturday noon
        val mask = NextTrigger.maskOf(DayOfWeek.SUNDAY)
        val next = NextTrigger.nextOccurrence(now, 2, 30, mask)
        // java.time shifts the gap forward by the gap length -> 03:30 EDT
        assertEquals(java.time.LocalDate.of(2026, 3, 8), next.toLocalDate())
        assertTrue(next.hour == 3 && next.minute == 30)
        assertEquals(java.time.ZoneOffset.ofHours(-4), next.offset)
    }

    @Test
    fun `DST fall-back overlap - single fire at earlier offset`() {
        // America/New_York 2026-11-01: 02:00 -> 01:00 (01:30 happens twice)
        val now = zdt(newYork, 2026, 10, 31, 12, 0) // Saturday noon
        val mask = NextTrigger.maskOf(DayOfWeek.SUNDAY)
        val next = NextTrigger.nextOccurrence(now, 1, 30, mask)
        assertEquals(java.time.LocalDate.of(2026, 11, 1), next.toLocalDate())
        assertEquals(1, next.hour)
        assertEquals(30, next.minute)
        // Earlier (EDT, -04:00) offset chosen -> fires once, not doubled
        assertEquals(java.time.ZoneOffset.ofHours(-4), next.offset)
    }

    @Test
    fun `maskOf and daysOf round-trip`() {
        val mask = NextTrigger.maskOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY, DayOfWeek.SUNDAY)
        assertEquals(
            setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY, DayOfWeek.SUNDAY),
            NextTrigger.daysOf(mask),
        )
        assertEquals(0, mask and 0) // sanity
    }

    @Test
    fun `every-day mask returns tomorrow when today's time passed`() {
        val now = zdt(utc, 2026, 1, 5, 9, 0)
        val everyDay = NextTrigger.maskOf(DayOfWeek.entries.toList())
        val next = NextTrigger.nextOccurrence(now, 7, 0, everyDay)
        assertEquals(now.toLocalDate().plusDays(1), next.toLocalDate())
    }
}
