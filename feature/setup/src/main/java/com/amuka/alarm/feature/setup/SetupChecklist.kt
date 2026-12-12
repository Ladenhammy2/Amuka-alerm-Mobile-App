package com.amuka.alarm.feature.setup

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Reliability checklist (T-0901/T-0902, REQ-100/101). Each item reports its
 * live state; [CheckItem.fix] launches either a runtime-permission request
 * (via [onRequestPermissions]) or a special-access deep link (D1–D5).
 */
object SetupChecklist {

    data class CheckItem(
        val id: String,
        val title: String,
        val rationale: String,
        val ok: Boolean,
        /** Non-null when the fix is a settings deep link. */
        val fixIntent: Intent?,
        /** Non-null when the fix is a runtime permission request. */
        val runtimePermissions: List<String>?,
    )

    fun evaluate(context: Context): List<CheckItem> {
        val am = context.getSystemService(AlarmManager::class.java)
        val nm = context.getSystemService(NotificationManager::class.java)
        val pm = context.getSystemService(PowerManager::class.java)
        val pkg = context.packageName

        return buildList {
            add(
                CheckItem(
                    id = "exact_alarm",
                    title = "Exact alarms",
                    rationale = "Without this, wake-up times are approximate.",
                    ok = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms(),
                    fixIntent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$pkg")),
                    runtimePermissions = null,
                ),
            )
            add(
                CheckItem(
                    id = "full_screen_intent",
                    title = "Full-screen alerts",
                    rationale = "Shows the mission screen over the lock screen.",
                    ok = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent(),
                    fixIntent = if (Build.VERSION.SDK_INT >= 34) {
                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$pkg"))
                    } else {
                        null
                    },
                    runtimePermissions = null,
                ),
            )
            add(
                CheckItem(
                    id = "notifications",
                    title = "Notifications",
                    rationale = "Ring alert channel — required to show the alarm.",
                    ok = Build.VERSION.SDK_INT < 33 || granted(context, android.Manifest.permission.POST_NOTIFICATIONS),
                    fixIntent = null,
                    runtimePermissions = if (Build.VERSION.SDK_INT >= 33) {
                        listOf(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        null
                    },
                ),
            )
            add(
                CheckItem(
                    id = "camera",
                    title = "Camera (QR, face missions)",
                    rationale = "Only needed if a routine uses scan-or-face steps.",
                    ok = granted(context, android.Manifest.permission.CAMERA),
                    fixIntent = null,
                    runtimePermissions = listOf(android.Manifest.permission.CAMERA),
                ),
            )
            add(
                CheckItem(
                    id = "activity_recognition",
                    title = "Activity recognition (steps mission)",
                    rationale = "Only needed if a routine uses walk steps.",
                    ok = granted(context, android.Manifest.permission.ACTIVITY_RECOGNITION),
                    fixIntent = null,
                    runtimePermissions = listOf(android.Manifest.permission.ACTIVITY_RECOGNITION),
                ),
            )
            add(
                CheckItem(
                    id = "battery",
                    title = "Battery optimization off",
                    rationale = "Doze can delay or kill the ring on some devices.",
                    ok = pm.isIgnoringBatteryOptimizations(pkg),
                    fixIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                    runtimePermissions = null,
                ),
            )
        }
    }

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
