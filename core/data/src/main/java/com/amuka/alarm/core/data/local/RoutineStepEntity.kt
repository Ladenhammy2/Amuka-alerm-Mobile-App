package com.amuka.alarm.core.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "routine_step",
    foreignKeys = [
        ForeignKey(
            entity = RoutineEntity::class,
            parentColumns = ["routineId"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["routineId", "position"], unique = true),
        Index(value = ["routineId"]),
    ],
)
data class RoutineStepEntity(
    @PrimaryKey(autoGenerate = true) val stepId: Long = 0,
    val routineId: Long,
    val position: Int,
    val type: String,
    val paramsJson: String? = null,
)
