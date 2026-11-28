package com.sprint.health.diagnostics

/**
 * Monotonic clock abstraction for latency and timing telemetry.
 * Uses nanosecond resolution relative to device boot time.
 */
interface MonotonicClock {
    fun elapsedRealtimeNanos(): Long
    fun elapsedRealtimeMillis(): Long = elapsedRealtimeNanos() / 1_000_000L
}

object SystemMonotonicClock : MonotonicClock {
    override fun elapsedRealtimeNanos(): Long = android.os.SystemClock.elapsedRealtimeNanos()
}

/**
 * Immutable metadata describing an available hardware step sensor.
 */
data class SensorInfo(
    val name: String,
    val vendor: String,
    val version: Int,
    val reportingMode: Int,
    val isWakeUpSensor: Boolean,
    val fifoMaxEventCount: Int,
    val fifoReservedEventCount: Int
)

/**
 * Callback interface for receiving hardware step events.
 */
interface StepSensorEventListener {
    fun onStepDetectorEvent(eventElapsedRealtimeNanos: Long, deliveryElapsedRealtimeNanos: Long)
    fun onStepCounterEvent(totalStepsSinceReboot: Long, eventElapsedRealtimeNanos: Long, deliveryElapsedRealtimeNanos: Long)
    fun onAccuracyChanged(sensorType: Int, accuracy: Int)
}

/**
 * Hardware sensor abstraction allowing mock injection and deterministic testing.
 */
interface StepSensorDevice {
    fun getDetectorInfo(): SensorInfo?
    fun getCounterInfo(): SensorInfo?
    fun registerListener(listener: StepSensorEventListener): Boolean
    fun unregisterListener(listener: StepSensorEventListener)
}

/**
 * Read-only provider reader abstraction for comparing live hardware observations
 * with the authoritative background recording aggregate.
 *
 * Enforces strict isolation:
 * - Does NOT start a second recording subscription.
 * - Does NOT renew, reset, or alter existing subscriptions.
 * - Does NOT write to Room database.
 * - Does NOT alter authoritative daily totals or Health Connect.
 */
fun interface StepProviderReader {
    suspend fun readTodaySteps(): Long?
}

/**
 * Diagnostic state snapshot capturing hardware attributes, live counts, and timing telemetry.
 * Purely diagnostic; zero interaction with Room database or authoritative step repositories.
 */
data class DiagnosticState(
    val isSupported: Boolean = false,
    val detectorInfo: SensorInfo? = null,
    val counterInfo: SensorInfo? = null,
    val isSessionActive: Boolean = false,
    val activeSource: String = "local_phone",
    val permissionGranted: Boolean = false,
    val stopReason: String? = null,
    // Sensor metrics
    val detectorEventCount: Int = 0,
    val counterBaseline: Long? = null,
    val counterLatest: Long? = null,
    val counterDelta: Long = 0L,
    val counterResetDetected: Boolean = false,
    val lastSensorType: Int? = null,
    // Monotonic timestamps (nanoseconds)
    val lastEventNanos: Long? = null,
    val lastCallbackDeliveryNanos: Long? = null,
    val lastDeliveryLatencyNanos: Long? = null,
    // Authoritative Provider telemetry (read-only query)
    val isProviderQuerying: Boolean = false,
    val providerQueryStartNanos: Long? = null,
    val providerQueryEndNanos: Long? = null,
    val providerQueryDurationMs: Long? = null,
    val latestAuthoritativeSteps: Long? = null,
    val providerResultAvailableNanos: Long? = null,
    val uiPublishedNanos: Long? = null
)
