package com.amuka.alarm.feature.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.amuka.alarm.core.data.EventNames
import com.amuka.alarm.core.data.EventStore
import com.amuka.alarm.core.data.local.AlarmEventEntity
import com.amuka.alarm.core.data.local.AmukaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Exact-alarm entry point. Starting an FGS here is exempt from the
 * background-start ban (user-requested exact alarm). FGS start happens
 * FIRST, then the latency write on goAsync's ~10 s budget.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        val expectedAt = intent.getLongExtra(AlarmScheduler.EXTRA_EXPECTED_AT, 0L)
        val firedAt = System.currentTimeMillis()

        ContextCompat.startForegroundService(
            context,
            Intent(context, RingService::class.java)
                .putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                .putExtra(AlarmScheduler.EXTRA_EXPECTED_AT, expectedAt),
        )

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AmukaDatabase.getInstance(context)
                if (alarmId > 0) {
                    runCatching {
                        db.alarmEventDao().insert(
                            AlarmEventEntity(
                                alarmId = alarmId,
                                firedAt = firedAt,
                                lateByMs = firedAt - expectedAt,
                            ),
                        )
                    }
                }
                EventStore(db.localEventDao()).log(
                    EventNames.ALARM_FIRED,
                    """{"alarmId":$alarmId,"expectedAt":$expectedAt,"lateByMs":${firedAt - expectedAt}}""",
                )
            } catch (t: Throwable) {
                Timber.w(t, "latency log failed")
            } finally {
                pending.finish()
            }
        }
    }
}
