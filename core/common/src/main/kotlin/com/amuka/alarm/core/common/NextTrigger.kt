package com.amuka.alarm.core.common

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Wall-clock next-occurrence computation.
 *
 * daysMask bit convention: bit N = DayOfWeek with value N+1, i.e.
 * Monday=bit0 ... Sunday=bit6 (ISO-8601 DayOfWeek.value - 1).
 * daysMask == 0 means one-shot (next wall-clock occurrence of hour:minute).
 *
 * DST: ZonedDateTime.of resolves a spring-forward gap by shifting the
 * local time forward by the gap length (alarm still fires once, later in
 * wall-clock terms), and picks the earlier offset in a fall-back overlap
 * (fires once — no double-fire).
 */
object NextTrigger {

    fun maskOf(vararg days: DayOfWeek): Int =
        days.fold(0) { acc, d -> acc or (1 shl (d.value - 1)) }

    fun maskOf(days: Collection<DayOfWeek>): Int =
        days.fold(0) { acc, d -> acc or (1 shl (d.value - 1)) }

    fun daysOf(mask: Int): Set<DayOfWeek> =
        DayOfWeek.entries.filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()

    fun nextOccurrence(
        now: ZonedDateTime,
        hour: Int,
        minute: Int,
        daysMask: Int,
    ): ZonedDateTime {
        require(hour in 0..23) { "hour $hour out of range" }
        require(minute in 0..59) { "minute $minute out of range" }
        val zone = now.zone

        if (daysMask == 0) {
            val today = atTime(now.toLocalDate(), hour, minute, zone)
            return if (today.isAfter(now)) {
                today
            } else {
                atTime(now.toLocalDate().plusDays(1), hour, minute, zone)
            }
        }

        // 8 days always covers every weekday, so this loop never exhausts.
        for (offset in 0..7) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            val bit = 1 shl (date.dayOfWeek.value - 1)
            if (daysMask and bit == 0) continue
            val candidate = atTime(date, hour, minute, zone)
            if (candidate.isAfter(now)) return candidate
        }
        error("unreachable: 8-day scan covers every day of week")
    }

    private fun atTime(date: LocalDate, hour: Int, minute: Int, zone: ZoneId): ZonedDateTime =
        ZonedDateTime.of(date, LocalTime.of(hour, minute), zone)
}
