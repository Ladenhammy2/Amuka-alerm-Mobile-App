package com.amuka.alarm.core.data

import androidx.room.Room
import com.amuka.alarm.core.data.local.AlarmEntity
import com.amuka.alarm.core.data.local.AlarmEventEntity
import com.amuka.alarm.core.data.local.AlarmRunEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.local.RoutineEntity
import com.amuka.alarm.core.data.local.RoutineStepEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SchemaDaoTest {

    private lateinit var db: AmukaDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AmukaDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun routineWithSteps(): Long {
        val routineId = db.routineDao().insert(RoutineEntity(name = "wake"))
        db.routineDao().insertSteps(
            listOf(
                RoutineStepEntity(routineId = routineId, position = 0, type = "FACE"),
                RoutineStepEntity(routineId = routineId, position = 1, type = "QR"),
                RoutineStepEntity(routineId = routineId, position = 2, type = "MATH"),
            ),
        )
        return routineId
    }

    private fun alarm(routineId: Long, enabled: Boolean = true) = AlarmEntity(
        hour = 7, minute = 0, daysMask = 127, label = "wake",
        toneUri = null, enabled = enabled, routineId = routineId,
        createdAt = 1000L,
    )

    @Test
    fun `schema - all tables exist`() = runBlocking {
        db.openHelper.writableDatabase.query(
            "SELECT name FROM sqlite_master WHERE type='table'",
        ).use { c ->
            val tables = mutableListOf<String>()
            while (c.moveToNext()) tables.add(c.getString(0))
            listOf("alarm", "routine", "routine_step", "qr_registration", "alarm_event", "alarm_run", "local_event")
                .forEach { assertTrue("missing table $it", it in tables) }
        }
    }

    @Test
    fun `alarm dao - insert, filter enabled, toggle`() = runBlocking {
        val routineId = routineWithSteps()
        val id = db.alarmDao().insert(alarm(routineId))
        assertEquals(1, db.alarmDao().enabledAlarms().size)

        db.alarmDao().setEnabled(id, false)
        assertEquals(0, db.alarmDao().enabledAlarms().size)
        assertEquals(false, db.alarmDao().byId(id)!!.enabled)
    }

    @Test
    fun `routine dao - withSteps returns ordered steps`() = runBlocking {
        val routineId = routineWithSteps()
        val withSteps = db.routineDao().withSteps(routineId)!!
        assertEquals(3, withSteps.steps.size)
        assertEquals(listOf("FACE", "QR", "MATH"), withSteps.steps.map { it.type })
        assertEquals(listOf(0, 1, 2), withSteps.steps.map { it.position })
    }

    @Test
    fun `routine delete cascades to steps and alarms`() = runBlocking {
        val routineId = routineWithSteps()
        db.alarmDao().insert(alarm(routineId))
        val routine = db.routineDao().withSteps(routineId)!!.routine

        db.routineDao().delete(routine)

        assertEquals(0, db.routineDao().stepsFor(routineId).size)
        assertEquals(0, db.alarmDao().enabledAlarms().size)
    }

    @Test
    fun `qr registration - salted hash round-trip`() = runBlocking {
        db.qrRegistrationDao().insert(
            com.amuka.alarm.core.data.local.QrRegistrationEntity(
                label = "bathroom sink", codeHash = "sha256hash", salt = "abc123",
                createdAt = 5000L,
            ),
        )
        val reg = db.qrRegistrationDao().byLabel("bathroom sink")
        assertNotNull(reg)
        assertEquals("sha256hash", reg!!.codeHash)
        assertNull(db.qrRegistrationDao().byLabel("kitchen"))
    }

    @Test
    fun `alarm run - upsert, active, mark done`() = runBlocking {
        val routineId = routineWithSteps()
        val alarmId = db.alarmDao().insert(alarm(routineId))

        val runId = db.alarmRunDao().upsert(
            AlarmRunEntity(alarmId = alarmId, state = "RINGING", startedAt = 1L, updatedAt = 1L),
        )
        var active = db.alarmRunDao().active()
        assertNotNull(active)
        assertEquals("RINGING", active!!.state)

        db.alarmRunDao().update(runId, "MISSION", 1, null, 2L)
        active = db.alarmRunDao().active()
        assertEquals("MISSION", active!!.state)
        assertEquals(1, active.stepIndex)

        db.alarmRunDao().update(runId, "DONE", 3, null, 3L)
        assertNull(db.alarmRunDao().active())
        db.alarmRunDao().clearDone()
    }

    @Test
    fun `alarm event - insert and recent ordering`() = runBlocking {
        val routineId = routineWithSteps()
        val alarmId = db.alarmDao().insert(alarm(routineId))
        db.alarmEventDao().insert(
            AlarmEventEntity(alarmId = alarmId, firedAt = 100, lateByMs = 50),
        )
        db.alarmEventDao().insert(
            AlarmEventEntity(alarmId = alarmId, firedAt = 200, outcome = "COMPLETED"),
        )
        val events = db.alarmEventDao().forAlarm(alarmId)
        assertEquals(2, events.size)
        assertEquals(200L, events.first().firedAt) // DESC ordering
    }
}
