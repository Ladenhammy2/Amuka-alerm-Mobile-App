package com.amuka.alarm.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface AlarmEventDao {
    @Insert
    suspend fun insert(event: AlarmEventEntity): Long

    @Query("SELECT * FROM alarm_event WHERE alarmId = :alarmId ORDER BY firedAt DESC")
    suspend fun forAlarm(alarmId: Long): List<AlarmEventEntity>

    @Query("SELECT * FROM alarm_event ORDER BY firedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<AlarmEventEntity>
}
