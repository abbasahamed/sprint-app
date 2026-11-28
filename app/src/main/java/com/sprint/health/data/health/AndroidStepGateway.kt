package com.sprint.health.data.health

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ext.SdkExtensions
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class AndroidStepGateway(private val context: Context) : HealthMeasurementGateway {
    override fun availability(): HealthAvailability = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> HealthAvailability.Available
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
            if (Build.VERSION.SDK_INT < 34 && !legacyProviderInstalled()) {
                HealthAvailability.InstallRequired
            } else {
                HealthAvailability.UpdateRequired
            }
        }
        else -> HealthAvailability.Unsupported
    }

    override fun phoneRecordingSupported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            isPhoneRecordingSupported(
                sdkInt = Build.VERSION.SDK_INT,
                extensionVersion = SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE),
                hasStepCounterSensor = context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_STEP_COUNTER)
            )

    override suspend fun hasReadPermission(): Boolean =
        ReadStepsPermission in getGrantedPermissions()

    override suspend fun getGrantedPermissions(): Set<String> = try {
        HealthConnectClient.getOrCreate(context)
            .permissionController
            .getGrantedPermissions()
    } catch (_: Exception) {
        emptySet()
    }

    override suspend fun aggregate(window: StepWindow): StepAggregate? {
        val result = HealthConnectClient.getOrCreate(context).aggregate(
            AggregateRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(window.start, window.end)
            )
        )
        val count = result[StepsRecord.COUNT_TOTAL] ?: return null
        val source = if (result.dataOrigins.size > 1) StepSource.MultipleSources else StepSource.HealthConnect
        return StepAggregate(count, source)
    }

    override suspend fun aggregateDistance(window: StepWindow): DistanceAggregate? {
        val result = HealthConnectClient.getOrCreate(context).aggregate(
            AggregateRequest(
                metrics = setOf(DistanceRecord.DISTANCE_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(window.start, window.end)
            )
        )
        val length = result[DistanceRecord.DISTANCE_TOTAL] ?: return null
        val source = if (result.dataOrigins.size > 1) StepSource.MultipleSources else StepSource.HealthConnect
        return DistanceAggregate(length.inMeters, source)
    }

    override suspend fun aggregateActiveEnergy(window: StepWindow): EnergyAggregate? {
        val result = HealthConnectClient.getOrCreate(context).aggregate(
            AggregateRequest(
                metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(window.start, window.end)
            )
        )
        val energy = result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL] ?: return null
        val source = if (result.dataOrigins.size > 1) StepSource.MultipleSources else StepSource.HealthConnect
        return EnergyAggregate(energy.inKilocalories, source)
    }

    override suspend fun aggregateExerciseDuration(window: StepWindow): ExerciseDurationAggregate? {
        val result = HealthConnectClient.getOrCreate(context).aggregate(
            AggregateRequest(
                metrics = setOf(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(window.start, window.end)
            )
        )
        val duration = result[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL] ?: return null
        val source = if (result.dataOrigins.size > 1) StepSource.MultipleSources else StepSource.HealthConnect
        return ExerciseDurationAggregate(duration.seconds, source)
    }

    override suspend fun readSleepSessions(start: Instant, end: Instant, zone: ZoneId): List<SleepSession> {
        val client = HealthConnectClient.getOrCreate(context)
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = SleepSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end)
            )
        )
        return response.records.map { record ->
            val attributedDate = record.endTime.atZone(zone).toLocalDate()
            val durationMin = Duration.between(record.startTime, record.endTime).toMinutes().toInt().coerceAtLeast(0)
            val stages = record.stages.map { st ->
                SleepStage(
                    stage = st.stage,
                    startTime = st.startTime,
                    endTime = st.endTime
                )
            }
            SleepSession(
                id = record.metadata.id,
                startTime = record.startTime,
                endTime = record.endTime,
                durationMinutes = durationMin,
                attributedDate = attributedDate,
                title = record.title,
                notes = record.notes,
                stages = stages,
                source = StepSource.HealthConnect
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyProviderInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(LegacyProviderPackage, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        const val MinimumRecordingExtensionVersion = 20
        const val LegacyProviderPackage = "com.google.android.apps.healthdata"

        val ReadStepsPermission = HealthPermission.getReadPermission(StepsRecord::class)
        val ReadDistancePermission = HealthPermission.getReadPermission(DistanceRecord::class)
        val ReadActiveCaloriesPermission = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        val ReadExercisePermission = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        val ReadSleepPermission = HealthPermission.getReadPermission(SleepSessionRecord::class)

        val AllReadPermissions = setOf(
            ReadStepsPermission,
            ReadDistancePermission,
            ReadActiveCaloriesPermission,
            ReadExercisePermission,
            ReadSleepPermission
        )

        fun isPhoneRecordingSupported(
            sdkInt: Int,
            extensionVersion: Int,
            hasStepCounterSensor: Boolean
        ): Boolean =
            sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                extensionVersion >= MinimumRecordingExtensionVersion &&
                hasStepCounterSensor
    }
}
