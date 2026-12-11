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
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.designsystem.theme.AmukaTheme
import com.amuka.alarm.feature.alarm.AlarmScheduler
import com.amuka.alarm.feature.alarm.Watchdog
import com.amuka.alarm.feature.alarm.ui.AlarmListScreen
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
                    Column(Modifier.fillMaxSize()) {
                        AlarmListScreen(db, scheduler, Modifier.weight(1f))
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
            }
        }
    }
}
