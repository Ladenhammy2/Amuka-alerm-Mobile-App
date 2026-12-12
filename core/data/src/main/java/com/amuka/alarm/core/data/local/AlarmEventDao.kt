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

    @Query("SELECT * FROM alarm_event WHERE firedAt >= :sinceMs ORDER BY firedAt DESC")
    suspend fun since(sinceMs: Long): List<AlarmEventEntity>

    @Query("DELETE FROM alarm_event WHERE firedAt < :beforeMs")
    suspend fun purgeBefore(beforeMs: Long)

    @Query("SELECT * FROM alarm_event WHERE alarmId = :alarmId ORDER BY firedAt DESC LIMIT 1")
    suspend fun latestFor(alarmId: Long): AlarmEventEntity?

    @Query(
        "UPDATE alarm_event SET outcome = :outcome, completedAt = :completedAt, " +
            "stepsDone = :stepsDone, durationMs = :durationMs WHERE eventId = :eventId",
    )
    suspend fun complete(
        eventId: Long,
        outcome: String,
        completedAt: Long,
        stepsDone: Int,
        durationMs: Long,
    )
}
