package com.amuka.alarm.feature.missions.steps

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Source of cumulative step counts (since boot). Abstracted for testing. */
interface StepSource {
    /** Emits cumulative step count; first emission is the current value. */
    fun steps(): Flow<Int>
}

/**
 * TYPE_STEP_COUNTER-backed source. Requires ACTIVITY_RECOGNITION (API 29+).
 * Emits raw since-boot counts — the mission computes deltas from a baseline.
 */
class SensorStepSource(context: Context) : StepSource {
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val counter: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    val available: Boolean get() = counter != null

    override fun steps(): Flow<Int> = callbackFlow {
        val sensor = counter
        if (sensor == null) {
            close(IllegalStateException("no_step_counter"))
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(event.values[0].toInt())
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        awaitClose { sensorManager?.unregisterListener(listener) }
    }
}
