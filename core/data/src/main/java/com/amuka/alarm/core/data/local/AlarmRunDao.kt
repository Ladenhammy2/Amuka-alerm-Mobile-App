package com.amuka.alarm.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface AlarmRunDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(run: AlarmRunEntity): Long

    @Query("SELECT * FROM alarm_run WHERE runId = :runId")
    suspend fun byId(runId: Long): AlarmRunEntity?

    @Query("SELECT * FROM alarm_run WHERE state != 'DONE' ORDER BY startedAt DESC LIMIT 1")
    suspend fun active(): AlarmRunEntity?

    @Query("UPDATE alarm_run SET state = :state, stepIndex = :stepIndex, stepProgressJson = :progressJson, updatedAt = :updatedAt WHERE runId = :runId")
    suspend fun update(runId: Long, state: String, stepIndex: Int, progressJson: String?, updatedAt: Long)

    @Query("DELETE FROM alarm_run WHERE state = 'DONE'")
    suspend fun clearDone()
}
