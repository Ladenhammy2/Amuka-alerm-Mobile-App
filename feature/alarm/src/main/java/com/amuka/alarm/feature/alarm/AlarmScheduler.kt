package com.amuka.alarm.feature.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.amuka.alarm.core.common.NextTrigger
import com.amuka.alarm.core.data.local.AlarmEntity
import java.time.ZonedDateTime

class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canSchedule(): Boolean = alarmManager.canScheduleExactAlarms()

    fun schedule(alarmId: Long, triggerAtMs: Long, showIntent: PendingIntent): Boolean {
        if (!canSchedule()) return false
        val info = AlarmManager.AlarmClockInfo(triggerAtMs, showIntent)
        alarmManager.setAlarmClock(info, operationIntent(alarmId, triggerAtMs))
        return true
    }

    fun nextTriggerFor(alarm: AlarmEntity, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime =
        NextTrigger.nextOccurrence(now, alarm.hour, alarm.minute, alarm.daysMask)

    fun scheduleNext(alarm: AlarmEntity, showIntent: PendingIntent): Boolean =
        schedule(alarm.alarmId, nextTriggerFor(alarm).toInstant().toEpochMilli(), showIntent)

    fun cancel(alarmId: Long) {
        alarmManager.cancel(operationIntent(alarmId, 0L))
    }

    /** True if a setAlarmClock PendingIntent is currently registered for this alarm. */
    fun isScheduled(alarmId: Long): Boolean =
        PendingIntent.getBroadcast(
            context,
            alarmId.toInt(),
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) != null

    // Tap-on-alarm-clock pending intent: opens the app's launcher activity.
    fun showIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    // One PendingIntent per alarm (requestCode = alarmId); expectedAt travels
    // with the op so lateByMs can be logged at fire time.
    private fun operationIntent(alarmId: Long, expectedAtMs: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            alarmId.toInt(),
            Intent(context, AlarmReceiver::class.java)
                .putExtra(EXTRA_ALARM_ID, alarmId)
                .putExtra(EXTRA_EXPECTED_AT, expectedAtMs),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val EXTRA_ALARM_ID = "com.amuka.alarm.extra.ALARM_ID"
        const val EXTRA_EXPECTED_AT = "com.amuka.alarm.extra.EXPECTED_AT"
    }
}
