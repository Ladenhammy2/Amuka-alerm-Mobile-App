package com.amuka.alarm.core.common

/**
 * T-1200 stub — D-03: free at launch, everything unlocked. The routine
 * builder reads this so a future paywall is a config change, not surgery.
 */
interface EntitlementProvider {
    fun isUnlocked(feature: String): Boolean
}

object AllUnlockedProvider : EntitlementProvider {
    override fun isUnlocked(feature: String): Boolean = true
}
