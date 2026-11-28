package com.sprint.health

import com.sprint.health.data.health.*
import com.sprint.health.ui.components.SprintMetricDisplay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class HealthConnectMeasurementsRepositoryTest {
    private val now = Instant.parse("2026-11-14T12:00:00Z")
    private val today = LocalDate.parse("2026-11-14")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    private class FakeHealthGateway : HealthMeasurementGateway {
        var availabilityStatus: HealthAvailability = HealthAvailability.Available
        var grantedPermissions: MutableSet<String> = mutableSetOf(
            AndroidStepGateway.ReadStepsPermission,
            AndroidStepGateway.ReadDistancePermission,
            AndroidStepGateway.ReadActiveCaloriesPermission,
            AndroidStepGateway.ReadExercisePermission,
            AndroidStepGateway.ReadSleepPermission
        )

        var distanceResult: ((StepWindow) -> DistanceAggregate?) = { null }
        var energyResult: ((StepWindow) -> EnergyAggregate?) = { null }
        var exerciseResult: ((StepWindow) -> ExerciseDurationAggregate?) = { null }
        var sleepResult: ((Instant, Instant, ZoneId) -> List<SleepSession>) = { _, _, _ -> emptyList() }

        override fun availability(): HealthAvailability = availabilityStatus
        override fun phoneRecordingSupported(): Boolean = true
        override suspend fun hasReadPermission(): Boolean =
            AndroidStepGateway.ReadStepsPermission in grantedPermissions

        override suspend fun getGrantedPermissions(): Set<String> = grantedPermissions.toSet()

        override suspend fun aggregate(window: StepWindow): StepAggregate? = null

        override suspend fun aggregateDistance(window: StepWindow): DistanceAggregate? =
            distanceResult(window)

        override suspend fun aggregateActiveEnergy(window: StepWindow): EnergyAggregate? =
            energyResult(window)

        override suspend fun aggregateExerciseDuration(window: StepWindow): ExerciseDurationAggregate? =
            exerciseResult(window)

        override suspend fun readSleepSessions(
            start: Instant,
            end: Instant,
            zone: ZoneId
        ): List<SleepSession> = sleepResult(start, end, zone)
    }

    @Test
    fun distanceAndEnergyConversionCorrectness() = runTest {
        val gateway = FakeHealthGateway().apply {
            distanceResult = { window ->
                if (window.start.atZone(ZoneOffset.UTC).toLocalDate() == today) {
                    DistanceAggregate(meters = 5250.0, source = StepSource.HealthConnect)
                } else null
            }
            energyResult = { window ->
                if (window.start.atZone(ZoneOffset.UTC).toLocalDate() == today) {
                    EnergyAggregate(kilocalories = 384.7, source = StepSource.HealthConnect)
                } else null
            }
        }

        val repository = HealthConnectMeasurementsRepository(
            gateway = gateway,
            scope = this,
            clock = clock,
            zoneId = { ZoneOffset.UTC },
            locale = { Locale.US }
        )

        repository.resume()
        advanceUntilIdle()

        val history = repository.history.value
        assertEquals(MetricAccess.Granted, history.distanceAccess)
        assertEquals(MetricAccess.Granted, history.energyAccess)

        val day = history.days[today]
        assertNotNull(day)
        assertNotNull(day?.distance)
        assertEquals(5.25, day!!.distance!!.kilometers, 0.001)
        assertEquals(5250.0 / 1609.344, day.distance!!.miles, 0.001)

        assertNotNull(day.energy)
        assertEquals(385, day.energy!!.roundedKcal)

        // Formatted display values
        val distDisplay = history.distance(today, isMetric = true)
        assertTrue(distDisplay is SprintMetricDisplay.Reading)
        assertEquals("5.3", (distDisplay as SprintMetricDisplay.Reading).value)

        val energyDisplay = history.energy(today)
        assertTrue(energyDisplay is SprintMetricDisplay.Reading)
        assertEquals("385", (energyDisplay as SprintMetricDisplay.Reading).value)
    }

    @Test
    fun honestDistinctionBetweenMissingAndZero() = runTest {
        val yesterday = today.minusDays(1)
        val gateway = FakeHealthGateway().apply {
            distanceResult = { window ->
                val date = window.start.atZone(ZoneOffset.UTC).toLocalDate()
                when (date) {
                    today -> DistanceAggregate(meters = 0.0) // Explicit zero
                    yesterday -> null // Missing, no records
                    else -> null
                }
            }
        }

        val repository = HealthConnectMeasurementsRepository(
            gateway = gateway,
            scope = this,
            clock = clock,
            zoneId = { ZoneOffset.UTC },
            locale = { Locale.US }
        )

        repository.resume()
        advanceUntilIdle()

        val history = repository.history.value
        // Today has explicit zero -> Reading("0.0")
        val todayDist = history.distance(today, isMetric = true)
        assertTrue(todayDist is SprintMetricDisplay.Reading)
        assertEquals("0.0", (todayDist as SprintMetricDisplay.Reading).value)

        // Yesterday was null -> Unavailable.Missing ("—")
        val yesterdayDist = history.distance(yesterday, isMetric = true)
        assertEquals(SprintMetricDisplay.Unavailable.Missing, yesterdayDist)
    }

    @Test
    fun partialPermissionGrantsAndRevocationLifecycle() = runTest {
        val gateway = FakeHealthGateway().apply {
            // Only Distance permission granted; Energy, Exercise, and Sleep withheld
            grantedPermissions.clear()
            grantedPermissions.add(AndroidStepGateway.ReadDistancePermission)
            distanceResult = { DistanceAggregate(meters = 3200.0) }
            energyResult = { EnergyAggregate(kilocalories = 200.0) }
        }

        val repository = HealthConnectMeasurementsRepository(
            gateway = gateway,
            scope = this,
            clock = clock,
            zoneId = { ZoneOffset.UTC },
            locale = { Locale.US }
        )

        repository.resume()
        advanceUntilIdle()

        var history = repository.history.value
        assertEquals(MetricAccess.Granted, history.distanceAccess)
        assertEquals(MetricAccess.Required, history.energyAccess)
        assertEquals(MetricAccess.Required, history.exerciseAccess)
        assertEquals(MetricAccess.Required, history.sleepAccess)

        // Distance displays reading, energy displays PermissionRequired
        assertTrue(history.distance(today) is SprintMetricDisplay.Reading)
        assertEquals(SprintMetricDisplay.Unavailable.PermissionRequired, history.energy(today))
        assertEquals(SprintMetricDisplay.Unavailable.PermissionRequired, history.activeTime(today))
        assertEquals(SprintMetricDisplay.Unavailable.PermissionRequired, history.sleep(today))

        // On pause, in-memory protected caches are flushed
        repository.pause()
        history = repository.history.value
        assertTrue(history.days.isEmpty())
        assertEquals(MetricAccess.Checking, history.distanceAccess)
    }

    @Test
    fun overnightSleepWakeDateAttribution() = runTest {
        val bedTime = Instant.parse("2026-11-13T23:15:00Z")
        val wakeTime = Instant.parse("2026-11-14T07:05:00Z")
        val overnightSession = SleepSession(
            id = "sleep_session_1",
            startTime = bedTime,
            endTime = wakeTime,
            durationMinutes = 470,
            attributedDate = LocalDate.parse("2026-11-14"), // Wake date is today
            stages = listOf(
                SleepStage(stage = 4, startTime = bedTime, endTime = bedTime.plusSeconds(3600)), // Light
                SleepStage(stage = 5, startTime = bedTime.plusSeconds(3600), endTime = bedTime.plusSeconds(7200)), // Deep
                SleepStage(stage = 6, startTime = bedTime.plusSeconds(7200), endTime = wakeTime) // REM
            )
        )

        val gateway = FakeHealthGateway().apply {
            sleepResult = { _, _, _ -> listOf(overnightSession) }
        }

        val repository = HealthConnectMeasurementsRepository(
            gateway = gateway,
            scope = this,
            clock = clock,
            zoneId = { ZoneOffset.UTC },
            locale = { Locale.US }
        )

        repository.resume()
        advanceUntilIdle()

        val history = repository.history.value
        val todaySleep = history.days[today]?.sleep
        assertNotNull(todaySleep)
        assertEquals(LocalDate.parse("2026-11-14"), todaySleep?.attributedDate)
        assertEquals("7h 50m", todaySleep?.formattedDuration)
        assertEquals(3, todaySleep?.stages?.size)

        // Ensure overnight sleep is NOT attributed to Nov 13 (bedtime date)
        val yesterdaySleep = history.days[today.minusDays(1)]?.sleep
        assertNull(yesterdaySleep)
    }

    @Test
    fun absenceOfSleepStagesHandledWithoutFabrication() = runTest {
        val bedTime = Instant.parse("2026-11-13T23:00:00Z")
        val wakeTime = Instant.parse("2026-11-14T06:30:00Z")
        val sessionWithoutStages = SleepSession(
            id = "sleep_basic_1",
            startTime = bedTime,
            endTime = wakeTime,
            durationMinutes = 450,
            attributedDate = today,
            stages = emptyList() // No sensor stages recorded
        )

        val gateway = FakeHealthGateway().apply {
            sleepResult = { _, _, _ -> listOf(sessionWithoutStages) }
        }

        val repository = HealthConnectMeasurementsRepository(
            gateway = gateway,
            scope = this,
            clock = clock,
            zoneId = { ZoneOffset.UTC },
            locale = { Locale.US }
        )

        repository.resume()
        advanceUntilIdle()

        val history = repository.history.value
        val sleep = history.days[today]?.sleep
        assertNotNull(sleep)
        assertEquals("7h 30m", sleep?.formattedDuration)
        assertTrue(sleep!!.stages.isEmpty()) // Empty list preserved honestly
    }

    @Test
    fun sourceIsolationPreserved() = runTest {
        val gateway = FakeHealthGateway().apply {
            distanceResult = { DistanceAggregate(meters = 4000.0, source = StepSource.HealthConnect) }
            energyResult = { EnergyAggregate(kilocalories = 250.0, source = StepSource.HealthConnect) }
            exerciseResult = { ExerciseDurationAggregate(durationSeconds = 1800L, source = StepSource.HealthConnect) }
        }

        val repository = HealthConnectMeasurementsRepository(
            gateway = gateway,
            scope = this,
            clock = clock,
            zoneId = { ZoneOffset.UTC },
            locale = { Locale.US }
        )

        repository.resume()
        advanceUntilIdle()

        val history = repository.history.value
        val day = history.days[today]
        assertEquals(StepSource.HealthConnect, day?.distance?.source)
        assertEquals(StepSource.HealthConnect, day?.energy?.source)
        assertEquals(StepSource.HealthConnect, day?.exerciseDuration?.source)
    }
}
