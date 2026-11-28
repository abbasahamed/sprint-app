package com.sprint.health.data.health

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Main-thread owner of one bounded, in-memory snapshot. Each request replaces provider totals. */
class HealthConnectStepsRepository(
    private val gateway: StepGateway,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.systemUTC(),
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    private val locale: () -> Locale = Locale::getDefault
) : StepHistoryRepository {
    private val state = MutableStateFlow(newSnapshot())
    override val history = state.asStateFlow()
    var lastSuccessfulQuery: Instant? = null
        private set

    private var request: Job? = null
    private var generation = 0L
    private var active = false
    private var wasGranted = false
    private var denied = false
    private var firstObservedGrant: Instant? = null
    private var selectedDate: LocalDate? = null
    private var selectedWeek: LocalDate? = null

    private fun newSnapshot(): StepHistory {
        val zone = zoneId()
        return StepHistory(clock.instant().atZone(zone).toLocalDate(), zone)
    }

    override fun resume() {
        active = true
        refresh(hideUntilAuthorized = true)
    }

    override fun pause() {
        active = false
        generation++
        request?.cancel()
        state.value = newSnapshot()
    }

    override fun permissionResult(granted: Boolean) {
        denied = !granted
        refresh(hideUntilAuthorized = true)
    }

    override fun selectHistory(date: LocalDate?, week: LocalDate?) {
        if (selectedDate == date && selectedWeek == week) return
        selectedDate = date
        selectedWeek = week
        refresh(hideUntilAuthorized = false, supersede = true, reuseCurrentWeek = true)
    }

    override fun refresh() = refresh(hideUntilAuthorized = false)

    override fun refreshToday() = refresh(hideUntilAuthorized = false, todayOnly = true)

    private fun refresh(
        hideUntilAuthorized: Boolean,
        supersede: Boolean = false,
        reuseCurrentWeek: Boolean = false,
        todayOnly: Boolean = false
    ) {
        if (!active) return
        val base = newSnapshot()
        val calendarChanged = base.today != state.value.today || base.zone != state.value.zone
        if (!calendarChanged && !hideUntilAuthorized && !supersede && request?.isActive == true) return
        request?.cancel()
        val token = ++generation
        val old = history.value.takeIf { it.access == StepAccess.Granted && it.zone == base.zone }
        if (hideUntilAuthorized || calendarChanged) {
            state.value = base
        }
        val date = selectedDate
        val week = selectedWeek
        request = scope.launch {
            fun publish(snapshot: StepHistory) {
                if (token == generation) state.value = snapshot
            }

            try {
                val access = when (gateway.availability()) {
                    HealthAvailability.Available -> StepAccess.Granted
                    HealthAvailability.InstallRequired -> StepAccess.InstallRequired
                    HealthAvailability.UpdateRequired -> StepAccess.UpdateRequired
                    HealthAvailability.Unsupported -> StepAccess.Unsupported
                }
                if (access != StepAccess.Granted) {
                    publish(base.copy(access = access))
                    return@launch
                }
                if (!readPermission()) {
                    publish(base.copy(access = permissionNeeded()))
                    return@launch
                }
                currentCoroutineContext().ensureActive()
                wasGranted = true
                denied = false
                val now = clock.instant()
                val firstGrant = firstObservedGrant ?: now.also { firstObservedGrant = it }
                // An observation is an upper bound on the actual first grant, not the provider cutoff.
                val earliestCertain = firstGrant.minus(Duration.ofDays(30))
                val currentWeek = ActivityDates.week(ActivityDates.weekStart(base.today, locale()))
                val dates = buildSet {
                    add(base.today)
                    date?.let(::add)
                    week?.let { addAll(ActivityDates.week(it)) }
                    addAll(currentWeek)
                }.filter { it <= base.today }
                val reusable = if (old?.today == base.today) {
                    old.days.filter { (day, reading) ->
                        when {
                            todayOnly -> day < base.today && reading != StepMeasurement.Loading
                            reuseCurrentWeek -> day in currentWeek && (
                                reading == StepMeasurement.Missing ||
                                    (reading is StepMeasurement.Recorded && reading.freshness == StepMeasurement.Freshness.Current)
                                )
                            else -> false
                        }
                    }
                } else emptyMap()
                val granted = base.copy(access = StepAccess.Granted, phoneRecordingSupported = gateway.phoneRecordingSupported())
                val refreshing = dates.associateWith {
                    val reading = old?.days?.get(it) as? StepMeasurement.Recorded
                    reusable[it] ?: reading?.copy(freshness = StepMeasurement.Freshness.Refreshing) ?: StepMeasurement.Loading
                }
                publish(granted.copy(days = refreshing))
                val result = linkedMapOf<LocalDate, StepMeasurement>()
                for (day in dates) {
                    currentCoroutineContext().ensureActive()
                    val retained = reusable[day]
                    if (retained != null) {
                        result[day] = retained
                        continue
                    }
                    val window = ActivityDates.window(day, base.zone, now)
                    val olderCoverageUnknown = window != null && window.start < earliestCertain
                    result[day] = if (window == null) StepMeasurement.Missing else try {
                        val (aggregate) = withTimeoutOrNull(4_000L) { QueryResult(gateway.aggregate(window)) }
                            ?: error("Step aggregate timed out")
                        when {
                            aggregate != null -> StepMeasurement.Recorded(
                                aggregate.count, aggregate.source, clock.instant(),
                                coverageMayBeLimited = olderCoverageUnknown || aggregate.coverageMayBeLimited
                            )
                            olderCoverageUnknown -> StepMeasurement.Limited
                            else -> StepMeasurement.Missing
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        // A failed operation can race an external revoke. Check before using any cache.
                        if (!readPermission()) {
                            publish(base.copy(access = permissionNeeded()))
                            return@launch
                        }
                        if (error is SecurityException && olderCoverageUnknown) StepMeasurement.Limited
                        else (old?.days?.get(day) as? StepMeasurement.Recorded)
                            ?.copy(freshness = StepMeasurement.Freshness.Stale) ?: StepMeasurement.Error
                    }
                }
                currentCoroutineContext().ensureActive()
                if (!readPermission()) {
                    publish(base.copy(access = permissionNeeded()))
                    return@launch
                }
                if (result.values.any { it is StepMeasurement.Recorded || it == StepMeasurement.Missing })
                    lastSuccessfulQuery = clock.instant()
                publish(granted.copy(days = result.toMap()))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                publish(base.copy(access = StepAccess.Error))
            }
        }
    }

    private data class QueryResult(val aggregate: StepAggregate?)

    private suspend fun readPermission(): Boolean =
        withTimeoutOrNull(4_000L) { gateway.hasReadPermission() }
            ?: error("Step permission check timed out")

    private fun permissionNeeded(): StepAccess = when {
        wasGranted -> StepAccess.Revoked
        denied -> StepAccess.Denied
        else -> StepAccess.Required
    }
}
