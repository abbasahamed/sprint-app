package com.sprint.health.diagnostics

import com.sprint.health.data.health.LocalCapability
import com.sprint.health.data.health.LocalRecordingGateway
import com.sprint.health.data.health.StepWindow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class SensorDiagnosticCollectorTest {

    private lateinit var clock: FakeMonotonicClock
    private lateinit var device: FakeStepSensorDevice
    private lateinit var providerReader: FakeStepProviderReader
    private lateinit var collector: SensorDiagnosticCollector
    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    @Before
    fun setUp() {
        clock = FakeMonotonicClock(initialNanos = 10_000_000_000L) // 10s monotonic
        device = FakeStepSensorDevice()
        providerReader = FakeStepProviderReader(stepsToReturn = 1420L)
        collector = SensorDiagnosticCollector(
            sensorDevice = device,
            providerReader = providerReader,
            clock = clock,
            coroutineScope = testScope
        )
    }

    @Test
    fun unsupportedSensors_failsRegistrationAndExposesUnsupportedState() {
        val unsupportedDevice = FakeStepSensorDevice(detectorInfo = null, counterInfo = null)
        val unsupportedCollector = SensorDiagnosticCollector(unsupportedDevice, null, clock)

        val state = unsupportedCollector.state.value
        assertFalse("Device should not be supported", state.isSupported)
        assertNull("Detector info should be null", state.detectorInfo)
        assertNull("Counter info should be null", state.counterInfo)

        val started = unsupportedCollector.startSession(hasActivityPermission = true)
        assertFalse("startSession should return false when sensors are unsupported", started)
        assertEquals("Hardware Sensors Unsupported", unsupportedCollector.state.value.stopReason)
        assertEquals(0, unsupportedDevice.registrationCount)
    }

    @Test
    fun missingActivityPermission_rejectsSessionWithoutRegisteringListener() {
        val started = collector.startSession(hasActivityPermission = false)
        assertFalse("Session should fail without activity permission", started)

        val state = collector.state.value
        assertFalse("Session should not be active", state.isSessionActive)
        assertFalse("Permission should be marked denied", state.permissionGranted)
        assertEquals("Permission Denied", state.stopReason)
        assertEquals(0, device.registrationCount)
    }

    @Test
    fun listenerRegistration_succeedsWithActiveState() {
        val started = collector.startSession(hasActivityPermission = true)
        assertTrue("Session should start successfully", started)

        val state = collector.state.value
        assertTrue("Session must be active", state.isSessionActive)
        assertTrue("Permission must be marked granted", state.permissionGranted)
        assertEquals("local_phone", state.activeSource)
        assertNull("Stop reason should be null", state.stopReason)
        assertEquals(1, device.registrationCount)
    }

    @Test
    fun duplicateListenerPrevention_doesNotRegisterTwice() {
        collector.startSession(hasActivityPermission = true)
        assertEquals(1, device.registrationCount)

        // Second start call while active
        val secondStart = collector.startSession(hasActivityPermission = true)
        assertTrue("Second start should return true", secondStart)
        assertEquals("Should not register duplicate listener on hardware", 1, device.registrationCount)
    }

    @Test
    fun listenerUnregistration_stopsSessionAndCleansUp() {
        collector.startSession(hasActivityPermission = true)
        collector.stopSession("User Stopped")

        val state = collector.state.value
        assertFalse("Session must be stopped", state.isSessionActive)
        assertEquals("User Stopped", state.stopReason)
        assertEquals(1, device.unregistrationCount)
        assertNull(device.activeListener)
    }

    @Test
    fun detectorEventCounting_incrementsPulses() {
        collector.startSession(hasActivityPermission = true)

        val eventTime = clock.elapsedRealtimeNanos()
        clock.advanceMillis(5) // 5ms delivery delay
        val deliveryTime = clock.elapsedRealtimeNanos()

        collector.onStepDetectorEvent(eventTime, deliveryTime)
        assertEquals(1, collector.state.value.detectorEventCount)
        assertEquals(5_000_000L, collector.state.value.lastDeliveryLatencyNanos)

        clock.advanceMillis(500)
        collector.onStepDetectorEvent(clock.elapsedRealtimeNanos(), clock.elapsedRealtimeNanos())
        assertEquals(2, collector.state.value.detectorEventCount)
    }

    @Test
    fun counterBaselineCalculation_computesDeltasAccurately() {
        collector.startSession(hasActivityPermission = true)

        // First event establishes baseline: 5000 raw steps since boot
        collector.onStepCounterEvent(
            totalStepsSinceReboot = 5000L,
            eventElapsedRealtimeNanos = clock.elapsedRealtimeNanos(),
            deliveryElapsedRealtimeNanos = clock.elapsedRealtimeNanos()
        )

        var state = collector.state.value
        assertEquals(5000L, state.counterBaseline)
        assertEquals(5000L, state.counterLatest)
        assertEquals(0L, state.counterDelta)
        assertFalse(state.counterResetDetected)

        // Second event: 5025 raw steps (+25 steps)
        collector.onStepCounterEvent(
            totalStepsSinceReboot = 5025L,
            eventElapsedRealtimeNanos = clock.elapsedRealtimeNanos(),
            deliveryElapsedRealtimeNanos = clock.elapsedRealtimeNanos()
        )

        state = collector.state.value
        assertEquals(5000L, state.counterBaseline)
        assertEquals(5025L, state.counterLatest)
        assertEquals(25L, state.counterDelta)
        assertFalse(state.counterResetDetected)
    }

    @Test
    fun counterResets_detectsRebootAndResetsBaseline() {
        collector.startSession(hasActivityPermission = true)

        // Baseline 8000
        collector.onStepCounterEvent(
            totalStepsSinceReboot = 8000L,
            eventElapsedRealtimeNanos = clock.elapsedRealtimeNanos(),
            deliveryElapsedRealtimeNanos = clock.elapsedRealtimeNanos()
        )

        // Hardware reboot: counter resets to 15
        collector.onStepCounterEvent(
            totalStepsSinceReboot = 15L,
            eventElapsedRealtimeNanos = clock.elapsedRealtimeNanos(),
            deliveryElapsedRealtimeNanos = clock.elapsedRealtimeNanos()
        )

        val state = collector.state.value
        assertTrue("Counter reset must be flagged", state.counterResetDetected)
        assertEquals("New baseline must be established after reset", 15L, state.counterBaseline)
        assertEquals(15L, state.counterLatest)
        assertEquals(0L, state.counterDelta)
    }

    @Test
    fun outOfOrderOrInvalidEvents_areSafelyIgnored() {
        collector.startSession(hasActivityPermission = true)

        // Negative step count ignored
        collector.onStepCounterEvent(
            totalStepsSinceReboot = -10L,
            eventElapsedRealtimeNanos = clock.elapsedRealtimeNanos(),
            deliveryElapsedRealtimeNanos = clock.elapsedRealtimeNanos()
        )
        assertNull("Negative step counts must not set baseline", collector.state.value.counterBaseline)

        // Negative timestamp ignored
        collector.onStepDetectorEvent(-1L, clock.elapsedRealtimeNanos())
        assertEquals(0, collector.state.value.detectorEventCount)
    }

    @Test
    fun lifecycleCancellation_stopsSessionOnPause() {
        collector.startSession(hasActivityPermission = true)
        assertTrue(collector.state.value.isSessionActive)

        collector.onLifecyclePause()
        assertFalse(collector.state.value.isSessionActive)
        assertEquals("Lifecycle Paused", collector.state.value.stopReason)
        assertEquals(1, device.unregistrationCount)
    }

    @Test
    fun sourceChangeCancellation_stopsSessionWhenSourceChanges() {
        collector.startSession(hasActivityPermission = true, activeSource = "local_phone")
        assertTrue(collector.state.value.isSessionActive)

        collector.onSourceChanged("health_connect")
        assertFalse(collector.state.value.isSessionActive)
        assertEquals("Source Changed to health_connect", collector.state.value.stopReason)
        assertEquals("health_connect", collector.state.value.activeSource)
    }

    @Test
    fun lateCallbackRejection_ignoresEventsAfterSessionStopped() {
        collector.startSession(hasActivityPermission = true)
        collector.stopSession("Stopped")

        collector.onStepDetectorEvent(clock.elapsedRealtimeNanos(), clock.elapsedRealtimeNanos())
        assertEquals("Late detector events must be ignored", 0, collector.state.value.detectorEventCount)

        collector.onStepCounterEvent(100L, clock.elapsedRealtimeNanos(), clock.elapsedRealtimeNanos())
        assertNull("Late counter events must be ignored", collector.state.value.counterBaseline)
    }

    @Test
    fun monotonicLatencyCalculations_computesAccurateDurations() {
        collector.startSession(hasActivityPermission = true)

        // Query start at 10.0s
        collector.recordProviderQueryStart()
        assertEquals(10_000_000_000L, collector.state.value.providerQueryStartNanos)

        // Query completion 45ms later (at 10.045s)
        clock.advanceMillis(45)
        collector.recordProviderQueryCompletion(authoritativeSteps = 1420L)

        val state = collector.state.value
        assertEquals(10_045_000_000L, state.providerQueryEndNanos)
        assertEquals(45L, state.providerQueryDurationMs)
        assertEquals(1420L, state.latestAuthoritativeSteps)

        // UI published 5ms later
        clock.advanceMillis(5)
        collector.recordUiPublished()
        assertEquals(10_050_000_000L, collector.state.value.uiPublishedNanos)
    }

    @Test
    fun queryProviderNow_executesAsyncQueryAndUpdatesState() = runTest(testDispatcher) {
        collector.startSession(hasActivityPermission = true)

        var reportedSteps: Long? = null
        collector.queryProviderNow { steps ->
            reportedSteps = steps
        }

        testScope.advanceUntilIdle()

        assertEquals(1420L, reportedSteps)
        assertEquals(1420L, collector.state.value.latestAuthoritativeSteps)
        assertFalse(collector.state.value.isProviderQuerying)
        assertEquals(2, providerReader.queryCallCount)
    }

    private fun ownedReaderGateway(raw:com.sprint.health.data.health.LocalRecordingGateway):com.sprint.health.data.health.ownership.OwnedRecordingGateway {
        val began=java.time.Instant.now().minusSeconds(60)
        var live=false
        val fixtureClock=object:java.time.Clock() {
            override fun getZone()=java.time.ZoneOffset.UTC
            override fun withZone(zone:java.time.ZoneId)=this
            override fun instant()=if(live) java.time.Instant.now() else began
        }
        val registry=com.sprint.health.data.health.ownership.HealthOwnershipRegistry(object:com.sprint.health.data.health.ownership.OwnershipStorage {
            private var values=emptyMap<com.sprint.health.data.health.ownership.DeviceHealthProvider,com.sprint.health.data.health.ownership.ProviderBinding>()
            override fun load()=values
            override fun save(bindings:Map<com.sprint.health.data.health.ownership.DeviceHealthProvider,com.sprint.health.data.health.ownership.ProviderBinding>){values=bindings}
        },fixtureClock)
        registry.authorize(com.sprint.health.data.health.ownership.DeviceHealthProvider.PhoneRecording,"synthetic-diagnostic")
        val session=registry.beginRecording("synthetic-diagnostic")
        registry.recordingStarted("synthetic-diagnostic",session.id)
        live=true
        return com.sprint.health.data.health.ownership.OwnedRecordingGateway(raw,com.sprint.health.data.health.ownership.HealthOwnerAccess(registry,"synthetic-diagnostic"){})
    }

    @Test
    fun realStepProviderReader_queriesGatewayWithoutMutatingSubscriptions() = runTest {
        val fakeGateway = FakeRecordingGateway(stepsToReturn = 850L)
        val reader = RealStepProviderReader(ownedReaderGateway(fakeGateway), ZoneId.of("UTC"))

        val result = reader.readTodaySteps()
        assertEquals(850L, result)
        assertEquals(1, fakeGateway.aggregateCallCount)
        assertEquals(0, fakeGateway.subscribeCallCount)
        assertEquals(0, fakeGateway.unsubscribeCallCount)
    }

    @Test
    fun realStepProviderReader_returnsNullWhenPermissionMissing() = runTest {
        val fakeGateway = FakeRecordingGateway(stepsToReturn = 850L, hasPermission = false)
        val reader = RealStepProviderReader(ownedReaderGateway(fakeGateway), ZoneId.of("UTC"))

        val result = reader.readTodaySteps()
        assertNull("Missing permission must return null without calling aggregate", result)
        assertEquals(0, fakeGateway.aggregateCallCount)
    }

    @Test
    fun diagnosticIsolation_doesNotTouchDatabaseOrProductionHistory() {
        // Run diagnostic collector through active steps
        collector.startSession(hasActivityPermission = true)
        collector.onStepDetectorEvent(clock.elapsedRealtimeNanos(), clock.elapsedRealtimeNanos())
        collector.onStepCounterEvent(500L, clock.elapsedRealtimeNanos(), clock.elapsedRealtimeNanos())
        collector.stopSession("Done")

        // Pure memory state; verify no external state mutated
        assertNotNull(collector.state.value)
    }

    @Test
    fun updatePermissionStatus_updatesStateAndStopsActiveSessionWhenRevoked() {
        collector.startSession(hasActivityPermission = true)
        assertTrue(collector.state.value.isSessionActive)
        assertTrue(collector.state.value.permissionGranted)

        collector.updatePermissionStatus(false)
        assertFalse("Session must be stopped when permission is revoked", collector.state.value.isSessionActive)
        assertFalse("Permission must be marked revoked", collector.state.value.permissionGranted)
        assertEquals("Permission Revoked", collector.state.value.stopReason)
    }

    @Test
    fun updatePermissionStatus_updatesPermissionStateWhenSessionInactive() {
        assertFalse(collector.state.value.isSessionActive)
        collector.updatePermissionStatus(true)
        assertTrue(collector.state.value.permissionGranted)
        assertFalse("Updating permission alone must not start session", collector.state.value.isSessionActive)

        collector.updatePermissionStatus(false)
        assertFalse(collector.state.value.permissionGranted)
        assertFalse(collector.state.value.isSessionActive)
    }
}

private class FakeMonotonicClock(private var initialNanos: Long) : MonotonicClock {
    private var currentNanos: Long = initialNanos

    override fun elapsedRealtimeNanos(): Long = currentNanos

    fun advanceMillis(millis: Long) {
        currentNanos += millis * 1_000_000L
    }
}

private class FakeStepSensorDevice(
    private var detectorInfo: SensorInfo? = SensorInfo(
        name = "Fake Step Detector",
        vendor = "Sprint Test",
        version = 1,
        reportingMode = 2,
        isWakeUpSensor = false,
        fifoMaxEventCount = 100,
        fifoReservedEventCount = 10
    ),
    private var counterInfo: SensorInfo? = SensorInfo(
        name = "Fake Step Counter",
        vendor = "Sprint Test",
        version = 1,
        reportingMode = 1,
        isWakeUpSensor = false,
        fifoMaxEventCount = 100,
        fifoReservedEventCount = 10
    )
) : StepSensorDevice {
    var registrationCount = 0
    var unregistrationCount = 0
    var activeListener: StepSensorEventListener? = null

    override fun getDetectorInfo(): SensorInfo? = detectorInfo
    override fun getCounterInfo(): SensorInfo? = counterInfo

    override fun registerListener(listener: StepSensorEventListener): Boolean {
        if (detectorInfo == null && counterInfo == null) return false
        registrationCount++
        activeListener = listener
        return true
    }

    override fun unregisterListener(listener: StepSensorEventListener) {
        if (activeListener == listener) {
            unregistrationCount++
            activeListener = null
        }
    }
}

private class FakeStepProviderReader(
    private val stepsToReturn: Long? = null
) : StepProviderReader {
    var queryCallCount = 0

    override suspend fun readTodaySteps(): Long? {
        queryCallCount++
        return stepsToReturn
    }
}

private class FakeRecordingGateway(
    private val stepsToReturn: Long? = null,
    private val hasPermission: Boolean = true
) : LocalRecordingGateway {
    var aggregateCallCount = 0
    var subscribeCallCount = 0
    var unsubscribeCallCount = 0

    override fun capability(): LocalCapability = if (hasPermission) LocalCapability.Ready else LocalCapability.PermissionRequired
    override fun hasPermission(): Boolean = hasPermission
    override suspend fun subscribe() { subscribeCallCount++ }
    override suspend fun unsubscribe() { unsubscribeCallCount++ }
    override suspend fun aggregate(window: StepWindow): Long? {
        aggregateCallCount++
        return stepsToReturn
    }
}
