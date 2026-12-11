package com.amuka.alarm.core.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction

@Dao
interface RoutineDao {
    @Insert
    suspend fun insert(routine: RoutineEntity): Long

    @Insert
    suspend fun insertSteps(steps: List<RoutineStepEntity>)

    @Delete
    suspend fun delete(routine: RoutineEntity)

    @Query("DELETE FROM routine_step WHERE routineId = :routineId")
    suspend fun deleteSteps(routineId: Long)

    @Transaction
    suspend fun replaceSteps(routineId: Long, steps: List<RoutineStepEntity>) {
        deleteSteps(routineId)
        insertSteps(steps)
    }

    @Query("UPDATE routine SET name = :name WHERE routineId = :id")
    suspend fun rename(id: Long, name: String)

    @Transaction
    @Query("SELECT * FROM routine WHERE routineId = :id")
    suspend fun withSteps(id: Long): RoutineWithSteps?

    @Query("SELECT * FROM routine_step WHERE routineId = :routineId ORDER BY position")
    suspend fun stepsFor(routineId: Long): List<RoutineStepEntity>
}

data class RoutineWithSteps(
    @Embedded val routine: RoutineEntity,
    @Relation(parentColumn = "routineId", entityColumn = "routineId")
    val steps: List<RoutineStepEntity>,
)
