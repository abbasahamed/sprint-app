package com.sprint.health.data.health.ownership

import com.sprint.health.data.health.*
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Captured capability, not a lookup of whichever account is now signed in. */
class HealthOwnerAccess(val registry:HealthOwnershipRegistry,val owner:String,private val requireAccount:()->Unit) {
    @Volatile private var valid=true
    private val mutableState=MutableStateFlow<Map<DeviceHealthProvider,HealthOwnershipState>>(emptyMap())
    val states=mutableState.asStateFlow()
    fun requireActive() {
        if(!valid) throw kotlinx.coroutines.CancellationException("Health owner invalidated")
        try { requireAccount() }
        catch(e:kotlinx.coroutines.CancellationException) { throw e }
        catch(_:IllegalStateException) { throw kotlinx.coroutines.CancellationException("Health account scope unavailable") }
    }
    fun invalidate() { valid=false;mutableState.value=DeviceHealthProvider.entries.associateWith { HealthOwnershipState.AccountUnavailable } }
    fun publish(provider:DeviceHealthProvider,state:HealthOwnershipState) { requireActive();mutableState.value=mutableState.value+(provider to state) }
    fun refreshState() { requireActive();DeviceHealthProvider.entries.forEach { publish(it,registry.state(it,owner)) } }
    fun requestAuthorization(provider:DeviceHealthProvider,historical:Boolean=false):HealthOwnershipState {
        if(runCatching { requireActive() }.isFailure) return HealthOwnershipState.AccountUnavailable
        return try {
            if(historical) { check(provider==DeviceHealthProvider.HealthConnect);registry.authorizeRecentHistory(owner) } else registry.authorize(provider,owner)
            refreshState();registry.state(provider,owner)
        } catch (_:Exception) {
            val existing=registry.state(provider,owner)
            val result=if(historical && (existing is HealthOwnershipState.Authorized || existing==HealthOwnershipState.AuthorizationRequired)) HealthOwnershipState.HistoricalAuthorizationRequired else existing
            publish(provider,result);result
        }
    }
    fun authorizeNew(provider:DeviceHealthProvider) { requireActive();registry.authorize(provider,owner);refreshState() }
    fun authorizeHistory(start:Instant) { requireActive();registry.authorize(DeviceHealthProvider.HealthConnect,owner,start);refreshState() }
    fun disconnect(provider:DeviceHealthProvider,release:Boolean=false) { requireActive();registry.revoke(provider,owner,release);refreshState() }
    fun select(provider:DeviceHealthProvider) { requireActive();registry.select(provider,owner);refreshState() }
    fun permit(provider:DeviceHealthProvider,window:StepWindow,session:String?=null,requiresSelection:Boolean=true):HealthReadPermit {
        requireActive()
        return registry.permit(provider,owner,window,session,requiresSelection).also {
            if(it.windows!=listOf(window)) publish(provider,HealthOwnershipState.PartialCoverage(it.windows))
        }
    }
    fun validate(permit:HealthReadPermit) { requireActive();registry.validate(permit) }
}

class OwnedHealthConnectGateway(
    private val steps:StepGateway,private val health:HealthMeasurementGateway,private val access:HealthOwnerAccess
):HealthMeasurementGateway {
    private val provider=DeviceHealthProvider.HealthConnect
    override fun availability():HealthAvailability {
        access.requireActive();val status=steps.availability()
        if(status!=HealthAvailability.Available) {
            val b=access.registry.binding(provider)
            if(b.owner==access.owner && b.authorization in setOf(HealthAuthorization.ForwardOnly,HealthAuthorization.Historical)) access.registry.revoke(provider,access.owner)
            access.publish(provider,if(status==HealthAvailability.Unsupported) HealthOwnershipState.Unsupported else HealthOwnershipState.ProviderUnavailable)
        }
        return status
    }
    override fun phoneRecordingSupported()=steps.phoneRecordingSupported()
    private fun missingPermission() {
        val state=access.registry.state(provider,access.owner)
        access.publish(provider,when(state) {
            is HealthOwnershipState.Authorized,
            is HealthOwnershipState.PartialCoverage -> HealthOwnershipState.PermissionMissing
            else -> state
        })
    }
    private suspend fun <T> providerRead(permit:HealthReadPermit,read:suspend()->T):T = try { read() }
    catch(e:kotlinx.coroutines.CancellationException) { throw e }
    catch(e:Exception) {
        if(runCatching { access.validate(permit) }.isSuccess) access.publish(provider,HealthOwnershipState.QueryFailure)
        throw e
    }
    private suspend fun permissions():Set<String> {
        access.requireActive()
        val result=health.getGrantedPermissions();access.requireActive()
        access.registry.observeProviderPermissions(result)
        if(result.isEmpty()) missingPermission()
        return result
    }
    override suspend fun hasReadPermission():Boolean {
        access.requireActive()
        permissions()
        val granted=steps.hasReadPermission();access.requireActive()
        if(!granted) { missingPermission();return false }
        access.registry.restoreConnected(access.owner)
        val b=access.registry.binding(provider)
        val regState=access.registry.state(provider,access.owner)
        val currentState=access.states.value[provider] ?: regState
        val authorized=(regState is HealthOwnershipState.Authorized || regState is HealthOwnershipState.PartialCoverage) && b.owner==access.owner && b.selected && b.authorization in setOf(HealthAuthorization.ForwardOnly,HealthAuthorization.Historical)
        if(currentState !is HealthOwnershipState.PartialCoverage) {
            access.publish(provider,regState)
        }
        return authorized
    }
    override suspend fun getGrantedPermissions():Set<String> {
        val granted=permissions()
        access.registry.restoreConnected(access.owner)
        val b=access.registry.binding(provider)
        val state=access.registry.state(provider,access.owner)
        return if((state is HealthOwnershipState.Authorized || state is HealthOwnershipState.PartialCoverage) && b.owner==access.owner && b.authorization in setOf(HealthAuthorization.ForwardOnly,HealthAuthorization.Historical)) granted else emptySet()
    }
    private suspend fun <T> query(window:StepWindow,permission:String,read:suspend(StepWindow)->T?):Pair<List<T>,Boolean> {
        check(permission in permissions()) { "Android permission missing" }
        val permit=access.permit(provider,window,requiresSelection=false)
        // Auxiliary daily types currently have no partial-value field. Leave
        // those totals unavailable rather than label a subset as the whole day.
        if(permit.windows!=listOf(window)) return emptyList<T>() to true
        val values=mutableListOf<T>()
        for(w in permit.windows) {
            access.validate(permit)
            providerRead(permit) { read(w) }?.let { values+=it }
            check(permission in permissions()) { "Android permission revoked" }
            access.validate(permit)
        }
        return values to (permit.windows!=listOf(window))
    }
    override suspend fun aggregate(window:StepWindow):StepAggregate? {
        check(hasReadPermission()) { "Sprint steps authorization required" }
        val permit=access.permit(provider,window);val results=mutableListOf<StepAggregate>()
        for(w in permit.windows) {
            access.validate(permit);providerRead(permit) { steps.aggregate(w) }?.let { results+=it }
            permissions();check(steps.hasReadPermission()) { "Android steps permission revoked" };access.validate(permit)
        }
        if(results.isEmpty()) return null
        return StepAggregate(results.fold(0L) { total,v -> require(v.count>=0);Math.addExact(total,v.count) },
            if(results.any { it.source==StepSource.MultipleSources }) StepSource.MultipleSources else StepSource.HealthConnect,
            coverageMayBeLimited=permit.windows!=listOf(window))
    }
    override suspend fun aggregateDistance(window:StepWindow):DistanceAggregate? {
        val(values,_)=query(window,AndroidStepGateway.ReadDistancePermission,health::aggregateDistance)
        return if(values.isEmpty()) null else DistanceAggregate(values.sumOf { it.meters },values.first().source)
    }
    override suspend fun aggregateActiveEnergy(window:StepWindow):EnergyAggregate? {
        val(values,_)=query(window,AndroidStepGateway.ReadActiveCaloriesPermission,health::aggregateActiveEnergy)
        return if(values.isEmpty()) null else EnergyAggregate(values.sumOf { it.kilocalories },values.first().source)
    }
    override suspend fun aggregateExerciseDuration(window:StepWindow):ExerciseDurationAggregate? {
        val(values,_)=query(window,AndroidStepGateway.ReadExercisePermission,health::aggregateExerciseDuration)
        return if(values.isEmpty()) null else ExerciseDurationAggregate(values.sumOf { it.durationSeconds },values.first().source)
    }
    override suspend fun readSleepSessions(start:Instant,end:Instant,zone:ZoneId):List<SleepSession> {
        check(AndroidStepGateway.ReadSleepPermission in permissions())
        val permit=access.permit(provider,StepWindow(start,end),requiresSelection=false);val result=mutableListOf<SleepSession>()
        for(w in permit.windows) {
            access.validate(permit)
            // Raw record filters can return overlapping sessions. Never reveal a
            // session or its notes/stages outside the authorized absolute window.
            result+=providerRead(permit) { health.readSleepSessions(w.start,w.end,zone) }.filter { it.startTime>=w.start && it.endTime<=w.end }
            check(AndroidStepGateway.ReadSleepPermission in permissions());access.validate(permit)
        }
        return result.distinctBy { it.id }
    }
}

class OwnedRecordingGateway(private val delegate:LocalRecordingGateway,val access:HealthOwnerAccess):LocalRecordingGateway {
    private val provider=DeviceHealthProvider.PhoneRecording
    override fun capability():LocalCapability {
        access.requireActive();val result=delegate.capability()
        val prior=access.registry.binding(provider)
        if(result==LocalCapability.PermissionRequired) access.registry.observeRecordingPermission(false)
        else if(result!=LocalCapability.Ready && prior.owner==access.owner && prior.phase in setOf(RecordingPhase.Active,RecordingPhase.Starting)) observeRevocation()
        val current=access.registry.state(provider,access.owner)
        access.publish(provider,if(current==HealthOwnershipState.TransferRequired || current==HealthOwnershipState.TransitionPending || current==HealthOwnershipState.StorageFailure) current else when(result) {
            LocalCapability.Ready -> access.registry.state(provider,access.owner)
            LocalCapability.SensorMissing -> HealthOwnershipState.Unsupported
            LocalCapability.PermissionRequired -> if(current is HealthOwnershipState.Authorized || current is HealthOwnershipState.PartialCoverage) HealthOwnershipState.PermissionMissing else current
            else -> HealthOwnershipState.ProviderUnavailable
        })
        return result
    }
    private fun observeRevocation() {
        val b=access.registry.binding(provider)
        if(b.owner==access.owner && b.authorization==HealthAuthorization.ForwardOnly) access.registry.revoke(provider,access.owner)
    }
    override fun hasPermission():Boolean { access.requireActive();val result=delegate.hasPermission();if(!result) access.registry.observeRecordingPermission(false);return result }
    override suspend fun subscribe():Unit = RecordingTransitionCleanup.mutex.withLock {
        access.requireActive();check(delegate.hasPermission())
        val session=access.registry.beginRecording(access.owner)
        val expectedGeneration=access.registry.binding(provider).generation
        // Starting is durable before the non-cooperative Play services request.
        // A cancelled/failed request leaves a transition barrier, never a new owner.
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { delegate.subscribe() }
        access.requireActive();check(delegate.hasPermission())
        val current=access.registry.binding(provider)
        if(current.generation!=expectedGeneration || !current.selected || current.authorization!=HealthAuthorization.ForwardOnly) {
            if(current.owner==access.owner && current.session?.id==session.id && current.phase==RecordingPhase.Starting) access.registry.beginStop(access.owner)
            error("Recording authorization changed during subscription")
        }
        access.registry.recordingStarted(access.owner,session.id)
        Unit
    }
    override suspend fun unsubscribe():Unit = RecordingTransitionCleanup.mutex.withLock {
        access.requireActive()
        val b=access.registry.beginStop(access.owner)
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { delegate.unsubscribe() }
        access.requireActive();access.registry.recordingStopped(access.owner,b.session?.id)
    }
    override suspend fun aggregate(window:StepWindow):Long? = (readOwnedWindow(window) as? LocalWindowReading.Recorded)?.count
    override suspend fun readOwnedWindow(window:StepWindow):LocalWindowReading {
        access.requireActive();check(hasPermission())
        val b=access.registry.binding(provider)
        val permit=access.permit(provider,window,b.session?.id)
        // Repository metadata must describe exactly the queried window. It may
        // not label a clipped aggregate as full historical coverage.
        check(permit.windows==listOf(window)) { "Recording window outside authorized session" }
        val result=delegate.readOwnedWindow(window)
        check(hasPermission());access.validate(permit)
        if(result==LocalWindowReading.CannotPartition) access.publish(provider,HealthOwnershipState.PartialCoverage(emptyList()))
        if(result is LocalWindowReading.Recorded) require(result.count>=0)
        return result
    }
}
