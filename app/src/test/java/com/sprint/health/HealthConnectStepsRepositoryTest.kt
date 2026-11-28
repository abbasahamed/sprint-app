package com.sprint.health

import com.sprint.health.data.health.*
import com.sprint.health.feature.trends.TrendsCalculations
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class HealthConnectStepsRepositoryTest {
    private val now = Instant.parse("2026-11-14T12:00:00Z")
    private val today = LocalDate.parse("2026-11-14")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    private class Gateway : StepGateway {
        var status = HealthAvailability.Available
        var permission = true
        var reads = mutableListOf<StepWindow>()
        var read: suspend (StepWindow) -> StepAggregate? = { null }

        override fun availability() = status
        override fun phoneRecordingSupported() = true
        override suspend fun hasReadPermission() = permission
        override suspend fun aggregate(window: StepWindow): StepAggregate? {
            reads.add(window)
            return read(window)
        }
    }

    @Test fun unavailableProvidersNeverQueryPermissionOrRecords() = runTest {
        val gateway = Gateway()
        val repository = HealthConnectStepsRepository(gateway, this, clock)
        for ((status, access) in listOf(
            HealthAvailability.Unsupported to StepAccess.Unsupported,
            HealthAvailability.InstallRequired to StepAccess.InstallRequired,
            HealthAvailability.UpdateRequired to StepAccess.UpdateRequired
        )) {
            gateway.status = status
            repository.resume()
            advanceUntilIdle()
            assertEquals(access, repository.history.value.access)
        }
        assertTrue(gateway.reads.isEmpty())
    }

    @Test fun grantDenialAndRevokeClearProtectedState() = runTest {
        val gateway = Gateway().apply {
            permission = false
            read = { StepAggregate(42L) }
        }
        val repository = HealthConnectStepsRepository(gateway, this, clock)
        repository.resume()
        advanceUntilIdle()
        assertEquals(StepAccess.Required, repository.history.value.access)
        repository.permissionResult(false)
        advanceUntilIdle()
        assertEquals(StepAccess.Denied, repository.history.value.access)
        gateway.permission = true
        repository.permissionResult(true)
        advanceUntilIdle()
        assertEquals(StepAccess.Granted, repository.history.value.access)
        assertEquals(42L, (repository.history.value.measurement(today) as StepMeasurement.Recorded).count)

        gateway.permission = false
        repository.resume()
        advanceUntilIdle()
        assertEquals(StepAccess.Revoked, repository.history.value.access)
        assertTrue(repository.history.value.days.isEmpty())

        gateway.permission = true
        repository.resume()
        advanceUntilIdle()
        assertEquals(StepAccess.Granted, repository.history.value.access)
    }

    @Test fun distinguishesMissingZeroAndLargeRecordAndReplacesPreviousTotal() = runTest {
        val gateway = Gateway()
        val repository = HealthConnectStepsRepository(gateway, this, clock, { ZoneOffset.UTC }, { Locale.US })
        gateway.read = { window ->
            when (window.start.atZone(ZoneOffset.UTC).toLocalDate()) {
                today -> StepAggregate(Long.MAX_VALUE, StepSource.MultipleSources)
                today.minusDays(1) -> StepAggregate(0L)
                else -> null
            }
        }
        repository.resume()
        advanceUntilIdle()
        val history = repository.history.value
        assertEquals(StepMeasurement.Missing, history.measurement(today.minusDays(2)))
        assertEquals(StepMeasurement.Future, history.measurement(today.plusDays(1)))
        assertEquals(0L, (history.measurement(today.minusDays(1)) as StepMeasurement.Recorded).count)
        assertEquals(StepMeasurement.Recorded(Long.MAX_VALUE, StepSource.MultipleSources, now), history.measurement(today))
        assertEquals(now, gateway.reads.first().end)

        gateway.read = { StepAggregate(15L) }
        repository.refresh()
        repository.refresh()
        advanceUntilIdle()
        assertEquals(2, gateway.reads.count { it.end == now })
        assertEquals(15L, (repository.history.value.measurement(today) as StepMeasurement.Recorded).count)
    }

    @Test fun historicalRestrictionAndProviderErrorHaveDifferentStates() = runTest {
        val gateway = Gateway()
        val repository = HealthConnectStepsRepository(gateway, this, clock, { ZoneOffset.UTC })
        val oldDate = today.minusMonths(2)
        gateway.read = { window ->
            if (window.start == oldDate.atStartOfDay(ZoneOffset.UTC).toInstant()) throw SecurityException()
            if (window.end == now) error("provider failure")
            null
        }
        repository.selectHistory(oldDate, oldDate)
        repository.resume()
        advanceUntilIdle()
        assertEquals(StepMeasurement.Limited, repository.history.value.measurement(oldDate))
        assertEquals(StepMeasurement.Error, repository.history.value.measurement(today))
        assertEquals(StepMeasurement.Limited, repository.history.value.measurement(oldDate.plusDays(1)))
    }

    @Test fun authorizedRefreshShowsLastReadingAndRevokeAfterFailurePurgesIt() = runTest {
        val gateway = Gateway().apply { read = { StepAggregate(15L) } }
        val repository = HealthConnectStepsRepository(gateway, this, clock)
        repository.resume()
        advanceUntilIdle()

        val released = CompletableDeferred<Unit>()
        gateway.read = {
            released.await()
            error("provider failure")
        }
        repository.refresh()
        runCurrent()
        assertEquals(StepMeasurement.Freshness.Refreshing,
            (repository.history.value.measurement(today) as StepMeasurement.Recorded).freshness)
        released.complete(Unit)
        advanceUntilIdle()
        assertEquals(StepMeasurement.Freshness.Stale,
            (repository.history.value.measurement(today) as StepMeasurement.Recorded).freshness)

        gateway.read = {
            gateway.permission = false
            throw SecurityException()
        }
        repository.refresh()
        advanceUntilIdle()
        assertEquals(StepAccess.Revoked, repository.history.value.access)
        assertTrue(repository.history.value.days.isEmpty())
    }

    @Test fun lateHistoryRequestCannotReplaceMoreRecentSelection() = runTest {
        val gateway = Gateway()
        val repository = HealthConnectStepsRepository(gateway, this, clock, { ZoneOffset.UTC })
        val older = today.minusDays(14)
        val newer = today.minusDays(8)
        val allowOlderResponse = CompletableDeferred<Unit>()
        var olderStarted = false
        gateway.read = {
            when (it.start.atZone(ZoneOffset.UTC).toLocalDate()) {
                older -> withContext(NonCancellable) {
                    olderStarted = true
                    allowOlderResponse.await()
                    StepAggregate(33L)
                }
                newer -> StepAggregate(76L)
                else -> null
            }
        }
        repository.resume()
        advanceUntilIdle()
        repository.selectHistory(older, null)
        runCurrent()
        assertTrue(olderStarted)
        repository.selectHistory(newer, null)
        runCurrent()
        allowOlderResponse.complete(Unit)
        advanceUntilIdle()
        assertEquals(76L, (repository.history.value.measurement(newer) as StepMeasurement.Recorded).count)
        assertFalse(repository.history.value.days.containsKey(older))
    }

    @Test fun revocationDuringQueryInvalidatesLateResult() = runTest {
        val gateway = Gateway()
        val repository = HealthConnectStepsRepository(gateway, this, clock)
        val release = CompletableDeferred<Unit>()
        gateway.read = { withContext(NonCancellable) { release.await(); StepAggregate(11L) } }
        repository.resume()
        runCurrent()
        gateway.permission = false
        repository.resume()
        runCurrent()
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(StepAccess.Revoked, repository.history.value.access)
        assertTrue(repository.history.value.days.isEmpty())
    }

    @Test fun timezoneChangeDiscardsPriorViewingDateAndRequeries() = runTest {
        val gateway = Gateway().apply { read = { StepAggregate(5L) } }
        var zone: ZoneId = ZoneOffset.UTC
        val repository = HealthConnectStepsRepository(gateway, this, clock, { zone }, { Locale.US })
        repository.resume()
        advanceUntilIdle()
        assertEquals(today, repository.history.value.today)
        zone = ZoneId.of("Pacific/Auckland")
        repository.refresh()
        advanceUntilIdle()
        assertEquals(today.plusDays(1), repository.history.value.today)
        assertEquals(zone, repository.history.value.zone)
        assertEquals(Instant.parse("2026-11-14T11:00:00Z"), gateway.reads.last { it.end == now }.start)
    }

    @Test fun windowsFollowLocalMidnightAndLocaleWeekAcrossYearBoundary() {
        val zone = ZoneId.of("America/New_York")
        val spring = ActivityDates.window(LocalDate.parse("2026-03-08"), zone, now)!!
        val fall = ActivityDates.window(LocalDate.parse("2026-11-01"), zone, now)!!
        assertEquals(23L, Duration.between(spring.start, spring.end).toHours())
        assertEquals(25L, Duration.between(fall.start, fall.end).toHours())
        val nextDay = ActivityDates.window(LocalDate.parse("2026-03-09"), zone, now)!!
        assertEquals(spring.end, nextDay.start)
        assertEquals(24L, Duration.between(nextDay.start, nextDay.end).toHours())
        val midnight = today.atStartOfDay(ZoneOffset.UTC).toInstant()
        assertNull(ActivityDates.window(today, ZoneOffset.UTC, midnight))
        assertNull(ActivityDates.window(today.plusDays(1), ZoneOffset.UTC, now))
        val newYear = LocalDate.parse("2026-01-01")
        assertEquals(LocalDate.parse("2025-12-28"), ActivityDates.weekStart(newYear, Locale.US))
        assertEquals(LocalDate.parse("2025-12-29"), ActivityDates.weekStart(newYear, Locale.UK))
    }

    @Test fun combinedTotalsCannotWrapAndGoalAdherenceExcludesUnfinishedDay() {
        val values = mapOf(today.minusDays(2) to Long.MAX_VALUE, today.minusDays(1) to 0L, today to 4L)
        assertEquals(Long.MAX_VALUE, TrendsCalculations.totalSteps(values))
        assertEquals(3_074_457_345_618_258_604L, TrendsCalculations.averageStepsPerRecordedDay(values))
        assertEquals(1 to 2, TrendsCalculations.goalsAchieved(
            TrendsCalculations.goalEligibleDays(values, today, 10_000L), 10_000L
        ))
    }

    @Test fun phoneRecordingCapabilityBoundaryTests() {
        // Android 13: native recording unsupported regardless of extension or sensor
        assertFalse(
            AndroidStepGateway.isPhoneRecordingSupported(
                sdkInt = 33,
                extensionVersion = 20,
                hasStepCounterSensor = true
            )
        )
        // Android 14, Extension 10: unsupported
        assertFalse(
            AndroidStepGateway.isPhoneRecordingSupported(
                sdkInt = 34,
                extensionVersion = 10,
                hasStepCounterSensor = true
            )
        )
        // Android 14, Extension 19: unsupported
        assertFalse(
            AndroidStepGateway.isPhoneRecordingSupported(
                sdkInt = 34,
                extensionVersion = 19,
                hasStepCounterSensor = true
            )
        )
        // Android 14, Extension 20: supported (when step counter sensor present)
        assertTrue(
            AndroidStepGateway.isPhoneRecordingSupported(
                sdkInt = 34,
                extensionVersion = 20,
                hasStepCounterSensor = true
            )
        )
        // Android 14, Extension 20 without step counter sensor: unsupported
        assertFalse(
            AndroidStepGateway.isPhoneRecordingSupported(
                sdkInt = 34,
                extensionVersion = 20,
                hasStepCounterSensor = false
            )
        )
        // Android 15+ (API 35), Extension 21+: supported
        assertTrue(
            AndroidStepGateway.isPhoneRecordingSupported(
                sdkInt = 35,
                extensionVersion = 21,
                hasStepCounterSensor = true
            )
        )
        // Android 16 (API 36), Extension 25+: supported
        assertTrue(
            AndroidStepGateway.isPhoneRecordingSupported(
                sdkInt = 36,
                extensionVersion = 25,
                hasStepCounterSensor = true
            )
        )
    }
}
