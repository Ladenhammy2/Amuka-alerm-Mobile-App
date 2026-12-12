package com.amuka.alarm.feature.alarm

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.amuka.alarm.core.data.EventNames
import com.amuka.alarm.core.data.EventStore
import com.amuka.alarm.core.data.SettingsStore
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.repository.RunRepository
import kotlinx.coroutines.flow.first
import timber.log.Timber

/**
 * Anti-escape mechanism: an unfinished alarm_run row means the ring/mission
 * chain was interrupted (process death, OEM kill, reboot). Two entry points:
 *
 *  - [resumeIfNeeded] — foreground only (Activity): relaunches the ring.
 *  - [reconcileAfterBoot] — background safe: closes stale runs, logs, never
 *    starts an FGS (Android 15 bans mediaPlayback FGS from BOOT_COMPLETED).
 */
class Watchdog(private val context: Context) {

    private val db get() = AmukaDatabase.getInstance(context)

    suspend fun resumeIfNeeded(now: Long = System.currentTimeMillis()) {
        if (!SettingsStore(context).watchdogEnabled.first()) return
        val active = db.alarmRunDao().active() ?: return
        if (now - active.startedAt > STALE_MS) {
            closeStale(active.alarmId, active.runId, now - active.startedAt)
            return
        }
        Timber.w("watchdog: resuming interrupted run %d (alarm %d)", active.runId, active.alarmId)
        ContextCompat.startForegroundService(
            context,
            Intent(context, RingService::class.java)
                .putExtra(AlarmScheduler.EXTRA_ALARM_ID, active.alarmId),
        )
        context.startActivity(
            Intent(context, RingActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(AlarmScheduler.EXTRA_ALARM_ID, active.alarmId),
        )
    }

    suspend fun reconcileAfterBoot(now: Long = System.currentTimeMillis()) {
        val active = db.alarmRunDao().active() ?: return
        if (now - active.startedAt > STALE_MS) {
            closeStale(active.alarmId, active.runId, now - active.startedAt)
        } else {
            // Fresh run but we can't re-ring from background — the user's next
            // alarm or app open will trigger resumeIfNeeded. Log for diagnostics.
            EventStore(db.localEventDao()).log(
                EventNames.WATCHDOG_BOOT_ACTIVE_RUN,
                """{"alarmId":${active.alarmId},"ageMs":${now - active.startedAt}}""",
            )
        }
    }

    private suspend fun closeStale(alarmId: Long, runId: Long, ageMs: Long) {
        RunRepository(db.alarmRunDao()).finish(runId)
        EventStore(db.localEventDao()).log(
            EventNames.WATCHDOG_STALE_RUN,
            """{"alarmId":$alarmId,"ageMs":$ageMs}""",
        )
        Timber.w("watchdog: closed stale run %d (alarm %d, age %dms)", runId, alarmId, ageMs)
    }

    companion object {
        /** A run older than this is a lost cause — the wake-up window has passed. */
        const val STALE_MS = 30 * 60 * 1000L
    }
}
