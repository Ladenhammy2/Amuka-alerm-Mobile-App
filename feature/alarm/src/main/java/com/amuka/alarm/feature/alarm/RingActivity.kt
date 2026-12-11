package com.amuka.alarm.feature.alarm

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.repository.RunRepository
import com.amuka.alarm.core.designsystem.theme.AmukaTheme
import com.amuka.alarm.feature.missions.MissionRegistry
import com.amuka.alarm.feature.missions.MissionRunner
import com.amuka.alarm.feature.missions.math.MathMission
import com.amuka.alarm.feature.missions.steps.SensorStepSource
import com.amuka.alarm.feature.missions.steps.StepsMission
import com.amuka.alarm.feature.missions.ui.MissionHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Ring screen: shows over the lockscreen (setShowWhenLocked/setTurnScreenOn
 * methods — manifest attrs are deprecated). Loads the alarm's routine and
 * drives the mission chain via MissionRunner; falls back to a plain ring
 * screen when the alarm has no routine (e.g. Spike A test alarms).
 */
class RingActivity : ComponentActivity() {

    private var runner by mutableStateOf<MissionRunner?>(null)
    private var noRoutine by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        val db = AmukaDatabase.getInstance(this)

        lifecycleScope.launch {
            val runs = RunRepository(db.alarmRunDao())
            val steps = db.alarmDao().byId(alarmId)
                ?.let { db.routineDao().stepsFor(it.routineId) }
                .orEmpty()
            if (steps.isEmpty()) {
                noRoutine = true
                return@launch
            }
            val registry = MissionRegistry()
                .register(MathMission())
                .register(StepsMission(SensorStepSource(this@RingActivity)))
            val r = MissionRunner(registry, runs)
            runner = r
            // Resume an in-flight run if the watchdog relaunched us; else start one.
            val existing = runs.active()
            val runId = existing?.runId ?: runs.startRun(alarmId)
            val remaining = steps.drop(existing?.stepIndex ?: 0)
            launch(Dispatchers.Default) { r.run(runId, remaining) }
        }

        setContent {
            AmukaTheme {
                val r = runner
                when {
                    r != null -> MissionHost(
                        runner = r,
                        onDone = { stopRinging() },
                        onEmergency = { stopRinging() },
                    )
                    noRoutine -> RingScreen(alarmId = alarmId, onStop = { stopRinging() })
                    else -> RingScreen(alarmId = alarmId, onStop = { stopRinging() })
                }
            }
        }
    }

    private fun stopRinging() {
        startService(Intent(this, RingService::class.java).setAction(RingService.ACTION_STOP))
        finish()
    }
}

@Composable
private fun RingScreen(alarmId: Long, onStop: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("ALARM", style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.height(8.dp))
            Text("alarmId $alarmId", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(48.dp))
            Button(onClick = onStop) { Text("Stop alarm") }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onStop) { Text("Emergency dismiss") }
        }
    }
}
