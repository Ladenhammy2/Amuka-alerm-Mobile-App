package com.amuka.alarm.feature.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.amuka.alarm.core.data.local.AmukaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Reschedule-only. Android 15 bans starting a mediaPlayback FGS from
 * BOOT_COMPLETED — this receiver never does. LOCKED_BOOT_COMPLETED
 * (direct boot) is deferred: the Room DB lives in credential-protected
 * storage and can't be read pre-unlock (T-0403 decides DPS mirroring).
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> rescheduleAll(context, intent.action ?: "?")
            else -> Unit
        }
    }

    private fun rescheduleAll(context: Context, reason: String) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AmukaDatabase.getInstance(context)
                val scheduler = AlarmScheduler(context)
                val showIntent = scheduler.showIntent(context)
                var rescheduled = 0
                db.alarmDao().enabledAlarms().forEach { alarm ->
                    if (scheduler.scheduleNext(alarm, showIntent)) rescheduled++
                }
                Timber.i("rescheduled %d alarms after %s", rescheduled, reason)
                Watchdog(context).reconcileAfterBoot()
            } catch (t: Throwable) {
                Timber.w(t, "reschedule failed after %s", reason)
            } finally {
                pending.finish()
            }
        }
    }
}
