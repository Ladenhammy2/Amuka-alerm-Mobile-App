package com.amuka.alarm.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AlarmEntity::class,
        RoutineEntity::class,
        RoutineStepEntity::class,
        QrRegistrationEntity::class,
        AlarmEventEntity::class,
        AlarmRunEntity::class,
        LocalEventEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AmukaDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun routineDao(): RoutineDao
    abstract fun qrRegistrationDao(): QrRegistrationDao
    abstract fun alarmEventDao(): AlarmEventDao
    abstract fun alarmRunDao(): AlarmRunDao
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
