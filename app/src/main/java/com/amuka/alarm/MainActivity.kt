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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.designsystem.theme.AmukaTheme
import com.amuka.alarm.feature.alarm.AlarmScheduler
import com.amuka.alarm.feature.alarm.Watchdog
import com.amuka.alarm.feature.alarm.ui.AlarmEditScreen
import com.amuka.alarm.feature.alarm.ui.AlarmListScreen
import com.amuka.alarm.feature.history.ui.HistoryScreen
import com.amuka.alarm.feature.missions.vision.qr.QrSpotsScreen
import com.amuka.alarm.feature.routine.ui.RoutineBuilderScreen
import com.amuka.alarm.feature.settings.ui.SettingsScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Foreground-safe resume: an unfinished alarm_run means the ring or
        // mission chain was interrupted — relaunch it over whatever the user sees.
        lifecycleScope.launch {
            runCatching { Watchdog(this@MainActivity).resumeIfNeeded() }
        }
        val db = AmukaDatabase.getInstance(this)
        val scheduler = AlarmScheduler(this)
        setContent {
            AmukaTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val nav = rememberNavController()
                    NavHost(nav, startDestination = "alarms") {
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
                                    ) { Text("Spike A harness") }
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
