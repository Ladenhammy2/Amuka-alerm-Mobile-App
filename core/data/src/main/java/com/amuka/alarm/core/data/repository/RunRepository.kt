package com.amuka.alarm.core.data.repository

import com.amuka.alarm.core.data.local.AlarmRunDao
import com.amuka.alarm.core.data.local.AlarmRunEntity
import com.amuka.alarm.core.data.local.RunState

/**
 * Owns the alarm_run row: the single source of truth for "where in the
 * mission chain are we" — survives process death, read by the watchdog.
 */
class RunRepository(private val runDao: AlarmRunDao) {

    suspend fun startRun(alarmId: Long): Long =
        runDao.upsert(
            AlarmRunEntity(
                alarmId = alarmId,
                state = RunState.RINGING.name,
                startedAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
            ),
        )

    suspend fun active(): AlarmRunEntity? = runDao.active()

    suspend fun byId(runId: Long): AlarmRunEntity? = runDao.byId(runId)

    suspend fun transition(runId: Long, state: RunState, stepIndex: Int, progressJson: String? = null) {
        runDao.update(runId, state.name, stepIndex, progressJson, System.currentTimeMillis())
    }

    suspend fun finish(runId: Long) = transition(runId, RunState.DONE, stepIndex = -1)

    suspend fun clearDone() = runDao.clearDone()
}
