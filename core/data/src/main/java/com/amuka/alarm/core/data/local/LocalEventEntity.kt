package com.amuka.alarm.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_event")
data class LocalEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val timestampMs: Long,
    val payload: String? = null,
)
