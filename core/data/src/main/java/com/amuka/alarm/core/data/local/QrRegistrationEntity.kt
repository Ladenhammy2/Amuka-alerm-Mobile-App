package com.amuka.alarm.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "qr_registration")
data class QrRegistrationEntity(
    @PrimaryKey(autoGenerate = true) val regId: Long = 0,
    val label: String,
    val codeHash: String,
    val salt: String,
    val createdAt: Long,
)
