package com.sprint.health.diagnostics

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Concrete Android [StepSensorDevice] that interacts with [SensorManager] to read
 * TYPE_STEP_DETECTOR and TYPE_STEP_COUNTER sensors.
 */
class AndroidStepSensorDevice(
    private val sensorManager: SensorManager,
    private val clock: MonotonicClock = SystemMonotonicClock
) : StepSensorDevice, SensorEventListener {

    private var activeListener: StepSensorEventListener? = null
    private val detectorSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    private val counterSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    override fun getDetectorInfo(): SensorInfo? = detectorSensor?.toInfo()

    override fun getCounterInfo(): SensorInfo? = counterSensor?.toInfo()

    override fun registerListener(listener: StepSensorEventListener): Boolean {
        if (detectorSensor == null && counterSensor == null) return false
        activeListener = listener
        var registered = false

        detectorSensor?.let { sensor ->
            if (sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_FASTEST)) {
                registered = true
            }
        }

        counterSensor?.let { sensor ->
            if (sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_FASTEST)) {
                registered = true
            }
        }

        if (!registered) {
            activeListener = null
        }
        return registered
    }

    override fun unregisterListener(listener: StepSensorEventListener) {
        if (activeListener == listener) {
            sensorManager.unregisterListener(this)
            activeListener = null
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val currentListener = activeListener ?: return
        if (event == null) return

        val deliveryNanos = clock.elapsedRealtimeNanos()
        val eventNanos = event.timestamp

        when (event.sensor.type) {
            Sensor.TYPE_STEP_DETECTOR -> {
                currentListener.onStepDetectorEvent(
                    eventElapsedRealtimeNanos = eventNanos,
                    deliveryElapsedRealtimeNanos = deliveryNanos
                )
            }
            Sensor.TYPE_STEP_COUNTER -> {
                val steps = event.values.firstOrNull()?.toLong() ?: return
                currentListener.onStepCounterEvent(
                    totalStepsSinceReboot = steps,
                    eventElapsedRealtimeNanos = eventNanos,
                    deliveryElapsedRealtimeNanos = deliveryNanos
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor != null) {
            activeListener?.onAccuracyChanged(sensor.type, accuracy)
        }
    }

    private fun Sensor.toInfo(): SensorInfo = SensorInfo(
        name = name,
        vendor = vendor,
        version = version,
        reportingMode = reportingMode,
        isWakeUpSensor = isWakeUpSensor,
        fifoMaxEventCount = fifoMaxEventCount,
        fifoReservedEventCount = fifoReservedEventCount
    )
}
