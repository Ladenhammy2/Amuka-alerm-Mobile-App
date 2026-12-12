package com.amuka.alarm.feature.alarm

/**
 * Shared "is the ring UI on screen" signal (T-0503). RingActivity flips this
 * on resume/pause; RingService's 15s ticker re-posts the FSI when the UI has
 * been absent for over [ABSENT_REPOST_MS].
 */
object RingUiState {

    enum class State { VISIBLE, ABSENT, NEVER_SHOWN }

    @Volatile var state = State.NEVER_SHOWN
        private set

    /** When the UI last went absent (meaningful only in ABSENT). */
    @Volatile var absentSinceMs = 0L
        private set

    /** When the ring service started — the NEVER_SHOWN baseline. */
    @Volatile var serviceStartedAtMs = 0L

    fun onServiceStarted() {
        serviceStartedAtMs = System.currentTimeMillis()
        if (state == State.ABSENT) return
        state = State.NEVER_SHOWN
    }

    fun onUiVisible() {
        state = State.VISIBLE
    }

    fun onUiHidden() {
        state = State.ABSENT
        absentSinceMs = System.currentTimeMillis()
    }

    /** Millis the ring UI has been absent, or null while it is visible. */
    fun absentFor(now: Long = System.currentTimeMillis()): Long? = when (state) {
        State.VISIBLE -> null
        State.ABSENT -> now - absentSinceMs
        State.NEVER_SHOWN -> now - serviceStartedAtMs
    }

    const val ABSENT_REPOST_MS = 45_000L
    const val REPOST_COOLDOWN_MS = 60_000L
}
