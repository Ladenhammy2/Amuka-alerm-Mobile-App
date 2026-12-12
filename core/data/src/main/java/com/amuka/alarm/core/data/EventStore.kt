package com.amuka.alarm.core.data

import com.amuka.alarm.core.data.local.LocalEventDao
import com.amuka.alarm.core.data.local.LocalEventEntity

class EventStore(private val dao: LocalEventDao) {
    suspend fun log(name: String, payload: String? = null) {
        dao.insert(
            LocalEventEntity(
                name = name,
                timestampMs = System.currentTimeMillis(),
                payload = payload,
            ),
        )
    }

    suspend fun recent(limit: Int = 100) = dao.recent(limit)

    /**
     * Telemetry retention (GAP-20): local events are diagnostics, not history —
     * drop everything older than [RETENTION_DAYS].
     */
    suspend fun purge(nowMs: Long = System.currentTimeMillis()) {
        dao.purgeBefore(nowMs - RETENTION_DAYS * 86_400_000L)
    }

    companion object {
        const val RETENTION_DAYS = 90L
    }
}
