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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.amuka.alarm.core.common.FeatureFlags
import com.amuka.alarm.core.data.SettingsStore
import com.amuka.alarm.core.data.local.AlarmOutcome
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.local.RoutineStepEntity
import com.amuka.alarm.core.data.repository.AlarmRepository
import com.amuka.alarm.core.data.repository.RunRepository
import com.amuka.alarm.core.data.repository.QrSpotRepository
import com.amuka.alarm.core.designsystem.theme.AmukaTheme
import com.amuka.alarm.feature.missions.MissionRegistry
import com.amuka.alarm.feature.missions.MissionRunner
import com.amuka.alarm.feature.missions.math.MathMission
import com.amuka.alarm.feature.missions.steps.SensorStepSource
import com.amuka.alarm.feature.missions.steps.StepsMission
import com.amuka.alarm.feature.missions.ui.MissionHost
import com.amuka.alarm.feature.alarm.ui.SuccessScreen
import com.amuka.alarm.feature.missions.vision.qr.QrCameraController
import com.amuka.alarm.feature.missions.vision.qr.QrMission
import com.amuka.alarm.feature.missions.vision.qr.QrMissionScreen
import com.amuka.alarm.feature.missions.vision.face.FaceCameraController
import com.amuka.alarm.feature.missions.vision.face.FaceMission
import com.amuka.alarm.feature.missions.vision.face.FaceMissionScreen
import com.amuka.alarm.feature.missions.vision.pose.PoseCameraController
import com.amuka.alarm.feature.missions.vision.pose.DanceMission
import com.amuka.alarm.feature.missions.vision.pose.DanceScorer
import com.amuka.alarm.feature.missions.vision.pose.DanceMissionScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Ring screen: shows over the lockscreen (setShowWhenLocked/setTurnScreenOn
 * methods — manifest attrs are deprecated). Loads the alarm's routine and
 * drives the mission chain via MissionRunner; falls back to a plain ring
 * screen when the alarm has no routine (e.g. Spike A test alarms).
 */
class RingActivity : ComponentActivity() {

    private var runner by mutableStateOf<MissionRunner?>(null)
    private var showSuccess by mutableStateOf(false)
    private var noRoutine by mutableStateOf(false)
    private var alarmLabel by mutableStateOf("Alarm")
    private var alarmTime by mutableStateOf("")
    private lateinit var qrController: QrCameraController
    private lateinit var faceController: FaceCameraController
    private lateinit var poseController: PoseCameraController
    private var announcer: MissionAnnouncer? = null
    private var voiceOn = false

    override fun onResume() {
        super.onResume()
        RingUiState.onUiVisible()
    }

    override fun onPause() {
        super.onPause()
        RingUiState.onUiHidden()
    }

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
            val alarm = db.alarmDao().byId(alarmId)
            alarm?.let {
                alarmLabel = it.label
                alarmTime = "%02d:%02d".format(it.hour, it.minute)
            }
            val steps = alarm?.let { db.routineDao().stepsFor(it.routineId) }.orEmpty()
            if (steps.isEmpty()) {
                noRoutine = true
                return@launch
            }
            qrController = QrCameraController(this@RingActivity)
            faceController = FaceCameraController(this@RingActivity)
            poseController = PoseCameraController(this@RingActivity)
            val qrSpots = QrSpotRepository(db.qrRegistrationDao())
            val registry = MissionRegistry()
                .register(MathMission())
                .register(StepsMission(SensorStepSource(this@RingActivity)))
                .register(
                    QrMission(
                        source = qrController,
                        match = { payload, spot -> qrSpots.match(payload)?.label },
                        hasPermission = { qrController.permissionGranted },
                    ),
                )
                .register(
                    FaceMission(
                        source = faceController,
                        hasPermission = { faceController.permissionGranted },
                    ),
                )
                .register(
                    DanceMission(
                        source = poseController,
                        hasPermission = { poseController.permissionGranted },
                        scorerFactory = {
                            DanceScorer(energyMin = FeatureFlags.danceEnergyMin)
                        },
                    ),
                )
                // Seated alternative (T-1402): upper-body movement only.
                .register(
                    DanceMission(
                        source = poseController,
                        hasPermission = { poseController.permissionGranted },
                        scorerFactory = {
                            DanceScorer(
                                energyMin = FeatureFlags.danceEnergyMin,
                                requireLegs = false,
                            )
                        },
                        typeName = "seated",
                    ),
                )
            val r = MissionRunner(
                registry,
                runs,
                AlarmRepository(db.alarmDao(), db.alarmEventDao()),
            )
            runner = r
            // Resume an in-flight run if the watchdog relaunched us; else start one.
            val existing = runs.active()
            val runId = existing?.runId ?: runs.startRun(alarmId)
            val remaining = steps.drop(existing?.stepIndex ?: 0)
            // Global ceiling (AMB-01): run start + emergencyOffMinutes.
            val ceilingMin = alarm?.emergencyOffMinutes ?: 10
            val startedAt = existing?.startedAt
                ?: runs.byId(runId)?.startedAt
                ?: System.currentTimeMillis()
            val ceilingDeadline = startedAt + ceilingMin * 60_000L
            // User-chosen backup task (T-0209 fallback chooser) + voice prompts (T-1401).
            val prefs = SettingsStore(this@RingActivity)
            voiceOn = prefs.voicePrompts.first()
            if (voiceOn) announcer = MissionAnnouncer(this@RingActivity)
            val fallbackSteps = when (prefs.fallbackType.first()) {
                SettingsStore.FALLBACK_STEPS -> listOf(
                    RoutineStepEntity(
                        routineId = -1, position = 0, type = "steps",
                        paramsJson = """{"steps":100,"timeoutSec":180}""",
                    ),
                )
                else -> MissionRunner.DEFAULT_FALLBACK_STEPS
            }
            launch(Dispatchers.Default) {
                r.run(
                    runId, remaining, alarmId = alarmId,
                    ceilingDeadlineMs = ceilingDeadline, fallbackSteps = fallbackSteps,
                )
            }
        }

        setContent {
            AmukaTheme {
                val r = runner
                when {
                    r != null && showSuccess -> SuccessScreen(
                        db = db,
                        alarmId = alarmId,
                        onDone = { stopRinging() },
                    )
                    r != null -> MissionHost(
                        runner = r,
                        onDone = { showSuccess = true },
                        onEmergency = { emergencyOff(alarmId) },
                        alarmLabel = alarmLabel,
                        alarmTime = alarmTime,
                        extraScreens = mapOf(
                            "qr" to { ctx, m -> QrMissionScreen(ctx, qrController, m) },
                            "face" to { ctx, m -> FaceMissionScreen(ctx, faceController, m) },
                            "dance" to { ctx, m -> DanceMissionScreen(ctx, poseController, m) },
                            "seated" to { ctx, m -> DanceMissionScreen(ctx, poseController, m, seated = true) },
                        ),
                        announce = { msg -> if (voiceOn) announcer?.speak(msg) },
                    )
                    else -> RingScreen(
                        label = alarmLabel,
                        time = alarmTime,
                        onStop = { stopRinging() },
                        onEmergency = { emergencyOff(alarmId) },
                    )
                }
            }
        }
    }

    /** EMERGENCY_OFF (REQ-092): stamp outcome, close the run, stop the ring. */
    private fun emergencyOff(alarmId: Long) {
        val db = AmukaDatabase.getInstance(this)
        lifecycleScope.launch(Dispatchers.IO) {
            RunRepository(db.alarmRunDao()).active()
                ?.takeIf { it.alarmId == alarmId }
                ?.let { RunRepository(db.alarmRunDao()).finish(it.runId) }
            stopRinging(AlarmOutcome.EMERGENCY_OFF)
        }
    }

    override fun onDestroy() {
        announcer?.shutdown()
        announcer = null
        super.onDestroy()
    }

    private fun stopRinging(outcome: AlarmOutcome? = null) {
        startService(
            Intent(this, RingService::class.java)
                .setAction(RingService.ACTION_STOP)
                .putExtra(AlarmScheduler.EXTRA_ALARM_ID,
                    intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L))
                .putExtra(RingService.EXTRA_OUTCOME, outcome?.name),
        )
        finish()
    }
}

@Composable
private fun RingScreen(label: String, time: String, onStop: () -> Unit, onEmergency: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                stringResource(R.string.ring_fallback_header, label),
                style = MaterialTheme.typography.headlineMedium,
            )
            if (time.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(time, style = MaterialTheme.typography.displayMedium)
            }
            Spacer(Modifier.height(48.dp))
            Button(onClick = onStop) { Text(stringResource(R.string.ring_fallback_stop)) }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onEmergency) { Text(stringResource(R.string.ring_fallback_emergency)) }
        }
    }
}
