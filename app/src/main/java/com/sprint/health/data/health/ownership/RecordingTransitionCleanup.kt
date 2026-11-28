package com.sprint.health.data.health.ownership

import androidx.room.withTransaction
import com.sprint.health.data.health.*
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.LocalStepDayEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Cleanup capability is frozen to the former owner/session, never a new account.
 * Caller drains account operations before invoking, and closes that DB afterwards.
 */
object RecordingTransitionCleanup {
    val mutex=Mutex()
    suspend fun finish(registry:HealthOwnershipRegistry,owner:String,db:SprintDatabase,gateway:LocalRecordingGateway,
                       discardRemainder:Boolean=false,clock:Clock=Clock.systemUTC()):Boolean=mutex.withLock {
        val p=DeviceHealthProvider.PhoneRecording
        val initial=registry.binding(p)
        if(initial.owner!=owner || initial.phase==RecordingPhase.Idle) return@withLock true
        val frozen=registry.beginStop(owner)
        val session=frozen.session ?: return@withLock false
        fun validate() { val b=registry.binding(p);check(b.owner==owner && b.generation==frozen.generation && b.phase==RecordingPhase.Closing && b.session==session) }
        try {
            validate()
            if(!discardRemainder) {
                check(gateway.hasPermission()) { "Saving requires current recording permission" }
                val end=checkNotNull(session.end)
                val cutoff=recordingBoundaryStart(maxOf(session.start,clock.instant().minus(Duration.ofDays(10))))
                val zone=ZoneId.systemDefault()
                var day=cutoff.atZone(zone).toLocalDate()
                while(day<=end.atZone(zone).toLocalDate()) {
                    val begin=maxOf(cutoff,day.atStartOfDay(zone).toInstant())
                    val until=minOf(end,day.plusDays(1).atStartOfDay(zone).toInstant())
                    if(begin<until) {
                        validate();check(gateway.hasPermission())
                        val reading=gateway.readOwnedWindow(StepWindow(begin,until))
                        check(reading!=LocalWindowReading.CannotPartition) { "Cannot safely partition unsaved provider history" }
                        val count=(reading as? LocalWindowReading.Recorded)?.count
                        validate();check(gateway.hasPermission())
                        if(count!=null) db.withTransaction {
                            validate();require(count>=0)
                            db.localStepDayDao().reconcile(LocalStepDayEntity(session.id,day.toString(),zone.id,count,begin.toEpochMilli(),until.toEpochMilli(),clock.millis(),RecordingCoverage.Unknown.name))
                            validate();check(gateway.hasPermission())
                        }
                    }
                    day=day.plusDays(1)
                }
            }
            validate();gateway.unsubscribe();validate()
            registry.recordingStopped(owner,session.id)
            true
        } catch (_:Exception) { false } // Durable Closing barrier intentionally remains.
    }
    /** Explicit, disclosed discard is the only recovery for unattributed legacy history. */
    suspend fun discardUnattributed(registry:HealthOwnershipRegistry,gateway:LocalRecordingGateway):Boolean=mutex.withLock {
        val b=registry.binding(DeviceHealthProvider.PhoneRecording)
        check(b.phase==RecordingPhase.LegacyUnknown && b.owner==null)
        try { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { gateway.unsubscribe() };check(registry.binding(DeviceHealthProvider.PhoneRecording)==b);registry.recordingStopped(null,null);true }
        catch (_:Exception) { false }
    }
}
