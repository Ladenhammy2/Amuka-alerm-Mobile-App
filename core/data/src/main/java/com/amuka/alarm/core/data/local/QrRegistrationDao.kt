package com.amuka.alarm.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface QrRegistrationDao {
    @Insert
    suspend fun insert(reg: QrRegistrationEntity): Long

    @Query("SELECT * FROM qr_registration WHERE label = :label")
    suspend fun byLabel(label: String): QrRegistrationEntity?

    @Query("SELECT * FROM qr_registration")
    suspend fun all(): List<QrRegistrationEntity>

    @Query("DELETE FROM qr_registration WHERE regId = :regId")
    suspend fun delete(regId: Long)
}
