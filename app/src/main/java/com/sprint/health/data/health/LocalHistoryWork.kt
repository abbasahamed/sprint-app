package com.sprint.health.data.health

import android.content.Context
import androidx.work.*
import com.sprint.health.BackendConfiguration
import com.sprint.health.data.health.ownership.*
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.LocalStepDayEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Immutable work capability; old input without an ownership generation is rejected. */
data class RecordingWorkToken(val owner:String,val generation:Long,val session:String,val start:Long) {
    fun validate(registry:HealthOwnershipRegistry) {
        check(registry.state(DeviceHealthProvider.PhoneRecording,owner)!=HealthOwnershipState.StorageFailure)
        val b=registry.binding(DeviceHealthProvider.PhoneRecording)
        check(b.owner==owner && b.generation==generation && b.phase==RecordingPhase.Active && b.selected &&
            b.authorization==HealthAuthorization.ForwardOnly && b.session?.id==session && b.session.start.toEpochMilli()==start)
    }
    companion object {
        fun capture(registry:HealthOwnershipRegistry,owner:String):RecordingWorkToken? {
            val b=registry.binding(DeviceHealthProvider.PhoneRecording);val s=b.session ?: return null
            return RecordingWorkToken(owner,b.generation,s.id,s.start.toEpochMilli()).takeIf { runCatching { it.validate(registry) }.isSuccess }
        }
    }
}

/** Daily best-effort persistence. Never subscribes or derives an owner from current login. */
class LocalHistoryWork(context:Context,parameters:WorkerParameters):CoroutineWorker(context,parameters) {
    override suspend fun doWork():Result=storageMutex.withLock {
        val user=inputData.getString("account_id")
        val guest=inputData.getBoolean("explicit_guest",false)
        if(user==null && !guest) return@withLock Result.success()
        val registry=DeviceHealthOwnership.get(applicationContext)
        val owner=DeviceHealthOwnership.owner(user)
        val token=RecordingWorkToken(owner,inputData.getLong("health_generation",-1),
            inputData.getString("recording_session") ?: return@withLock Result.success(),inputData.getLong("session_start",-1))
        fun valid() {
            check(!isStopped)
            check(BackendConfiguration.sessionStore(applicationContext).getSession()?.userId==user)
            if (user != null) check(com.sprint.health.data.privacy.DeletionJournal(applicationContext).stage(user) == null)
            token.validate(registry)
        }
        if(runCatching { valid() }.isFailure) return@withLock Result.success()
        val raw=PlayServicesRecordingGateway(applicationContext)
        if(!raw.hasPermission()) {
            runCatching { registry.revoke(DeviceHealthProvider.PhoneRecording,owner) }
            cancel(applicationContext,user)
            return@withLock Result.success()
        }
        if(raw.capability()!=LocalCapability.Ready) return@withLock Result.retry()
        // Do not recreate a deleted account's database. Deletion takes this same
        // mutex; authentication and registry are checked again under that lock.
        if(user!=null && !applicationContext.getDatabasePath("sprint_health_user_${SprintDatabase.hashAccountId(user)}.db").exists()) return@withLock Result.success()
        valid()
        val db=if(user!=null) SprintDatabase.openOwnedAccount(applicationContext,user) else SprintDatabase.getInstance(applicationContext)
        val access=HealthOwnerAccess(registry,owner) { valid() }
        try {
            importAuthorizedRecording(db,OwnedRecordingGateway(raw,access),access,token)
            Result.success()
        } catch (_:Exception) {
            if(runCatching { valid();check(raw.hasPermission()) }.isSuccess) Result.retry() else Result.success()
        } finally { access.invalidate();if(user!=null) db.close() }
    }
    companion object {
        val storageMutex=Mutex()
        private const val UNIQUE_NAME="sprint-local-step-history"
        private fun workName(userId:String?)=if(userId==null) UNIQUE_NAME else "${UNIQUE_NAME}_${SprintDatabase.hashAccountId(userId)}"
        fun schedule(context:Context,userId:String?=null) {
            val registry=DeviceHealthOwnership.get(context)
            val token=RecordingWorkToken.capture(registry,DeviceHealthOwnership.owner(userId)) ?: return
            val request=PeriodicWorkRequestBuilder<LocalHistoryWork>(24,TimeUnit.HOURS)
                .setInputData(workDataOf("account_id" to userId,"explicit_guest" to (userId==null),
                    "health_generation" to token.generation,"recording_session" to token.session,"session_start" to token.start)).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(workName(userId),ExistingPeriodicWorkPolicy.UPDATE,request)
        }
        fun cancel(context:Context,userId:String?=null) { WorkManager.getInstance(context.applicationContext).cancelUniqueWork(workName(userId)) }
    }
}

/** Also exercised with real Room and controlled fake providers in instrumentation tests. */
suspend fun importAuthorizedRecording(db:SprintDatabase,gateway:LocalRecordingGateway,access:HealthOwnerAccess,
                                     token:RecordingWorkToken,clock:Clock=Clock.systemUTC(),zone:ZoneId=ZoneId.systemDefault()) {
    token.validate(access.registry);access.requireActive();check(gateway.hasPermission())
    val session=checkNotNull(access.registry.binding(DeviceHealthProvider.PhoneRecording).session)
    val end=clock.instant();val cutoff=recordingBoundaryStart(maxOf(session.start,end.minus(Duration.ofDays(10))))
    var day=cutoff.atZone(zone).toLocalDate()
    val dao=OwnedLocalStepDao(db,access,gateway::hasPermission)
    while(day<=end.atZone(zone).toLocalDate()) {
        token.validate(access.registry);access.requireActive();check(gateway.hasPermission())
        val begin=maxOf(day.atStartOfDay(zone).toInstant(),cutoff)
        val until=minOf(day.plusDays(1).atStartOfDay(zone).toInstant(),end)
        if(begin<until) {
            val count=gateway.aggregate(StepWindow(begin,until))
            token.validate(access.registry);access.requireActive();check(gateway.hasPermission())
            if(count!=null) dao.reconcile(LocalStepDayEntity(session.id,day.toString(),zone.id,count,begin.toEpochMilli(),until.toEpochMilli(),clock.millis(),RecordingCoverage.Unknown.name))
        }
        day=day.plusDays(1)
    }
}
