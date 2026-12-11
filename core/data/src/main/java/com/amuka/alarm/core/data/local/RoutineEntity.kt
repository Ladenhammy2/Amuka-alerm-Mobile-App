package com.amuka.alarm.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "routine")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val routineId: Long = 0,
    val name: String,
)
