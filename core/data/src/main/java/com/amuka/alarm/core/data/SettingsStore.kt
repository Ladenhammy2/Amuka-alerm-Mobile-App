package com.amuka.alarm.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "amuka_settings")

/**
 * App-level settings (T-0304). Keys here are user-facing preferences;
 * mission progress lives in alarm_run, history in alarm_event.
 */
class SettingsStore(private val context: Context) {

    val onboardingDone: Flow<Boolean> =
        context.settingsStore.data.map { it[KEY_ONBOARDING_DONE] ?: false }

    val diagnosticsOptIn: Flow<Boolean> =
        context.settingsStore.data.map { it[KEY_DIAGNOSTICS_OPT_IN] ?: false }

    val defaultEmergencyOffMinutes: Flow<Int> =
        context.settingsStore.data.map { it[KEY_EMERGENCY_OFF_MIN] ?: 10 }

    val defaultLanguage: Flow<String?> =
        context.settingsStore.data.map { it[KEY_LANGUAGE] }

    val lastSelfCheckAt: Flow<Long> =
        context.settingsStore.data.map { it[KEY_LAST_SELF_CHECK_MS] ?: 0L }

    val defaultVolumeRampSec: Flow<Int> =
        context.settingsStore.data.map { it[KEY_VOLUME_RAMP_SEC] ?: 30 }

    val defaultToneUri: Flow<String?> =
        context.settingsStore.data.map { it[KEY_DEFAULT_TONE] }

    /** Master switch for the foreground resume watchdog (T-1101). */
    val watchdogEnabled: Flow<Boolean> =
        context.settingsStore.data.map { it[KEY_WATCHDOG] ?: true }

    /** Vibrate while ringing (accessibility/data-control, T-1101). */
    val hapticsOnRing: Flow<Boolean> =
        context.settingsStore.data.map { it[KEY_HAPTICS_RING] ?: true }

    /** Alarm parked by the overlap policy (D-06): pending ring after the active run ends. */
    val queuedAlarmId: Flow<Long> =
        context.settingsStore.data.map { it[KEY_QUEUED_ALARM_ID] ?: -1L }

    val queuedAlarmAtMs: Flow<Long> =
        context.settingsStore.data.map { it[KEY_QUEUED_ALARM_AT_MS] ?: 0L }

    // Note: explicit Unit returns — Preferences is an `implementation` dep, so
    // inferred `edit {}` result types would leak it onto consumers' classpath.
    suspend fun setOnboardingDone(done: Boolean) {
        context.settingsStore.edit { it[KEY_ONBOARDING_DONE] = done }
    }

    suspend fun setDiagnosticsOptIn(optIn: Boolean) {
        context.settingsStore.edit { it[KEY_DIAGNOSTICS_OPT_IN] = optIn }
    }

    suspend fun setDefaultEmergencyOffMinutes(minutes: Int) {
        context.settingsStore.edit { it[KEY_EMERGENCY_OFF_MIN] = minutes.coerceIn(1, 120) }
    }

    suspend fun setDefaultLanguage(tag: String?) {
        context.settingsStore.edit { prefs ->
            if (tag == null) prefs.remove(KEY_LANGUAGE) else prefs[KEY_LANGUAGE] = tag
        }
    }

    suspend fun setLastSelfCheckAt(ms: Long) {
        context.settingsStore.edit { it[KEY_LAST_SELF_CHECK_MS] = ms }
    }

    suspend fun setDefaultVolumeRampSec(sec: Int) {
        context.settingsStore.edit { it[KEY_VOLUME_RAMP_SEC] = sec.coerceIn(0, 300) }
    }

    suspend fun setDefaultToneUri(uri: String?) {
        context.settingsStore.edit { prefs ->
            if (uri == null) prefs.remove(KEY_DEFAULT_TONE) else prefs[KEY_DEFAULT_TONE] = uri
        }
    }

    suspend fun setWatchdogEnabled(enabled: Boolean) {
        context.settingsStore.edit { it[KEY_WATCHDOG] = enabled }
    }

    suspend fun setHapticsOnRing(enabled: Boolean) {
        context.settingsStore.edit { it[KEY_HAPTICS_RING] = enabled }
    }

    /** Wipes every preference — paired with Room clearAllTables() for delete-all-data. */
    suspend fun clearAll() {
        context.settingsStore.edit { it.clear() }
    }

    suspend fun enqueueAlarm(alarmId: Long, atMs: Long = System.currentTimeMillis()) {
        context.settingsStore.edit { prefs ->
            prefs[KEY_QUEUED_ALARM_ID] = alarmId
            prefs[KEY_QUEUED_ALARM_AT_MS] = atMs
        }
    }

    suspend fun clearQueuedAlarm() {
        context.settingsStore.edit { prefs ->
            prefs.remove(KEY_QUEUED_ALARM_ID)
            prefs.remove(KEY_QUEUED_ALARM_AT_MS)
        }
    }

    private companion object {
        val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val KEY_DIAGNOSTICS_OPT_IN = booleanPreferencesKey("diagnostics_opt_in")
        val KEY_EMERGENCY_OFF_MIN = intPreferencesKey("default_emergency_off_min")
        val KEY_LANGUAGE = stringPreferencesKey("default_language")
        val KEY_LAST_SELF_CHECK_MS = longPreferencesKey("last_self_check_ms")
        val KEY_VOLUME_RAMP_SEC = intPreferencesKey("default_volume_ramp_sec")
        val KEY_DEFAULT_TONE = stringPreferencesKey("default_tone_uri")
        val KEY_WATCHDOG = booleanPreferencesKey("watchdog_enabled")
        val KEY_HAPTICS_RING = booleanPreferencesKey("haptics_on_ring")
        val KEY_QUEUED_ALARM_ID = longPreferencesKey("queued_alarm_id")
        val KEY_QUEUED_ALARM_AT_MS = longPreferencesKey("queued_alarm_at_ms")
    }
}
