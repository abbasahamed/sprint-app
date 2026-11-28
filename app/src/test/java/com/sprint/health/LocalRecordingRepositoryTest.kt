package com.sprint.health

import com.sprint.health.data.health.*
import com.sprint.health.data.local.dao.LocalStepDayDao
import com.sprint.health.data.local.entity.LocalStepDayEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class LocalRecordingRepositoryTest {
    private val now = Instant.parse("2026-11-14T12:00:00Z")
    private val date = LocalDate.parse("2026-11-14")
    private class MutableClock(var value: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = value
    }

    private class Prefs : StepSourcePreferenceStore {
        override var enabled = false
        override var sessionId: String? = null
        override var startedAt: Instant? = null
        override var mode = StepSourceMode.Connected
        override fun activate(id: String, start: Instant): Boolean {
            sessionId = id; startedAt = start; enabled = true; mode = StepSourceMode.Phone; return true
        }
        override fun deactivate(): Boolean { enabled = false; return true }
        override fun select(mode: StepSourceMode): Boolean { this.mode = mode; return true }
    }

    private class Gateway : LocalRecordingGateway {
        var permission = true
        var supported = true
        var count: Long? = null
        var subscribes = 0
        var unsubscribes = 0
        var queries = 0
        override fun capability() = if (!supported) LocalCapability.SensorMissing else if (!permission)
            LocalCapability.PermissionRequired else LocalCapability.Ready
        override fun hasPermission() = permission
        override suspend fun subscribe() { subscribes++ }
        override suspend fun unsubscribe() { unsubscribes++ }
        override suspend fun aggregate(window: StepWindow): Long? { queries++; return count }
    }

    private class Ledger : LocalStepDayDao {
        var replaces = 0
        val rows = mutableMapOf<Triple<String, String, String>, LocalStepDayEntity>()
        override suspend fun daysForDates(dates: List<String>) = rows.values.filter { it.localDate in dates }
        override suspend fun days(sessionId: String, dates: List<String>) = rows.values.filter { it.sessionId == sessionId && it.localDate in dates }
        override suspend fun day(sessionId: String, date: String, zone: String) = rows[Triple(sessionId, date, zone)]
        override suspend fun replace(day: LocalStepDayEntity) {
            replaces++
            rows[Triple(day.sessionId, day.localDate, day.timeZoneId)] = day
        }
    }

    @Test fun explicitStartIsIdempotentAndProviderTotalsReplaceNotSum() = runTest {
        val gateway = Gateway().apply { count = 1_000 }
        val ledger = Ledger()
        val prefs = Prefs()
        val clock = MutableClock(now)
        val repo = LocalRecordingRepository(gateway, ledger, prefs, this, clock, { ZoneOffset.UTC }, { Locale.US })
        repo.resume()
        repo.start()
        advanceUntilIdle()
        clock.value = now.plusSeconds(60)
        repo.refresh()
        advanceUntilIdle()
        assertEquals(1, gateway.subscribes)
        assertEquals(1_000L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count)
        gateway.count = 1_250
        repo.refresh()
        advanceUntilIdle()
        assertEquals(1_250L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count)
        assertEquals(1, ledger.rows.size)
        repo.start()
        advanceUntilIdle()
        assertEquals(1, gateway.subscribes)
        repo.stop()
        advanceUntilIdle()
        repo.stop()
        advanceUntilIdle()
        assertEquals(1, gateway.unsubscribes)
        assertEquals(1_250L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count)
    }

    @Test fun permissionRevocationStopsReadsWithoutDeletingSavedHistory() = runTest {
        val gateway = Gateway().apply { count = 48 }
        val prefs = Prefs()
        val ledger = Ledger()
        val clock = MutableClock(now)
        val repo = LocalRecordingRepository(gateway, ledger, prefs, this, clock)
        repo.resume(); repo.start(); advanceUntilIdle()
        clock.value = now.plusSeconds(60)
        repo.refresh(); advanceUntilIdle()
        val priorQueries = gateway.queries
        gateway.permission = false
        repo.permissionResult(false)
        advanceUntilIdle()
        assertFalse(prefs.enabled)
        assertEquals(priorQueries, gateway.queries)
        assertEquals(48L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count)
        assertEquals(1, ledger.rows.size)
    }

    @Test fun missingAndActualZeroAreDistinctAndNoPreSubscriptionBackfill() = runTest {
        val gateway = Gateway()
        val clock = MutableClock(now)
        val repo = LocalRecordingRepository(gateway, Ledger(), Prefs(), this, clock)
        repo.resume(); repo.start(); advanceUntilIdle()
        clock.value = now.plusSeconds(60)
        repo.refresh(); advanceUntilIdle()
        assertEquals(StepMeasurement.Missing, repo.history.value.measurement(date))
        gateway.count = 0
        repo.refresh(); advanceUntilIdle()
        assertEquals(0L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count)
        assertEquals(StepMeasurement.Missing, repo.history.value.measurement(date.minusDays(1)))
    }

    @Test fun narrowerRetentionQueryCannotEraseCompleteSavedDayButCorrectionCanDecrease() = runTest {
        val dao = Ledger()
        val base = LocalStepDayEntity("session", "2026-11-10", "UTC", 900, 100, 300, 1000, RecordingCoverage.CompleteWindow.name)
        dao.reconcile(base)
        dao.reconcile(base.copy(count = 200, windowStart = 200, queriedAt = 2000,
            coverage = RecordingCoverage.RetentionLimited.name))
        assertEquals(900L, dao.day("session", "2026-11-10", "UTC")?.count)
        dao.reconcile(base.copy(count = 700, queriedAt = 3000))
        assertEquals(700L, dao.day("session", "2026-11-10", "UTC")?.count)
    }

    @Test fun connectedAndPhoneTotalsNeverAddAcrossModeChanges() = runTest {
        val prefs = Prefs()
        val gateway = Gateway().apply { count = 5_000 }
        val clock = MutableClock(now)
        val connected = HealthConnectStepsRepository(object : StepGateway {
            override fun availability() = HealthAvailability.Available
            override fun phoneRecordingSupported() = false
            override suspend fun hasReadPermission() = true
            override suspend fun aggregate(window: StepWindow) = StepAggregate(5_000)
        }, this, clock)
        val phone = LocalRecordingRepository(gateway, Ledger(), prefs, this, clock)
        val coordinator = StepSourceCoordinator(connected, phone, prefs, backgroundScope)
        coordinator.resume()
        advanceUntilIdle()
        runCurrent()
        assertEquals(5_000L, (coordinator.history.value.measurement(date) as StepMeasurement.Recorded).count)
        phone.start()
        advanceUntilIdle()
        clock.value = now.plusSeconds(60)
        coordinator.refresh()
        advanceUntilIdle()
        runCurrent()
        assertEquals(StepSourceMode.Phone, coordinator.mode.value)
        val local = coordinator.history.value.measurement(date) as StepMeasurement.Recorded
        assertEquals(StepSource.SprintPhone, local.source)
        assertEquals(5_000L, local.count)
        coordinator.chooseConnected()
        advanceUntilIdle()
        runCurrent()
        assertEquals(StepSourceMode.Connected, coordinator.mode.value)
        assertEquals(5_000L, (coordinator.history.value.measurement(date) as StepMeasurement.Recorded).count)
    }

    @Test fun daylightSavingDatesUseActualCalendarBoundaries() {
        val zone = ZoneId.of("America/New_York")
        val spring = ActivityDates.window(LocalDate.parse("2026-03-08"), zone, Instant.parse("2026-03-10T00:00:00Z"))!!
        val fall = ActivityDates.window(LocalDate.parse("2026-11-01"), zone, Instant.parse("2026-11-03T00:00:00Z"))!!
        assertEquals(23, java.time.Duration.between(spring.start, spring.end).toHours())
        assertEquals(25, java.time.Duration.between(fall.start, fall.end).toHours())
    }

    @Test fun stopWithSaveFailureOffersRecoveryAndCanForceStopWithoutSave() = runTest {
        var failAggregate = false
        val gateway = object : LocalRecordingGateway {
            var unsubscribes = 0
            override fun capability() = LocalCapability.Ready
            override fun hasPermission() = true
            override suspend fun subscribe() {}
            override suspend fun unsubscribe() { unsubscribes++ }
            override suspend fun aggregate(window: StepWindow): Long? {
                if (failAggregate) throw IllegalStateException("Database/Provider error")
                return 500L
            }
        }
        val ledger = Ledger()
        val prefs = Prefs()
        val clock = MutableClock(now)
        val repo = LocalRecordingRepository(gateway, ledger, prefs, this, clock)

        repo.resume()
        repo.start()
        advanceUntilIdle()
        clock.value = now.plusSeconds(60)
        repo.refresh()
        advanceUntilIdle()
        assertTrue(prefs.enabled)
        assertEquals(500L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count)

        // Make history persistence fail on normal stop
        failAggregate = true
        var normalStopResult: Boolean? = null
        repo.stop(saveRemainder = true) { normalStopResult = it }
        advanceUntilIdle()

        assertFalse(normalStopResult ?: true)
        assertEquals(RecordingStatus.Failed, repo.state.value.status)
        assertTrue(repo.state.value.message?.contains("retry stopping") == true)
        assertTrue(prefs.enabled) // State not lost
        assertEquals(0, gateway.unsubscribes)
        assertEquals(500L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count) // Saved data intact

        // Force stop without saving remainder recovers cleanly
        var forceStopResult: Boolean? = null
        repo.stop(saveRemainder = false) { forceStopResult = it }
        advanceUntilIdle()

        assertTrue(forceStopResult ?: false)
        assertEquals(RecordingStatus.Disabled, repo.state.value.status)
        assertFalse(prefs.enabled)
        assertEquals(1, gateway.unsubscribes)
        assertEquals(500L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count) // Prior records preserved
    }

    @Test fun rapidSourceSwitchingDoesNotCorruptHistoryOrAllowLateCallbackOverwrite() = runTest {
        val prefs = Prefs()
        val gateway = Gateway().apply { count = 3_000 }
        val clock = MutableClock(now)
        val connectedGateway = object : StepGateway {
            override fun availability() = HealthAvailability.Available
            override fun phoneRecordingSupported() = false
            override suspend fun hasReadPermission() = true
            override suspend fun aggregate(window: StepWindow) = StepAggregate(8_599)
        }
        val connected = HealthConnectStepsRepository(connectedGateway, this, clock)
        val phone = LocalRecordingRepository(gateway, Ledger(), prefs, this, clock)
        val coordinator = StepSourceCoordinator(connected, phone, prefs, backgroundScope)

        coordinator.resume()
        advanceUntilIdle()
        runCurrent()
        assertEquals(StepSourceMode.Connected, coordinator.mode.value)
        assertEquals(8_599L, (coordinator.history.value.measurement(date) as StepMeasurement.Recorded).count)

        // Start phone recording
        phone.start()
        advanceUntilIdle()
        clock.value = now.plusSeconds(60)
        coordinator.refresh()
        advanceUntilIdle()
        runCurrent()
        assertEquals(StepSourceMode.Phone, coordinator.mode.value)
        assertEquals(3_000L, (coordinator.history.value.measurement(date) as StepMeasurement.Recorded).count)

        // Rapid switching back and forth
        coordinator.chooseConnected()
        assertEquals(StepSourceMode.Connected, coordinator.mode.value)
        assertEquals(8_599L, (coordinator.history.value.measurement(date) as StepMeasurement.Recorded).count)

        coordinator.choosePhone()
        assertEquals(StepSourceMode.Phone, coordinator.mode.value)
        assertEquals(3_000L, (coordinator.history.value.measurement(date) as StepMeasurement.Recorded).count)

        coordinator.chooseConnected()
        assertEquals(StepSourceMode.Connected, coordinator.mode.value)
        assertEquals(8_599L, (coordinator.history.value.measurement(date) as StepMeasurement.Recorded).count)
    }

    @Test fun reconcileRejectsNegativeCountsOrInvertedWindows() = runTest {
        val dao = Ledger()
        try {
            dao.reconcile(LocalStepDayEntity("session", "2026-11-14", "UTC", -10, 100, 200, 1000, "CurrentPartial"))
            fail("Expected IllegalArgumentException on negative count")
        } catch (_: IllegalArgumentException) {}

        try {
            dao.reconcile(LocalStepDayEntity("session", "2026-11-14", "UTC", 100, 300, 200, 1000, "CurrentPartial"))
            fail("Expected IllegalArgumentException on inverted window")
        } catch (_: IllegalArgumentException) {}
    }

    @Test fun sameDayMultipleRecordingSessionsSafelySumNonOverlappingIntervals() = runTest {
        // Morning session: 08:00 - 11:00 UTC (2,000 steps)
        val morningStart = Instant.parse("2026-11-14T08:00:00Z").toEpochMilli()
        val morningEnd = Instant.parse("2026-11-14T11:00:00Z").toEpochMilli()
        val morningEntity = LocalStepDayEntity(
            sessionId = "session-morning-uuid",
            localDate = "2026-11-14",
            timeZoneId = "UTC",
            count = 2_000L,
            windowStart = morningStart,
            windowEnd = morningEnd,
            queriedAt = morningEnd,
            coverage = RecordingCoverage.StartedMidDay.name
        )

        // Evening session: 17:00 - 20:00 UTC (3,000 steps)
        val eveningStart = Instant.parse("2026-11-14T17:00:00Z").toEpochMilli()
        val eveningEnd = Instant.parse("2026-11-14T20:00:00Z").toEpochMilli()
        val eveningEntity = LocalStepDayEntity(
            sessionId = "session-evening-uuid",
            localDate = "2026-11-14",
            timeZoneId = "UTC",
            count = 3_000L,
            windowStart = eveningStart,
            windowEnd = eveningEnd,
            queriedAt = eveningEnd,
            coverage = RecordingCoverage.CurrentPartial.name
        )

        val measurement = reconcileDayCandidates(listOf(morningEntity, eveningEntity))
        assertNotNull(measurement)
        assertTrue(measurement is StepMeasurement.Recorded)
        val recorded = measurement as StepMeasurement.Recorded
        // Non-overlapping intervals safely sum: 2,000 + 3,000 = 5,000
        assertEquals(5_000L, recorded.count)
        assertEquals(StepSource.SprintPhone, recorded.source)
        // Discloses that coverage is limited due to unrecorded midday gap
        assertTrue(recorded.coverageMayBeLimited)
        assertEquals(Instant.ofEpochMilli(eveningEnd), recorded.updatedAt)
    }

    @Test fun overlappingSameDaySessionsNeverBlindlyAddSteps() = runTest {
        // Conflicting or overlapping intervals on same date (e.g. clock adjustments or multi-session overlap)
        val session1 = LocalStepDayEntity(
            sessionId = "session-1",
            localDate = "2026-11-14",
            timeZoneId = "UTC",
            count = 4_000L,
            windowStart = Instant.parse("2026-11-14T08:00:00Z").toEpochMilli(),
            windowEnd = Instant.parse("2026-11-14T17:00:00Z").toEpochMilli(),
            queriedAt = Instant.parse("2026-11-14T17:00:00Z").toEpochMilli(),
            coverage = RecordingCoverage.StartedMidDay.name
        )

        // Session 2 overlaps from 12:00 to 17:00
        val session2 = LocalStepDayEntity(
            sessionId = "session-2",
            localDate = "2026-11-14",
            timeZoneId = "UTC",
            count = 5_000L,
            windowStart = Instant.parse("2026-11-14T12:00:00Z").toEpochMilli(),
            windowEnd = Instant.parse("2026-11-14T20:00:00Z").toEpochMilli(),
            queriedAt = Instant.parse("2026-11-14T20:00:00Z").toEpochMilli(),
            coverage = RecordingCoverage.CurrentPartial.name
        )

        val measurement = reconcileDayCandidates(listOf(session1, session2))
        assertNotNull(measurement)
        assertTrue(measurement is StepMeasurement.Recorded)
        val recorded = measurement as StepMeasurement.Recorded
        // NEVER blindly add (which would be 9,000 steps with duplicate steps from 12:00 to 17:00).
        // Selects highest count / widest window candidate (5,000) and marks limited coverage.
        assertEquals(5_000L, recorded.count)
        assertTrue(recorded.coverageMayBeLimited)
    }

    @Test fun timezoneShiftOnPhysicalIntervalsDoesNotDuplicateIfOverlapping() = runTest {
        val physicalStart = Instant.parse("2026-11-14T10:00:00Z").toEpochMilli()
        val physicalEnd = Instant.parse("2026-11-14T18:00:00Z").toEpochMilli()

        // Same physical recording window stored under different timeZoneId tags
        val entry1 = LocalStepDayEntity(
            sessionId = "session-tz1",
            localDate = "2026-11-14",
            timeZoneId = "America/New_York",
            count = 3_500L,
            windowStart = physicalStart,
            windowEnd = physicalEnd,
            queriedAt = physicalEnd,
            coverage = RecordingCoverage.CurrentPartial.name
        )
        val entry2 = LocalStepDayEntity(
            sessionId = "session-tz2",
            localDate = "2026-11-14",
            timeZoneId = "Europe/London",
            count = 3_500L,
            windowStart = physicalStart,
            windowEnd = physicalEnd,
            queriedAt = physicalEnd + 1000,
            coverage = RecordingCoverage.CurrentPartial.name
        )

        val measurement = reconcileDayCandidates(listOf(entry1, entry2))
        assertNotNull(measurement)
        val recorded = measurement as StepMeasurement.Recorded
        // Identical physical window must NOT sum to 7,000
        assertEquals(3_500L, recorded.count)
    }

    @Test fun refreshTodayQueriesOnlyTodayAndImmediatelyUpdatesInMemorySnapshot() = runTest {
        val gateway = Gateway().apply { count = 100 }
        val ledger = Ledger()
        val prefs = Prefs()
        val clock = MutableClock(now)
        val repo = LocalRecordingRepository(gateway, ledger, prefs, this, clock)

        repo.resume()
        repo.start()
        advanceUntilIdle()

        clock.value = now.plusSeconds(10)
        repo.refresh()
        advanceUntilIdle()

        assertEquals(100L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count)
        val queriesBefore = gateway.queries
        val replacesBefore = ledger.replaces

        // Step count increments while walking
        gateway.count = 145
        clock.value = now.plusSeconds(13)
        repo.refreshToday()
        advanceUntilIdle()

        // Confirmed: exactly 1 query executed (only today's window, not entire week)
        assertEquals(queriesBefore + 1, gateway.queries)
        // Confirmed: memory state updated immediately to 145
        assertEquals(145L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count)
        // Confirmed: Room ledger received the updated entity
        assertEquals(replacesBefore + 1, ledger.replaces)
        assertEquals(145L, ledger.rows.values.first { it.localDate == date.toString() }.count)
    }

    @Test fun refreshTodayPreservesEarlierSameDayRecordingSessions() = runTest {
        val gateway = Gateway().apply { count = 150 }
        val ledger = Ledger()
        val prefs = Prefs()
        val morningStart = Instant.parse("2026-11-14T08:00:00Z").toEpochMilli()
        val morningEnd = Instant.parse("2026-11-14T10:00:00Z").toEpochMilli()
        // Prior morning session recorded in Room
        ledger.reconcile(LocalStepDayEntity(
            sessionId = "session-morning",
            localDate = date.toString(),
            timeZoneId = "UTC",
            count = 2_000L,
            windowStart = morningStart,
            windowEnd = morningEnd,
            queriedAt = morningEnd,
            coverage = RecordingCoverage.StartedMidDay.name
        ))

        val clock = MutableClock(Instant.parse("2026-11-14T14:00:00Z"))
        val repo = LocalRecordingRepository(gateway, ledger, prefs, this, clock)

        repo.resume()
        repo.start()
        advanceUntilIdle()

        clock.value = clock.value.plusSeconds(3)
        repo.refreshToday()
        advanceUntilIdle()

        // Earlier morning 2,000 steps + current 150 steps = 2,150 steps!
        val reading = repo.history.value.measurement(date) as StepMeasurement.Recorded
        assertEquals(2_150L, reading.count)
        assertTrue(reading.coverageMayBeLimited)
    }

    @Test fun refreshTodayUpdatesQueryWindowAndMetadataEvenWhenCountUnchanged() = runTest {
        val gateway = Gateway().apply { count = 250 }
        val ledger = Ledger()
        val prefs = Prefs()
        val clock = MutableClock(now)
        val repo = LocalRecordingRepository(gateway, ledger, prefs, this, clock)

        repo.resume()
        repo.start()
        advanceUntilIdle()

        clock.value = now.plusSeconds(10)
        repo.refreshToday()
        advanceUntilIdle()

        assertEquals(250L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count)
        val queriesBefore = gateway.queries
        val initialWindowEnd = ledger.rows.values.first { it.localDate == date.toString() }.windowEnd

        // Another tick fires 3 seconds later, but step count is unchanged
        val nextTime = now.plusSeconds(13)
        clock.value = nextTime
        repo.refreshToday()
        advanceUntilIdle()

        // Confirmed: query executed
        assertEquals(queriesBefore + 1, gateway.queries)
        // Confirmed: memory state remains 250
        assertEquals(250L, (repo.history.value.measurement(date) as StepMeasurement.Recorded).count)
        // Confirmed: windowEnd and queriedAt are updated to nextTime, preserving reconciliation metadata
        val updatedRow = ledger.rows.values.first { it.localDate == date.toString() }
        assertEquals(nextTime.toEpochMilli(), updatedRow.windowEnd)
        assertEquals(nextTime.toEpochMilli(), updatedRow.queriedAt)
        assertTrue(updatedRow.windowEnd > initialWindowEnd)
    }
}
