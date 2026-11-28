package com.sprint.health.data.health

import java.time.Instant
import java.time.ZoneId

data class DistanceAggregate(val meters: Double, val source: StepSource = StepSource.HealthConnect)
data class EnergyAggregate(val kilocalories: Double, val source: StepSource = StepSource.HealthConnect)
data class ExerciseDurationAggregate(val durationSeconds: Long, val source: StepSource = StepSource.HealthConnect)

interface HealthMeasurementGateway : StepGateway {
    suspend fun getGrantedPermissions(): Set<String>
    suspend fun aggregateDistance(window: StepWindow): DistanceAggregate?
    suspend fun aggregateActiveEnergy(window: StepWindow): EnergyAggregate?
    suspend fun aggregateExerciseDuration(window: StepWindow): ExerciseDurationAggregate?
    suspend fun readSleepSessions(start: Instant, end: Instant, zone: ZoneId): List<SleepSession>
}
