package com.amuka.alarm.feature.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.amuka.alarm.core.data.EventNames
import com.amuka.alarm.core.data.EventStore
import com.amuka.alarm.core.data.SettingsStore
import com.amuka.alarm.core.data.local.AlarmOutcome
import com.amuka.alarm.core.data.local.AmukaDatabase
import com.amuka.alarm.core.data.repository.AlarmRepository
import com.amuka.alarm.core.data.repository.RunRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import com.amuka.alarm.core.common.FeatureFlags
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * mediaPlayback FGS: the ringing authority. Posts the FSI to RingActivity,
 * plays alarm audio on USAGE_ALARM (looping), vibrates.
 *
 * Also owns three ring-level policies:
 *  - Overlap (T-0405, D-06): another alarm's run is live → enqueue self and
 *    exit; the queue is drained in onDestroy — a queued alarm still inside
 *    its own ceiling re-rings immediately, else it's logged MISSED.
 *  - Emergency ceiling (T-0505): ring start + emergencyOffMinutes →
 *    EMERGENCY_OFF outcome, run closed, service stops.
 *  - Manual emergency stop: ACTION_STOP + EXTRA_OUTCOME=EMERGENCY_OFF writes
 *    the same outcome before stopping.
 */
class RingService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ceilingJob: Job? = null
    private var tickerJob: Job? = null
    private var rampJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val alarmId = intent?.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L) ?: -1L
        if (intent?.action == ACTION_STOP) {
            if (intent.getStringExtra(EXTRA_OUTCOME) == AlarmOutcome.EMERGENCY_OFF.name) {
                scope.launch {
                    writeEmergencyOff(alarmId)
                    stopSelf()
                }
            } else {
                stopSelf()
            }
            return START_NOT_STICKY
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(alarmId),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
        startAudio(alarmId)
        startVibration()
        RingUiState.onServiceStarted()
        ceilingJob = scope.launch { guardThenCeiling(alarmId) }
        tickerJob = scope.launch { repostLoop(alarmId) }
        return START_STICKY
    }

    /**
     * Overlap guard, then arm the emergency-off ceiling. Runs off the main
     * thread; the ceiling is measured from the live run's start (or now —
     * RingActivity may not have written the run row yet).
     */
    private suspend fun guardThenCeiling(rawAlarmId: Long) = withContext(Dispatchers.IO) {
        val db = AmukaDatabase.getInstance(this@RingService)
        val active = db.alarmRunDao().active()
        // START_STICKY restart arrives with a null intent — adopt the persisted
        // run's alarmId (T-0504). No run and no alarmId → nothing to ring for.
        var alarmId = rawAlarmId
        if (alarmId <= 0) {
            if (active == null) {
                withContext(Dispatchers.Main) { stopSelf() }
                return@withContext
            }
            alarmId = active.alarmId
            withContext(Dispatchers.Main) {
                getSystemService(NotificationManager::class.java)
                    .notify(NOTIFICATION_ID, buildNotification(alarmId))
            }
        }
        if (active != null && active.alarmId != alarmId) {
            SettingsStore(this@RingService).enqueueAlarm(alarmId)
            EventStore(db.localEventDao()).log(
                EventNames.ALARM_QUEUED,
                """{"alarmId":$alarmId,"activeAlarmId":${active.alarmId}}""",
            )
            withContext(Dispatchers.Main) { stopSelf() }
            return@withContext
        }
        val alarm = db.alarmDao().byId(alarmId)
        val ceilingMs = (alarm?.emergencyOffMinutes ?: DEFAULT_EMERGENCY_MIN) * 60_000L
        val deadline = (active?.startedAt ?: System.currentTimeMillis()) + ceilingMs
        val wait = deadline - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        writeEmergencyOff(alarmId)
        withContext(Dispatchers.Main) { stopSelf() }
    }

    /**
     * T-0503: 15 s ticker. If the ring UI stays absent past 45 s (dismissed,
     * killed, or FSI suppressed), re-post the notification to re-fire its
     * full-screen intent and make sure audio is still looping — cooldown one
     * re-post per 60 s so a determined suppressor doesn't get spammed.
     */
    private var lastRepostAt = 0L

    private suspend fun repostLoop(alarmId: Long) {
        while (true) {
            delay(TICK_MS)
            val absent = RingUiState.absentFor() ?: continue
            if (absent > FeatureFlags.watchdogAbsentRepostMs &&
                System.currentTimeMillis() - lastRepostAt > RingUiState.REPOST_COOLDOWN_MS
            ) {
                lastRepostAt = System.currentTimeMillis()
                getSystemService(NotificationManager::class.java)
                    .notify(NOTIFICATION_ID, buildNotification(alarmId))
                if (player?.isPlaying != true) startAudio(alarmId)
                Timber.w("re-posted ring FSI (UI absent %d ms)", absent)
            }
        }
    }

    private suspend fun writeEmergencyOff(alarmId: Long) = withContext(Dispatchers.IO) {
        if (alarmId <= 0) return@withContext
        val db = AmukaDatabase.getInstance(this@RingService)
        AlarmRepository(db.alarmDao(), db.alarmEventDao())
            .completeLatest(alarmId, AlarmOutcome.EMERGENCY_OFF)
        db.alarmRunDao().active()
            ?.takeIf { it.alarmId == alarmId }
            ?.let { RunRepository(db.alarmRunDao()).finish(it.runId) }
        EventStore(db.localEventDao()).log(EventNames.EMERGENCY_OFF, """{"alarmId":$alarmId}""")
    }

    /**
     * D-06 drain: runs on every teardown. A queued alarm still inside its own
     * emergency ceiling re-rings right away; otherwise mark its event MISSED.
     */
    private suspend fun drainQueue() {
        val settings = SettingsStore(this)
        val queuedId = settings.queuedAlarmId.first()
        if (queuedId <= 0) return
        settings.clearQueuedAlarm()
        val db = AmukaDatabase.getInstance(this)
        val queuedAt = settings.queuedAlarmAtMs.first()
        val queued = db.alarmDao().byId(queuedId)
        val events = EventStore(db.localEventDao())
        val windowMs = (queued?.emergencyOffMinutes ?: DEFAULT_EMERGENCY_MIN) * 60_000L
        if (queued != null && System.currentTimeMillis() - queuedAt <= windowMs) {
            events.log(EventNames.ALARM_DEQUEUED, """{"alarmId":$queuedId}""")
            ContextCompat.startForegroundService(
                this,
                Intent(this, RingService::class.java)
                    .putExtra(AlarmScheduler.EXTRA_ALARM_ID, queuedId)
                    .putExtra(AlarmScheduler.EXTRA_EXPECTED_AT, queuedAt),
            )
        } else {
            AlarmRepository(db.alarmDao(), db.alarmEventDao())
                .completeLatest(queuedId, AlarmOutcome.MISSED)
            events.log(EventNames.ALARM_MISSED_OVERLAP, """{"alarmId":$queuedId}""")
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_alarms),
                    NotificationManager.IMPORTANCE_HIGH,
                ),
            )
        }
    }

    private fun buildNotification(alarmId: Long): Notification {
        val fsi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, RingActivity::class.java)
                .putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_ringing))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setFullScreenIntent(fsi, true)
            .build()
    }

    /**
     * Plays the alarm's tone (per-alarm pick → settings default → system alarm
     * tone) on USAGE_ALARM, looping. volumeRampSeconds ramps the player gain
     * from RAMP_START_VOL to full over the configured seconds (0 = instant).
     * Loudness itself rides on the STREAM_ALARM system volume — the settings
     * slider writes that stream directly.
     */
    private fun startAudio(alarmId: Long) {
        if (player?.isPlaying == true) return
        scope.launch {
            val db = AmukaDatabase.getInstance(this@RingService)
            val alarm = db.alarmDao().byId(alarmId)
            val prefs = SettingsStore(this@RingService)
            val uri = alarm?.toneUri?.let(Uri::parse)
                ?: prefs.defaultToneUri.first()?.let(Uri::parse)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return@launch
            val rampMs = ((alarm?.volumeRampSeconds
                ?: prefs.defaultVolumeRampSec.first()) * 1000L).coerceAtLeast(0L)

            val mp = buildPlayer(uri)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?.let(::buildPlayer)
                ?: return@launch
            player = mp
            if (rampMs > 0) mp.setVolume(RAMP_START_VOL, RAMP_START_VOL)
            mp.start()
            rampJob?.cancel()
            if (rampMs > 0) {
                rampJob = launch {
                    val t0 = System.currentTimeMillis()
                    while (true) {
                        val t = ((System.currentTimeMillis() - t0).toFloat() / rampMs)
                            .coerceIn(0f, 1f)
                        val v = RAMP_START_VOL + (1f - RAMP_START_VOL) * t
                        runCatching { player?.setVolume(v, v) }
                        if (t >= 1f) break
                        delay(400)
                    }
                }
            }
        }
    }

    /** setDataSource throws on a dead/moved tone URI — null → caller falls back. */
    private fun buildPlayer(uri: Uri): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            setDataSource(this@RingService, uri)
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            isLooping = true
            prepare()
        }
    }.getOrNull()

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        // Respect the accessibility toggle (T-1101).
        scope.launch {
            if (SettingsStore(this@RingService).hapticsOnRing.first()) {
                vibrator?.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 500, 500), 0),
                )
            }
        }
    }

    override fun onDestroy() {
        ceilingJob?.cancel()
        tickerJob?.cancel()
        rampJob?.cancel()
        player?.runCatching { stop(); release() }
        player = null
        vibrator?.cancel()
        // Best-effort drain — outlives the service scope, dies with the process.
        CoroutineScope(Dispatchers.IO).launch { runCatching { drainQueue() } }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.amuka.alarm.action.STOP"
        const val EXTRA_OUTCOME = "com.amuka.alarm.extra.OUTCOME"
        private const val CHANNEL_ID = "alarm_channel"
        private const val NOTIFICATION_ID = 1
        private const val DEFAULT_EMERGENCY_MIN = 10
        private const val TICK_MS = 15_000L
        private const val RAMP_START_VOL = 0.05f
    }
}
