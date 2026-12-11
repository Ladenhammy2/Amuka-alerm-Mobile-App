package com.amuka.alarm.core.common

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Streak semantics per D-05: a day counts when it has at least one
 * COMPLETED or FALLBACK outcome; a day with only breaking outcomes
 * (EMERGENCY_OFF/MISSED/DISMISSED) ends the streak; days with no events
 * are skipped (no alarm scheduled — GAP-14 "scheduled days only").
 */
object Streaks {

    private const val MAX_LOOKBACK_DAYS = 400

    fun compute(outcomesByDay: Map<LocalDate, List<String>>, today: LocalDate): Int {
        var streak = 0
        var day = today
        repeat(MAX_LOOKBACK_DAYS) {
            when {
                outcomesByDay[day] == null -> day = day.minusDays(1)
                outcomesByDay.getValue(day).any(::counts) -> {
                    streak++
                    day = day.minusDays(1)
                }
                else -> return streak
            }
        }
        return streak
    }

    /** Groups fired-at timestamps into per-day outcome lists for [compute]. */
    fun outcomesByDay(
        events: List<Pair<Long, String?>>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Map<LocalDate, List<String>> =
        events
            .filter { it.second != null }
            .groupBy({ Instant.ofEpochMilli(it.first).atZone(zone).toLocalDate() }) { it.second!! }

    /** Last 7 days ending [today], true where the day counted. */
    fun weekDots(outcomesByDay: Map<LocalDate, List<String>>, today: LocalDate): List<Boolean> =
        (6L downTo 0L).map { back ->
            outcomesByDay[today.minusDays(back)]?.any(::counts) == true
        }

    private fun counts(outcome: String): Boolean =
        outcome == "COMPLETED" || outcome == "FALLBACK"
}
