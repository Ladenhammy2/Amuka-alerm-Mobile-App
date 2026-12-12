package com.amuka.alarm.core.common

/**
 * Local feature flags + debug tuning knobs (doc 03 §10). Baked defaults
 * ship to users; debug builds can flip these at runtime for tuning.
 * Deliberately local-only — a remote config SDK would break the
 * "nothing leaves the device" promise (D-07).
 */
object FeatureFlags {

    /** Watchdog re-post threshold (CON-01: detect absent UI at 45 s). */
    @Volatile var watchdogAbsentRepostMs: Long = 45_000L

    /** Dance energy floor (REQ-062: ENERGY_MIN = 0.8, tuned on devices). */
    @Volatile var danceEnergyMin: Float = 0.8f

    /** Per-mission on/off overrides keyed by Mission.type; absent = enabled. */
    val missionEnabled: MutableMap<String, Boolean> = mutableMapOf()

    fun isMissionEnabled(type: String): Boolean = missionEnabled[type] ?: true
}
