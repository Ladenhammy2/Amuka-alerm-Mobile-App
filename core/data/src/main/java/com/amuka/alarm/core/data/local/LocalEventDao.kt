package com.amuka.alarm.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface LocalEventDao {
    @Insert
    suspend fun insert(event: LocalEventEntity): Long

    @Query("SELECT * FROM local_event ORDER BY id DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<LocalEventEntity>

    @Query("SELECT COUNT(*) FROM local_event")
    suspend fun count(): Long

    @Query("DELETE FROM local_event WHERE timestampMs < :beforeMs")
    suspend fun purgeBefore(beforeMs: Long)
}
