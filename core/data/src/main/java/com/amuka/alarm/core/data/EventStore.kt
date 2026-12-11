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
}
