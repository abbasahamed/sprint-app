package com.sprint.health.feature.today

import com.sprint.health.data.health.HealthConnectMeasurementsRepository
import com.sprint.health.data.health.StepHistoryRepository
import com.sprint.health.data.health.StepAccess
import com.sprint.health.data.health.StepMeasurement
import com.sprint.health.data.health.StepSourceCoordinator
import com.sprint.health.feature.health.stepSourceAttribution
import com.sprint.health.data.repository.DEFAULT_HYDRATION_GOAL_ML
import com.sprint.health.data.repository.DEFAULT_STEP_GOAL
import com.sprint.health.data.repository.HydrationRepository
import com.sprint.health.data.repository.StepGoalRepository
import com.sprint.health.ui.components.SprintMetricDisplay
import java.time.LocalDate

const val DefaultStepGoal = DEFAULT_STEP_GOAL

class ConnectedTodayDataProvider(
    val repository: StepHistoryRepository,
    val measurementsRepository: HealthConnectMeasurementsRepository? = null,
    val stepGoalRepository: StepGoalRepository? = null,
    val hydrationRepository: HydrationRepository? = null
) : TodayDataProvider {
    override val today: LocalDate get() = repository.history.value.today
    override val isDevelopment = false

    override fun steps(date: LocalDate): Long? =
        (repository.history.value.measurement(date) as? StepMeasurement.Recorded)?.count

    override fun measurements(date: LocalDate): TodayMeasurements {
        val history = repository.history.value
        val measurement = history.measurement(date)
        val display = when (history.access) {
            StepAccess.Checking -> SprintMetricDisplay.Unavailable.Loading
            StepAccess.Required, StepAccess.Denied -> SprintMetricDisplay.Unavailable.PermissionRequired
            StepAccess.Revoked -> SprintMetricDisplay.Unavailable.PermissionRevoked
            StepAccess.Unsupported, StepAccess.InstallRequired, StepAccess.UpdateRequired -> SprintMetricDisplay.Unavailable.Unsupported
            StepAccess.Error -> SprintMetricDisplay.Unavailable.Error
            StepAccess.Granted -> when (measurement) {
                is StepMeasurement.Recorded -> SprintMetricDisplay.Reading(
                    "",
                    when (measurement.freshness) {
                        StepMeasurement.Freshness.Current -> SprintMetricDisplay.Freshness.Current
                        StepMeasurement.Freshness.Refreshing -> SprintMetricDisplay.Freshness.Refreshing
                        StepMeasurement.Freshness.Stale -> SprintMetricDisplay.Freshness.Stale
                    }
                )
                StepMeasurement.Loading -> SprintMetricDisplay.Unavailable.Loading
                StepMeasurement.Error -> SprintMetricDisplay.Unavailable.Error
                StepMeasurement.Limited -> SprintMetricDisplay.Unavailable.LimitedHistory
                StepMeasurement.Future, StepMeasurement.Missing -> SprintMetricDisplay.Unavailable.Missing
            }
        }

        val healthHistory = measurementsRepository?.history?.value
        val distanceDisplay = healthHistory?.distance(date) ?: SprintMetricDisplay.Unavailable.Missing
        val energyDisplay = healthHistory?.energy(date) ?: SprintMetricDisplay.Unavailable.Missing
        val activeTimeDisplay = healthHistory?.activeTime(date) ?: SprintMetricDisplay.Unavailable.Missing
        val sleepDisplay = healthHistory?.sleep(date) ?: SprintMetricDisplay.Unavailable.Missing
        val sleepSession = healthHistory?.days?.get(date)?.sleep

        val mode = (repository as? StepSourceCoordinator)?.mode?.value
        return TodayMeasurements(
            steps = (measurement as? StepMeasurement.Recorded)?.count,
            stepState = display,
            goal = DefaultStepGoal,
            stepSource = stepSourceAttribution(mode, measurement),
            stepCoverageMayBeLimited = (measurement as? StepMeasurement.Recorded)?.coverageMayBeLimited == true,
            distance = distanceDisplay,
            energy = energyDisplay,
            activeTime = activeTimeDisplay,
            sleep = sleepDisplay,
            sleepSession = sleepSession,
            hydrationMl = 0,
            hydrationGoalMl = DEFAULT_HYDRATION_GOAL_ML
        )
    }
}
