package com.amuka.alarm.feature.alarm

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import com.amuka.alarm.core.data.local.AlarmEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.local.RoutineEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

/**
 * Boot-reschedule integration: BootReceiver pulls `enabledAlarms()` from Room
 * and re-registers each via AlarmScheduler.scheduleNext. Exercising the same
 * path on the JVM — DB round-trip, exact-alarm permission gate, AlarmClock
 * registration.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BootRescheduleTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val scheduler = AlarmScheduler(context)

    private fun alarm(hour: Int, minute: Int, enabled: Boolean = true) = AlarmEntity(
        alarmId = 0,
        hour = hour,
        minute = minute,
        daysMask = 0b1111111,
        label = "test",
        toneUri = null,
        enabled = enabled,
        routineId = 1,
        createdAt = 0L,
    )

    @Test
    fun `enabled alarms reschedule after boot, disabled do not`() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val db = Room.inMemoryDatabaseBuilder(context, AmukaDatabase::class.java).build()
        try {
            db.routineDao().insert(RoutineEntity(routineId = 1, name = "Wake up"))
            db.alarmDao().insert(alarm(6, 30, enabled = true))
            db.alarmDao().insert(alarm(7, 45, enabled = false))

            val showIntent = scheduler.showIntent(context)
            var rescheduled = 0
            db.alarmDao().enabledAlarms().forEach { entity ->
                if (scheduler.scheduleNext(entity, showIntent)) rescheduled++
            }

            assertEquals(1, rescheduled)
            val enabledId = db.alarmDao().enabledAlarms().first().alarmId
            assertTrue(scheduler.isScheduled(enabledId))
            assertNotNull(shadowOf(alarmManager).peekNextScheduledAlarm())
        } finally {
            db.close()
        }
    }

    @Test
    fun `scheduleNext refuses when exact-alarm permission is off`() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val scheduled = scheduler.scheduleNext(
            alarm(6, 30).copy(alarmId = 42),
            scheduler.showIntent(context),
        )
        assertFalse(scheduled)
        assertFalse(scheduler.isScheduled(42))
    }
}
