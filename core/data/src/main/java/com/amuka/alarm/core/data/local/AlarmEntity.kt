package com.amuka.alarm.core.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "alarm",
    foreignKeys = [
        ForeignKey(
            entity = RoutineEntity::class,
            parentColumns = ["routineId"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["routineId"]),
        Index(value = ["enabled"]),
    ],
)
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val alarmId: Long = 0,
    val hour: Int,
    val minute: Int,
    val daysMask: Int,
    val label: String,
    val toneUri: String?,
    val enabled: Boolean,
    val routineId: Long,
    val emergencyOffMinutes: Int = 10,
    val volumeRampSeconds: Int = 30,
    val createdAt: Long,
)
