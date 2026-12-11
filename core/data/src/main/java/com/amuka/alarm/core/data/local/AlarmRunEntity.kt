package com.amuka.alarm.core.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "alarm_run",
    foreignKeys = [
        ForeignKey(
            entity = AlarmEntity::class,
            parentColumns = ["alarmId"],
            childColumns = ["alarmId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["state"]),
        Index(value = ["alarmId"]),
    ],
)
data class AlarmRunEntity(
    @PrimaryKey(autoGenerate = true) val runId: Long = 0,
    val alarmId: Long,
    val state: String,
    val stepIndex: Int = 0,
    val stepProgressJson: String? = null,
    val startedAt: Long,
    val updatedAt: Long,
)

enum class RunState { RINGING, MISSION, DONE }
