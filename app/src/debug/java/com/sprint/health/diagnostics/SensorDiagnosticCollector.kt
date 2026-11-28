package com.sprint.health.diagnostics

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lifecycle-aware, debug-only diagnostic telemetry collector for hardware step sensors.
 *
 * Enforces strict isolation:
 * 1. Zero Room database writes.
 * 2. Zero mutation of authoritative step histories or aggregates.
 * 3. Bounded diagnostic session lifetime (stops on pause, source change, permission revocation).
 * 4. Late callback rejection and counter reset detection.
 * 5. Read-only provider comparison via [StepProviderReader].
 */
class SensorDiagnosticCollector(
    private val sensorDevice: StepSensorDevice,
    private val providerReader: StepProviderReader? = null,
    private val clock: MonotonicClock = SystemMonotonicClock,
    private val coroutineScope: CoroutineScope? = null
) : StepSensorEventListener, AutoCloseable {

    private val detectorInfo: SensorInfo? = sensorDevice.getDetectorInfo()
    private val counterInfo: SensorInfo? = sensorDevice.getCounterInfo()
    private val isHardwareSupported: Boolean = detectorInfo != null || counterInfo != null

    private val _state = MutableStateFlow(
        DiagnosticState(
            isSupported = isHardwareSupported,
            detectorInfo = detectorInfo,
            counterInfo = counterInfo
        )
    )
    val state: StateFlow<DiagnosticState> = _state.asStateFlow()

    private var isListenerRegistered: Boolean = false

    /**
     * Starts a bounded diagnostic session.
     *
     * @param hasActivityPermission Whether Manifest.permission.ACTIVITY_RECOGNITION is granted.
     * @param activeSource The currently selected step recording source (e.g., "local_phone").
     * @return true if the diagnostic session was successfully established, false otherwise.
     */
    fun startSession(hasActivityPermission: Boolean, activeSource: String = "local_phone"): Boolean {
        if (_state.value.isSessionActive) {
            // Duplicate registration prevention: keep existing active session
            return true
        }

        if (!hasActivityPermission) {
            _state.update {
                it.copy(
                    isSessionActive = false,
                    permissionGranted = false,
                    stopReason = "Permission Denied"
                )
            }
            return false
        }

        if (!isHardwareSupported) {
            _state.update {
                it.copy(
                    isSessionActive = false,
                    permissionGranted = true,
                    stopReason = "Hardware Sensors Unsupported"
                )
            }
            return false
        }

        val registered = sensorDevice.registerListener(this)
        if (!registered) {
            _state.update {
                it.copy(
                    isSessionActive = false,
                    permissionGranted = true,
                    stopReason = "Listener Registration Failed"
                )
            }
            return false
        }

        isListenerRegistered = true
        _state.update {
            it.copy(
                isSessionActive = true,
                permissionGranted = true,
                activeSource = activeSource,
                stopReason = null,
                detectorEventCount = 0,
                counterBaseline = null,
                counterLatest = null,
                counterDelta = 0L,
                counterResetDetected = false,
                lastSensorType = null,
                lastEventNanos = null,
                lastCallbackDeliveryNanos = null,
                lastDeliveryLatencyNanos = null
            )
        }

        // Trigger an initial read-only provider comparison query
        queryProviderNow()

        return true
    }

    /**
     * Stops the active diagnostic session and unregisters hardware listeners.
     */
    fun stopSession(reason: String) {
        if (isListenerRegistered) {
            sensorDevice.unregisterListener(this)
            isListenerRegistered = false
        }
        _state.update {
            it.copy(
                isSessionActive = false,
                stopReason = reason
            )
        }
    }

    fun onLifecyclePause() {
        stopSession("Lifecycle Paused")
    }

    fun updatePermissionStatus(hasPermission: Boolean) {
        _state.update { it.copy(permissionGranted = hasPermission) }
        if (!hasPermission && _state.value.isSessionActive) {
            stopSession("Permission Revoked")
        }
    }

    fun onPermissionRevoked() {
        stopSession("Permission Revoked")
    }

    fun onSourceChanged(newSource: String) {
        _state.update { it.copy(activeSource = newSource) }
        if (newSource != "local_phone") {
            stopSession("Source Changed to $newSource")
        }
    }

    /**
     * Performs a genuine read-only query against the provider reader, measuring
     * query duration with monotonic time without mutating Room database state.
     */
    fun queryProviderNow(onComplete: ((Long?) -> Unit)? = null) {
        val reader = providerReader ?: return
        val scope = coroutineScope ?: return

        recordProviderQueryStart()
        scope.launch {
            try {
                val steps = reader.readTodaySteps()
                recordProviderQueryCompletion(steps ?: 0L)
                onComplete?.invoke(steps)
            } catch (_: Exception) {
                recordProviderQueryCompletion(0L)
                onComplete?.invoke(null)
            }
        }
    }

    fun recordProviderQueryStart() {
        val startNanos = clock.elapsedRealtimeNanos()
        _state.update {
            it.copy(
                isProviderQuerying = true,
                providerQueryStartNanos = startNanos,
                providerQueryEndNanos = null,
                providerQueryDurationMs = null
            )
        }
    }

    fun recordProviderQueryCompletion(authoritativeSteps: Long) {
        val endNanos = clock.elapsedRealtimeNanos()
        val startNanos = _state.value.providerQueryStartNanos
        val durationMs = if (startNanos != null && endNanos >= startNanos) {
            (endNanos - startNanos) / 1_000_000L
        } else {
            0L
        }

        _state.update {
            it.copy(
                isProviderQuerying = false,
                providerQueryEndNanos = endNanos,
                providerQueryDurationMs = durationMs,
                latestAuthoritativeSteps = authoritativeSteps,
                providerResultAvailableNanos = endNanos
            )
        }
    }

    fun recordUiPublished() {
        val publishedNanos = clock.elapsedRealtimeNanos()
        _state.update { it.copy(uiPublishedNanos = publishedNanos) }
    }

    override fun onStepDetectorEvent(eventElapsedRealtimeNanos: Long, deliveryElapsedRealtimeNanos: Long) {
        // Late callback rejection: ignore if session is no longer active
        if (!_state.value.isSessionActive) return

        // Validate monotonically valid delivery timestamp
        if (deliveryElapsedRealtimeNanos < 0L || eventElapsedRealtimeNanos < 0L) return

        val latencyNanos = (deliveryElapsedRealtimeNanos - eventElapsedRealtimeNanos).coerceAtLeast(0L)

        _state.update { current ->
            current.copy(
                detectorEventCount = current.detectorEventCount + 1,
                lastSensorType = 18, // Sensor.TYPE_STEP_DETECTOR
                lastEventNanos = eventElapsedRealtimeNanos,
                lastCallbackDeliveryNanos = deliveryElapsedRealtimeNanos,
                lastDeliveryLatencyNanos = latencyNanos
            )
        }
    }

    override fun onStepCounterEvent(
        totalStepsSinceReboot: Long,
        eventElapsedRealtimeNanos: Long,
        deliveryElapsedRealtimeNanos: Long
    ) {
        // Late callback rejection: ignore if session is no longer active
        if (!_state.value.isSessionActive) return

        // Ignore invalid / negative values
        if (totalStepsSinceReboot < 0L || deliveryElapsedRealtimeNanos < 0L || eventElapsedRealtimeNanos < 0L) return

        val latencyNanos = (deliveryElapsedRealtimeNanos - eventElapsedRealtimeNanos).coerceAtLeast(0L)

        _state.update { current ->
            val baseline = current.counterBaseline
            if (baseline == null) {
                // First event establishing baseline
                current.copy(
                    counterBaseline = totalStepsSinceReboot,
                    counterLatest = totalStepsSinceReboot,
                    counterDelta = 0L,
                    counterResetDetected = false,
                    lastSensorType = 19, // Sensor.TYPE_STEP_COUNTER
                    lastEventNanos = eventElapsedRealtimeNanos,
                    lastCallbackDeliveryNanos = deliveryElapsedRealtimeNanos,
                    lastDeliveryLatencyNanos = latencyNanos
                )
            } else if (totalStepsSinceReboot < baseline) {
                // Reboot or counter reset detected
                current.copy(
                    counterBaseline = totalStepsSinceReboot,
                    counterLatest = totalStepsSinceReboot,
                    counterDelta = 0L,
                    counterResetDetected = true,
                    lastSensorType = 19,
                    lastEventNanos = eventElapsedRealtimeNanos,
                    lastCallbackDeliveryNanos = deliveryElapsedRealtimeNanos,
                    lastDeliveryLatencyNanos = latencyNanos
                )
            } else {
                current.copy(
                    counterLatest = totalStepsSinceReboot,
                    counterDelta = totalStepsSinceReboot - baseline,
                    lastSensorType = 19,
                    lastEventNanos = eventElapsedRealtimeNanos,
                    lastCallbackDeliveryNanos = deliveryElapsedRealtimeNanos,
                    lastDeliveryLatencyNanos = latencyNanos
                )
            }
        }
    }

    override fun onAccuracyChanged(sensorType: Int, accuracy: Int) {
        // Telemetry note: sensor accuracy level change
    }

    override fun close() {
        stopSession("Session Closed")
    }
}
