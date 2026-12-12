package com.amuka.alarm.core.data

/**
 * Canonical local_event names (T-1501, REQ-150). Every EventStore.log call
 * should use these — a typo'd key is invisible until the diagnostics query
 * misses it.
 */
object EventNames {
    const val ALARM_FIRED = "alarm_fired"
    const val ALARM_QUEUED = "alarm_queued"
    const val ALARM_DEQUEUED = "alarm_dequeued"
    const val ALARM_MISSED_OVERLAP = "alarm_missed_overlap"
    const val EMERGENCY_OFF = "emergency_off"
    const val WATCHDOG_STALE_RUN = "watchdog_stale_run"
    const val WATCHDOG_BOOT_ACTIVE_RUN = "watchdog_boot_active_run"
    const val MISSION_STEP = "mission_step"
}
