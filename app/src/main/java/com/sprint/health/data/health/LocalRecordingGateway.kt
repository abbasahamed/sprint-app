package com.sprint.health.data.health

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.fitness.FitnessLocal
import com.google.android.gms.fitness.LocalRecordingClient
import com.google.android.gms.fitness.data.LocalDataType
import com.google.android.gms.fitness.data.LocalField
import com.google.android.gms.fitness.request.LocalDataReadRequest
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class LocalCapability { Ready, PermissionRequired, PlayServicesMissing, PlayServicesUpdateRequired, SensorMissing, Error }

interface LocalRecordingGateway {
    fun capability(): LocalCapability
    fun hasPermission(): Boolean
    suspend fun subscribe()
    suspend fun unsubscribe()
    /** Null means the provider returned no points; zero is an actual returned aggregate. */
    suspend fun aggregate(window: StepWindow): Long?
    suspend fun readOwnedWindow(window: StepWindow): LocalWindowReading = aggregate(window)?.let { LocalWindowReading.Recorded(it) } ?: LocalWindowReading.Missing
}

class PlayServicesRecordingGateway(context: Context) : LocalRecordingGateway {
    private val app = context.applicationContext
    private val client by lazy { FitnessLocal.getLocalRecordingClient(app) }

    override fun hasPermission(): Boolean = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(app, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    override fun capability(): LocalCapability {
        if (!app.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_STEP_COUNTER) &&
            !app.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_STEP_DETECTOR)) return LocalCapability.SensorMissing
        val status = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(
            app, LocalRecordingClient.LOCAL_RECORDING_CLIENT_MIN_VERSION_CODE)
        if (status != ConnectionResult.SUCCESS) return when (status) {
            ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED -> LocalCapability.PlayServicesUpdateRequired
            ConnectionResult.SERVICE_MISSING, ConnectionResult.SERVICE_DISABLED -> LocalCapability.PlayServicesMissing
            else -> LocalCapability.Error
        }
        return if (hasPermission()) LocalCapability.Ready else LocalCapability.PermissionRequired
    }

    override suspend fun subscribe() {
        if (Build.VERSION.SDK_INT >= 29 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("Missing ACTIVITY_RECOGNITION permission")
        }
        client.subscribe(LocalDataType.TYPE_STEP_COUNT_DELTA).awaitResult()
    }
    override suspend fun unsubscribe() { client.unsubscribe(LocalDataType.TYPE_STEP_COUNT_DELTA).awaitResult() }

    override suspend fun aggregate(window: StepWindow): Long? = (readOwnedWindow(window) as? LocalWindowReading.Recorded)?.count

    override suspend fun readOwnedWindow(window: StepWindow): LocalWindowReading {
        require(window.start < window.end)
        val request = LocalDataReadRequest.Builder()
            .aggregate(LocalDataType.TYPE_STEP_COUNT_DELTA)
            .bucketByTime(1, TimeUnit.DAYS)
            .setTimeRange(recordingBoundaryStart(window.start).toEpochMilli(), window.end.toEpochMilli(), TimeUnit.MILLISECONDS)
            .build()
        val points = client.readData(request).awaitResult().buckets.flatMap { bucket ->
            bucket.dataSets.flatMap { it.dataPoints }
        }
        return partitionRecordingWindow(window,points.map { point ->
            RecordingPoint(java.time.Instant.ofEpochMilli(point.getStartTime(TimeUnit.MILLISECONDS)),
                java.time.Instant.ofEpochMilli(point.getEndTime(TimeUnit.MILLISECONDS)),point.getValue(LocalField.FIELD_STEPS).asInt().toLong())
        })
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (!continuation.isActive) return@addOnCompleteListener
        if (task.isSuccessful) continuation.resume(task.result)
        else continuation.resumeWithException(task.exception ?: IllegalStateException("Recording API task failed"))
    }
}

sealed interface LocalWindowReading {
    data class Recorded(val count:Long):LocalWindowReading
    data object Missing:LocalWindowReading
    data object CannotPartition:LocalWindowReading
}
data class RecordingPoint(val start:java.time.Instant,val end:java.time.Instant,val count:Long)
internal fun partitionRecordingWindow(window:StepWindow,points:List<RecordingPoint>):LocalWindowReading {
    require(window.start<window.end)
    if(points.isEmpty()) return LocalWindowReading.Missing
    points.forEach { require(it.count>=0 && it.start<it.end) }
    if(points.any { it.start<window.start || it.end>window.end }) return LocalWindowReading.CannotPartition
    val ordered=points.sortedBy { it.start }
    if(ordered.zipWithNext().any { (first,second) -> first.end>second.start }) return LocalWindowReading.CannotPartition
    return LocalWindowReading.Recorded(points.fold(0L) { sum,p -> Math.addExact(sum,p.count) })
}

/** SDK/Room timestamps have millisecond precision. Round starts inward, never
 * down into another owner's interval. Ends are truncated inward by toEpochMilli. */
internal fun recordingBoundaryStart(value:java.time.Instant):java.time.Instant =
    if(value.nano % 1_000_000==0) value else java.time.Instant.ofEpochMilli(Math.addExact(value.toEpochMilli(),1))
