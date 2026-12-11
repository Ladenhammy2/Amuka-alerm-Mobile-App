package com.amuka.alarm.core.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "alarm_event",
    foreignKeys = [
        ForeignKey(
            entity = AlarmEntity::class,
            parentColumns = ["alarmId"],
            childColumns = ["alarmId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["alarmId", "firedAt"]),
    ],
)
data class AlarmEventEntity(
    @PrimaryKey(autoGenerate = true) val eventId: Long = 0,
    val alarmId: Long,
    val firedAt: Long,
    val completedAt: Long? = null,
    val outcome: String? = null,
    val stepsDone: Int = 0,
    val durationMs: Long? = null,
    val lateByMs: Long? = null,
)

enum class AlarmOutcome { COMPLETED, FALLBACK, EMERGENCY_OFF, MISSED, DISMISSED }
