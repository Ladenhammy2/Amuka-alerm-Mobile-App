package com.amuka.alarm.feature.history

import com.amuka.alarm.core.data.local.AlarmEventEntity

/**
 * Stats over alarm_event rows (T-1003): outcome distribution, on-time
 * rate from lateByMs, and drop-off per step index (where runs ended).
 * Pure computation — unit-tested.
 */
data class HistoryStats(
    val total: Int,
    val completed: Int,
    val fallback: Int,
    val emergencyOff: Int,
    val missed: Int,
    val dismissed: Int,
    /** Fired but no outcome recorded yet (still ringing / interrupted). */
    val pending: Int,
    /** Share of resolved events that completed or fell back (0..1). */
    val completionRate: Float,
    val fallbackRate: Float,
    val emergencyRate: Float,
    /** Share of events with lateByMs data that fired within 60s. Null = no data. */
    val onTimeRate: Float?,
    /** stepsDone at resolution → how many runs ended there. */
    val dropOffByStep: Map<Int, Int>,
) {
    companion object {
        const val ON_TIME_THRESHOLD_MS = 60_000L

        fun compute(events: List<AlarmEventEntity>): HistoryStats {
            fun count(o: String) = events.count { it.outcome == o }
            val completed = count("COMPLETED")
            val fallback = count("FALLBACK")
            val emergency = count("EMERGENCY_OFF")
            val missed = count("MISSED")
            val dismissed = count("DISMISSED")
            val resolved = completed + fallback + emergency + missed + dismissed

            val timed = events.filter { it.lateByMs != null }
            val onTime = if (timed.isEmpty()) null else
                timed.count { it.lateByMs!! <= ON_TIME_THRESHOLD_MS }
                    .toFloat() / timed.size

            val drop = mutableMapOf<Int, Int>()
            events.filter { it.outcome != null }.forEach {
                drop.merge(it.stepsDone, 1, Int::plus)
            }

            return HistoryStats(
                total = events.size,
                completed = completed,
                fallback = fallback,
                emergencyOff = emergency,
                missed = missed,
                dismissed = dismissed,
                pending = events.size - resolved,
                completionRate = if (resolved > 0) completed.toFloat() / resolved else 0f,
                fallbackRate = if (resolved > 0) fallback.toFloat() / resolved else 0f,
                emergencyRate = if (resolved > 0) emergency.toFloat() / resolved else 0f,
                onTimeRate = onTime,
                dropOffByStep = drop.toSortedMap(),
            )
        }
    }
}
