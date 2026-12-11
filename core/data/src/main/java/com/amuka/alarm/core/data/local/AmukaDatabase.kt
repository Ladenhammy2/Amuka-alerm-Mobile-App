package com.amuka.alarm.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [LocalEventEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AmukaDatabase : RoomDatabase() {
    abstract fun localEventDao(): LocalEventDao

    companion object {
        @Volatile
        private var instance: AmukaDatabase? = null

        fun getInstance(context: Context): AmukaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AmukaDatabase::class.java,
                    "amuka.db",
                ).build().also { instance = it }
            }
    }
}
