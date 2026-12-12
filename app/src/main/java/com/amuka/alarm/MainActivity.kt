package com.amuka.alarm

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.amuka.alarm.core.data.EventStore
import com.amuka.alarm.core.data.SettingsStore
import com.amuka.alarm.core.data.local.AlarmEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.repository.AlarmRepository
import com.amuka.alarm.core.data.repository.RoutineRepository
import com.amuka.alarm.core.data.repository.RoutineRepository.StepSpec
import com.amuka.alarm.core.designsystem.theme.AmukaTheme
import com.amuka.alarm.feature.alarm.AlarmScheduler
import com.amuka.alarm.feature.alarm.Watchdog
import com.amuka.alarm.feature.alarm.ui.AlarmEditScreen
import com.amuka.alarm.feature.alarm.ui.AlarmListScreen
import com.amuka.alarm.feature.history.ui.HistoryScreen
import com.amuka.alarm.feature.missions.vision.ModelWarmup
import com.amuka.alarm.feature.missions.vision.qr.QrSpotsScreen
import com.amuka.alarm.feature.routine.ui.RoutineBuilderScreen
import com.amuka.alarm.feature.settings.ui.SettingsScreen
import com.amuka.alarm.feature.setup.ui.SetupScreen
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Foreground-safe resume: an unfinished alarm_run means the ring or
        // mission chain was interrupted — relaunch it over whatever the user sees.
        val db = AmukaDatabase.getInstance(this)
        lifecycleScope.launch {
            runCatching { Watchdog(this@MainActivity).resumeIfNeeded() }
            // GAP-20: purge diagnostics + history older than 90 days on open.
            runCatching {
                EventStore(db.localEventDao()).purge()
                db.alarmEventDao().purgeBefore(
                    System.currentTimeMillis() - EventStore.RETENTION_DAYS * 86_400_000L,
                )
            }
        }
        val scheduler = AlarmScheduler(this)
        val settings = SettingsStore(this)
        setContent {
            AmukaTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val nav = rememberNavController()
                    // First launch goes through reliability setup (T-0901).
                    val onboardingDone by produceState<Boolean?>(initialValue = null) {
                        value = settings.onboardingDone.first()
                    }
                    val done = onboardingDone ?: return@Surface
                    NavHost(nav, startDestination = if (done) "alarms" else "setup") {
                        composable("alarms") {
                            Column(Modifier.fillMaxSize()) {
                                AlarmListScreen(
                                    db,
                                    scheduler,
                                    Modifier.weight(1f),
                                    onEdit = { id -> nav.navigate("edit/$id") },
                                    onAdd = { nav.navigate("edit/0") },
                                    onHistory = { nav.navigate("history") },
                                    onSettings = { nav.navigate("settings") },
                                    onSetup = { nav.navigate("setup") },
                                )
                                if (BuildConfig.DEBUG) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                startActivity(
                                                    Intent().setClassName(
                                                        packageName,
                                                        "com.amuka.alarm.spikes.SpikeActivity",
                                                    ),
                                                )
                                            }
                                        },
                                        modifier = Modifier.padding(16.dp),
                                    ) { Text(stringResource(R.string.spike_harness)) }
                                }
                            }
                        }
                        composable(
                            "edit/{alarmId}",
                            arguments = listOf(
                                navArgument("alarmId") { type = NavType.LongType },
                            ),
                        ) { entry ->
                            AlarmEditScreen(
                                db = db,
                                scheduler = scheduler,
                                alarmId = entry.arguments?.getLong("alarmId") ?: 0L,
                                onBack = { nav.popBackStack() },
                                onManageSpots = { nav.navigate("qr_spots") },
                                onEditRoutine = { id -> nav.navigate("routine/$id") },
                            )
                        }
                        composable("qr_spots") {
                            QrSpotsScreen(db = db, onBack = { nav.popBackStack() })
                        }
                        composable("history") {
                            HistoryScreen(db = db, onBack = { nav.popBackStack() })
                        }
                        composable("settings") {
                            SettingsScreen(onBack = { nav.popBackStack() })
                        }
                        composable("setup") {
                            SetupScreen(
                                eventDao = db.alarmEventDao(),
                                onboarding = !done,
                                onTestAlarm = {
                                    lifecycleScope.launch {
                                        runCatching {
                                            val routineId = RoutineRepository(db.routineDao()).create(
                                                "Self-check",
                                                listOf(StepSpec("math", """{"count":1}""")),
                                            )
                                            val trigger = System.currentTimeMillis() + 70_000
                                            val zdt = ZonedDateTime.ofInstant(
                                                java.time.Instant.ofEpochMilli(trigger),
                                                java.time.ZoneId.systemDefault(),
                                            )
                                            val id = AlarmRepository(db.alarmDao(), db.alarmEventDao()).upsert(
                                                AlarmEntity(
                                                    hour = zdt.hour, minute = zdt.minute,
                                                    daysMask = 0x7F, label = "Self-check",
                                                    toneUri = null, enabled = false,
                                                    routineId = routineId,
                                                    createdAt = System.currentTimeMillis(),
                                                ),
                                            )
                                            scheduler.schedule(id, trigger, scheduler.showIntent(this@MainActivity))
                                        }
                                    }
                                },
                                onDone = {
                                    lifecycleScope.launch {
                                        settings.setOnboardingDone(true)
                                        // REQ-105: warm bundled ML models off the
                                        // critical path before the first ring.
                                        launch { runCatching { ModelWarmup.run() } }
                                        nav.navigate("alarms") { popUpTo(0) { inclusive = true } }
                                    }
                                },
                                onBack = { nav.popBackStack() },
                            )
                        }
                        composable(
                            "routine/{routineId}",
                            arguments = listOf(
                                navArgument("routineId") { type = NavType.LongType },
                            ),
                        ) { entry ->
                            RoutineBuilderScreen(
                                db = db,
                                routineId = entry.arguments?.getLong("routineId") ?: 0L,
                                onBack = { nav.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
