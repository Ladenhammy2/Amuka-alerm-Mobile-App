package com.amuka.alarm.feature.setup

import com.amuka.alarm.core.data.local.AlarmEventEntity

/**
 * Morning diagnostics (T-0905, REQ-104): inspect the most recent alarm events
 * and surface a fix-it hint when reliability degraded. Pure — unit-testable.
 */
object Diagnostics {

    sealed class Hint {
        /** The last ring fired later than [LATE_THRESHOLD_MS]. */
        data class LateFire(val lateByMs: Long) : Hint()

        /** The last ring ended without completion (timed out / missed). */
        data object UnfinishedRun : Hint()
    }

    const val LATE_THRESHOLD_MS = 30_000L

    /** Latest signal worth warning about, or null when history looks healthy. */
    fun diagnose(events: List<AlarmEventEntity>): Hint? {
        val latest = events.maxByOrNull { it.firedAt } ?: return null
        return when {
            latest.outcome == "TIMED_OUT" || latest.outcome == "MISSED" -> Hint.UnfinishedRun
            (latest.lateByMs ?: 0L) > LATE_THRESHOLD_MS -> Hint.LateFire(latest.lateByMs!!)
            else -> null
        }
    }
}
