package com.amuka.alarm

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.amuka.alarm.feature.alarm.Watchdog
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
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("Amuka", style = MaterialTheme.typography.displayMedium)
                        if (BuildConfig.DEBUG) {
                            Spacer(Modifier.height(32.dp))
                            OutlinedButton(onClick = {
                                runCatching {
                                    startActivity(
                                        Intent().setClassName(
                                            packageName,
                                            "com.amuka.alarm.spikes.SpikeActivity",
                                        ),
                                    )
                                }
                            }) { Text("Spike A harness") }
                        }
                    }
                }
            }
        }
    }
}
