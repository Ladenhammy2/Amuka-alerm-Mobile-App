package com.amuka.alarm.core.data.repository

import com.amuka.alarm.core.data.local.RoutineDao
import com.amuka.alarm.core.data.local.RoutineEntity
import com.amuka.alarm.core.data.local.RoutineStepEntity
import com.amuka.alarm.core.data.local.RoutineWithSteps

class RoutineRepository(private val routineDao: RoutineDao) {

    /** Creates a routine with ordered mission steps. */
    suspend fun create(name: String, steps: List<StepSpec>): Long {
        val routineId = routineDao.insert(RoutineEntity(name = name))
        routineDao.insertSteps(
            steps.mapIndexed { i, s ->
                RoutineStepEntity(
                    routineId = routineId,
                    position = i,
                    type = s.type,
                    paramsJson = s.paramsJson,
                )
            },
        )
        return routineId
    }

    suspend fun withSteps(routineId: Long): RoutineWithSteps? = routineDao.withSteps(routineId)

    suspend fun stepsFor(routineId: Long): List<RoutineStepEntity> = routineDao.stepsFor(routineId)

    /** Replaces the routine's step list atomically; positions renumbered 0..n. */
    suspend fun replaceSteps(routineId: Long, steps: List<StepSpec>) {
        routineDao.replaceSteps(
            routineId,
            steps.mapIndexed { i, s ->
                RoutineStepEntity(
                    routineId = routineId,
                    position = i,
                    type = s.type,
                    paramsJson = s.paramsJson,
                )
            },
        )
    }

    suspend fun rename(routineId: Long, name: String) = routineDao.rename(routineId, name)

    suspend fun delete(routine: RoutineEntity) = routineDao.delete(routine)

    data class StepSpec(val type: String, val paramsJson: String? = null)
}
