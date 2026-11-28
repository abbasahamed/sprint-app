package com.sprint.health.data.health

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class HealthConnectMeasurementsRepository(
    private val gateway: HealthMeasurementGateway,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.systemUTC(),
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    private val locale: () -> Locale = Locale::getDefault
) {
    private val state = MutableStateFlow(newSnapshot())
    val history = state.asStateFlow()

    private var request: Job? = null
    private var generation = 0L
    private var active = false

    private fun newSnapshot(): HealthHistory {
        val zone = zoneId()
        val today = clock.instant().atZone(zone).toLocalDate()
        return HealthHistory(today = today, zone = zone)
    }

    fun resume() {
        active = true
        refresh()
    }

    fun pause() {
        active = false
        generation++
        request?.cancel()
        state.value = newSnapshot()
    }

    fun permissionResult() {
        refresh()
    }

    fun refresh(todayOnly: Boolean = false) {
        if (!active) return
        val base = newSnapshot()
        request?.cancel()
        val token = ++generation

        request = scope.launch {
            fun publish(snapshot: HealthHistory) {
                if (token == generation) state.value = snapshot
            }

            try {
                val availability = gateway.availability()
                if (availability != HealthAvailability.Available) {
                    val fallback = when (availability) {
                        HealthAvailability.InstallRequired,
                        HealthAvailability.UpdateRequired,
                        HealthAvailability.Unsupported -> MetricAccess.Unsupported
                        HealthAvailability.Available -> MetricAccess.Granted
                    }
                    publish(
                        base.copy(
                            distanceAccess = fallback,
                            energyAccess = fallback,
                            exerciseAccess = fallback,
                            sleepAccess = fallback
                        )
                    )
                    return@launch
                }

                val granted = try {
                    gateway.getGrantedPermissions()
                } catch (_: Exception) {
                    emptySet()
                }

                val distanceAccess = if (AndroidStepGateway.ReadDistancePermission in granted) MetricAccess.Granted else MetricAccess.Required
                val energyAccess = if (AndroidStepGateway.ReadActiveCaloriesPermission in granted) MetricAccess.Granted else MetricAccess.Required
                val exerciseAccess = if (AndroidStepGateway.ReadExercisePermission in granted) MetricAccess.Granted else MetricAccess.Required
                val sleepAccess = if (AndroidStepGateway.ReadSleepPermission in granted) MetricAccess.Granted else MetricAccess.Required

                val currentWeek = ActivityDates.week(ActivityDates.weekStart(base.today, locale()))
                val dates = buildSet {
                    add(base.today)
                    addAll(currentWeek)
                }.filter { it <= base.today }

                val now = clock.instant()
                val currentDays = state.value.days.toMutableMap()

                // 1. Query sleep sessions across the entire query range if permitted
                val sleepByDate = mutableMapOf<LocalDate, SleepSession>()
                if (sleepAccess == MetricAccess.Granted) {
                    val oldestDate = dates.minOrNull() ?: base.today
                    // Extend start window to previous evening to catch overnight sleep attributed to oldest date
                    val sleepQueryStart = oldestDate.minusDays(1).atStartOfDay(base.zone).plusHours(18).toInstant()
                    val sleepQueryEnd = minOf(base.today.plusDays(1).atStartOfDay(base.zone).toInstant(), now)

                    try {
                        val sessions = withTimeoutOrNull(4_000L) {
                            gateway.readSleepSessions(sleepQueryStart, sleepQueryEnd, base.zone)
                        } ?: emptyList()

                        // Group by wake date
                        for (session in sessions) {
                            val wakeDate = session.attributedDate
                            val existing = sleepByDate[wakeDate]
                            if (existing == null || session.endTime > existing.endTime) {
                                sleepByDate[wakeDate] = session
                            }
                        }
                    } catch (_: Exception) {
                        // Sleep query failed gracefully
                    }
                }

                // 2. Query aggregates per date for distance, energy, and exercise
                val updatedMeasurements = mutableMapOf<LocalDate, DailyHealthMeasurements>()

                for (day in dates) {
                    currentCoroutineContext().ensureActive()
                    if (todayOnly && day < base.today && day in currentDays) {
                        updatedMeasurements[day] = currentDays[day]!!
                        continue
                    }

                    val window = ActivityDates.window(day, base.zone, now)
                    var distance: DistanceMeasurement? = null
                    var energy: ActiveEnergyMeasurement? = null
                    var exercise: ExerciseDurationMeasurement? = null

                    if (window != null) {
                        if (distanceAccess == MetricAccess.Granted) {
                            try {
                                val agg = withTimeoutOrNull(2_000L) { gateway.aggregateDistance(window) }
                                if (agg != null) distance = DistanceMeasurement(agg.meters, agg.source, now)
                            } catch (_: Exception) {}
                        }

                        if (energyAccess == MetricAccess.Granted) {
                            try {
                                val agg = withTimeoutOrNull(2_000L) { gateway.aggregateActiveEnergy(window) }
                                if (agg != null) energy = ActiveEnergyMeasurement(agg.kilocalories, agg.source, now)
                            } catch (_: Exception) {}
                        }

                        if (exerciseAccess == MetricAccess.Granted) {
                            try {
                                val agg = withTimeoutOrNull(2_000L) { gateway.aggregateExerciseDuration(window) }
                                if (agg != null) exercise = ExerciseDurationMeasurement(agg.durationSeconds, agg.source, now)
                            } catch (_: Exception) {}
                        }
                    }

                    val sleep = sleepByDate[day]
                    updatedMeasurements[day] = DailyHealthMeasurements(
                        date = day,
                        distance = distance,
                        energy = energy,
                        exerciseDuration = exercise,
                        sleep = sleep
                    )
                }

                publish(
                    base.copy(
                        distanceAccess = distanceAccess,
                        energyAccess = energyAccess,
                        exerciseAccess = exerciseAccess,
                        sleepAccess = sleepAccess,
                        days = updatedMeasurements
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                publish(
                    base.copy(
                        distanceAccess = MetricAccess.Error,
                        energyAccess = MetricAccess.Error,
                        exerciseAccess = MetricAccess.Error,
                        sleepAccess = MetricAccess.Error
                    )
                )
            }
        }
    }
}
