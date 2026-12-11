package com.amuka.alarm.core.data

import androidx.room.Room
import com.amuka.alarm.core.data.local.AmukaDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EventStoreTest {

    @Test
    fun `local_event table accepts writes and reads back`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, AmukaDatabase::class.java).build()
        try {
            val store = EventStore(db.localEventDao())

            store.log("alarm_fired", """{"alarmId":7,"deltaMs":120}""")

            assertEquals(1L, db.localEventDao().count())
            val event = store.recent(10).first()
            assertEquals("alarm_fired", event.name)
            assertEquals("""{"alarmId":7,"deltaMs":120}""", event.payload)
        } finally {
            db.close()
        }
    }
}
