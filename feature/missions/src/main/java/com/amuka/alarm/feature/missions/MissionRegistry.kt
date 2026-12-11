package com.amuka.alarm.feature.missions

/** Maps routine_step.type → mission implementation. */
class MissionRegistry {
    private val missions = LinkedHashMap<String, Mission>()

    fun register(mission: Mission): MissionRegistry = apply { missions[mission.type] = mission }

    fun forType(type: String): Mission? = missions[type]

    fun types(): Set<String> = missions.keys
}
