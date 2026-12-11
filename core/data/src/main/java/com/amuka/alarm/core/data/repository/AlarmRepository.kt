package com.amuka.alarm.core.data.repository

import com.amuka.alarm.core.common.NextTrigger
import com.amuka.alarm.core.data.local.AlarmDao
import com.amuka.alarm.core.data.local.AlarmEntity
import com.amuka.alarm.core.data.local.AlarmEventDao
import com.amuka.alarm.core.data.local.AlarmEventEntity
import com.amuka.alarm.core.data.local.AlarmOutcome
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow

class AlarmRepository(
    private val alarmDao: AlarmDao,
    private val eventDao: AlarmEventDao,
) {
    fun observeAll(): Flow<List<AlarmEntity>> = alarmDao.observeAll()

    suspend fun byId(id: Long): AlarmEntity? = alarmDao.byId(id)

    suspend fun upsert(alarm: AlarmEntity): Long =
        if (alarm.alarmId == 0L) alarmDao.insert(alarm) else alarm.alarmId.also { alarmDao.update(alarm) }

    suspend fun delete(alarm: AlarmEntity) = alarmDao.delete(alarm)

    suspend fun setEnabled(id: Long, enabled: Boolean) = alarmDao.setEnabled(id, enabled)

    suspend fun enabledAlarms(): List<AlarmEntity> = alarmDao.enabledAlarms()

    /** Wall-clock next fire time for an alarm, epoch millis in the alarm's timezone. */
    fun nextTriggerAt(alarm: AlarmEntity, now: ZonedDateTime = ZonedDateTime.now()): Long =
        NextTrigger.nextOccurrence(now, alarm.hour, alarm.minute, alarm.daysMask)
            .toInstant()
            .toEpochMilli()

    suspend fun logEvent(
        alarmId: Long,
        outcome: AlarmOutcome,
        lateByMs: Long? = null,
        stepsDone: Int = 0,
        durationMs: Long? = null,
    ): Long =
        eventDao.insert(
            AlarmEventEntity(
                alarmId = alarmId,
                firedAt = System.currentTimeMillis(),
                outcome = outcome.name,
                stepsDone = stepsDone,
                durationMs = durationMs,
                lateByMs = lateByMs,
            ),
        )

    /** Stamps the outcome onto the newest event row for this alarm. */
    suspend fun completeLatest(
        alarmId: Long,
        outcome: AlarmOutcome,
        stepsDone: Int = 0,
        durationMs: Long? = null,
    ) {
        val latest = eventDao.latestFor(alarmId) ?: return
        eventDao.complete(
            eventId = latest.eventId,
            outcome = outcome.name,
            completedAt = System.currentTimeMillis(),
            stepsDone = stepsDone,
            durationMs = durationMs ?: (System.currentTimeMillis() - latest.firedAt),
        )
    }

    suspend fun recentEvents(limit: Int = 50): List<AlarmEventEntity> = eventDao.recent(limit)
}
