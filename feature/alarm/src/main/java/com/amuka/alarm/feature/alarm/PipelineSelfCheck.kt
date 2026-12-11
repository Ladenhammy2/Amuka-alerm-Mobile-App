package com.amuka.alarm.feature.alarm

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

data class SelfCheckItem(
    val id: String,
    val label: String,
    val ok: Boolean,
    val detail: String? = null,
)

/**
 * T-0904: verifies the whole ring pipeline can still fire. Run at app start,
 * after boot, and from settings — cheap enough to run every foreground.
 */
class PipelineSelfCheck(
    private val context: Context,
    private val scheduler: AlarmScheduler,
) {
    fun run(enabledAlarmIds: List<Long> = emptyList()): List<SelfCheckItem> {
        val items = mutableListOf(
            SelfCheckItem(
                id = "exact_alarm",
                label = "Exact alarms",
                ok = scheduler.canSchedule(),
                detail = if (scheduler.canSchedule()) null else "grant Alarms & reminders",
            ),
            SelfCheckItem(
                id = "full_screen_intent",
                label = "Full-screen alerts",
                ok = canUseFsi(),
                detail = if (canUseFsi()) null else "needed to show the alarm over lockscreen",
            ),
            SelfCheckItem(
                id = "battery",
                label = "Battery allowlist",
                ok = batteryExempt(),
                detail = if (batteryExempt()) null else "app may be killed overnight by OEM saver",
            ),
            SelfCheckItem(
                id = "notifications",
                label = "Notifications",
                ok = notificationsEnabled(),
            ),
        )
        for (alarmId in enabledAlarmIds) {
            items += SelfCheckItem(
                id = "scheduled:$alarmId",
                label = "Alarm #$alarmId scheduled",
                ok = scheduler.isScheduled(alarmId),
                detail = if (scheduler.isScheduled(alarmId)) null else "missing — will be rescheduled",
            )
        }
        return items
    }

    fun allOk(enabledAlarmIds: List<Long> = emptyList()): Boolean =
        run(enabledAlarmIds).all { it.ok }

    private fun canUseFsi(): Boolean =
        if (Build.VERSION.SDK_INT >= 34) {
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        } else {
            true
        }

    private fun batteryExempt(): Boolean =
        context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)

    private fun notificationsEnabled(): Boolean =
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    companion object {
        /** Deep links into system settings for each failing check. */
        fun settingsIntent(itemId: String, context: Context): Intent = when {
            itemId == "exact_alarm" && Build.VERSION.SDK_INT >= 31 ->
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            itemId == "full_screen_intent" && Build.VERSION.SDK_INT >= 34 ->
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                    .setData(android.net.Uri.parse("package:${context.packageName}"))
            itemId == "battery" ->
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            itemId == "notifications" ->
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(android.net.Uri.parse("package:${context.packageName}"))
        }
    }
}
