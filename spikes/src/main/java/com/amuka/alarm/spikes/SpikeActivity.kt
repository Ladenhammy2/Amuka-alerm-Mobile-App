package com.amuka.alarm.spikes

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.amuka.alarm.core.data.EventStore
import com.amuka.alarm.core.data.local.AlarmEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.local.RoutineEntity
import com.amuka.alarm.feature.alarm.AlarmScheduler
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/**
 * Spike A harness (T-1701): schedule -> receiver -> FGS -> FSI chain with
 * fire-latency logging. Drive overnight runs per docs/plan/06.
 */
class SpikeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { SpikeScreen() }
            }
        }
    }
}

@Composable
private fun SpikeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheduler = remember { AlarmScheduler(context) }
    val db = remember { AmukaDatabase.getInstance(context) }
    val store = remember { EventStore(db.localEventDao()) }

    var events by remember { mutableStateOf(listOf<String>()) }
    var status by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }

    suspend fun refresh() {
        events = store.recent(30)
            .filter { it.name == "alarm_fired" }
            .map { e ->
                val t = LocalDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(e.timestampMs),
                    java.time.ZoneId.systemDefault(),
                ).format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss"))
                "$t  lateBy: ${e.payload?.substringAfter("\"lateByMs\":")?.trimEnd('}')} ms"
            }
    }

    LaunchedEffect(tick) { refresh() }

    suspend fun scheduleAt(triggerAtMs: Long, tag: String) {
        val routineId = db.routineDao().insert(RoutineEntity(name = "spike"))
        val alarmId = db.alarmDao().insert(
            AlarmEntity(
                hour = 0, minute = 0, daysMask = 0, label = tag,
                toneUri = null, enabled = true, routineId = routineId,
                createdAt = System.currentTimeMillis(),
            ),
        )
        val ok = scheduler.schedule(alarmId, triggerAtMs, scheduler.showIntent(context))
        status = if (ok) {
            "Scheduled $tag (id=$alarmId) at ${
                LocalDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(triggerAtMs),
                    java.time.ZoneId.systemDefault(),
                ).format(DateTimeFormatter.ofPattern("HH:mm:ss"))
            }"
        } else {
            "canScheduleExactAlarms() == false — grant exact alarms first"
        }
    }

    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { tick++ }

    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Text("Spike A — reliable alarm", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))

        StatusRow("Exact alarms", scheduler.canSchedule())
        StatusRow(
            "Full-screen intent",
            if (Build.VERSION.SDK_INT >= 34) {
                getSystemNotificationManager(context).canUseFullScreenIntent()
            } else {
                true
            },
        )
        StatusRow("Battery-opt ignored", isIgnoringBatteryOpt(context))
        StatusRow("Notifications", hasPostNotifications(context))
        Spacer(Modifier.height(4.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(Uri.parse("package:${context.packageName}")),
                )
            }) { Text("Exact") }
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(Uri.parse("package:${context.packageName}")),
                )
            }) { Text("Battery") }
            OutlinedButton(onClick = {
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }) { Text("Notif") }
            OutlinedButton(onClick = {
                if (Build.VERSION.SDK_INT >= 34) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                            .setData(Uri.parse("package:${context.packageName}")),
                    )
                }
            }) { Text("FSI") }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                scope.launch { scheduleAt(System.currentTimeMillis() + 60_000, "+60s") }
            }) { Text("Ring in 60s") }
            Button(onClick = {
                scope.launch { scheduleAt(System.currentTimeMillis() + 5 * 60_000, "+5min") }
            }) { Text("Ring in 5min") }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = {
            scope.launch {
                db.alarmDao().enabledAlarms().forEach { scheduler.cancel(it.alarmId) }
                status = "Cancelled all scheduled ops"
            }
        }) { Text("Cancel all test alarms") }

        Spacer(Modifier.height(8.dp))
        Text(status, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        HorizontalDivider()
        Text("Recent fires (lateByMs)", style = MaterialTheme.typography.titleSmall)
        LazyColumn(Modifier.fillMaxWidth()) {
            items(events) { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(if (ok) "OK" else "MISSING", style = MaterialTheme.typography.bodyMedium)
    }
}

private fun getSystemNotificationManager(context: android.content.Context) =
    context.getSystemService(NotificationManager::class.java)

private fun isIgnoringBatteryOpt(context: android.content.Context): Boolean =
    context.getSystemService(PowerManager::class.java)
        .isIgnoringBatteryOptimizations(context.packageName)

private fun hasPostNotifications(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
