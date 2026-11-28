package com.sprint.health.data.health.ownership

import com.sprint.health.data.health.StepWindow
import com.sprint.health.data.health.recordingBoundaryStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Clock
import java.time.Instant
import java.util.UUID

enum class DeviceHealthProvider { HealthConnect, PhoneRecording }
enum class HealthAuthorization { None, ForwardOnly, Historical, Revoked }
enum class RecordingPhase { Idle, Starting, Active, Closing, LegacyUnknown }
data class HealthInterval(val start: Instant, val end: Instant? = null)
data class OwnedRecording(val id: String, val start: Instant, val end: Instant? = null)
data class ProviderBinding(
    val owner: String? = null, val generation: Long = 0,
    val authorization: HealthAuthorization = HealthAuthorization.None,
    val intervals: List<HealthInterval> = emptyList(), val floor: Instant? = null,
    val selected: Boolean = false, val phase: RecordingPhase = RecordingPhase.Idle,
    val session: OwnedRecording? = null, val reason: String? = null, val permissions: Set<String>? = null
)

/** UI-facing states intentionally contain no other owner's identifier. */
sealed interface HealthOwnershipState {
    data object AccountUnavailable : HealthOwnershipState
    data object Unsupported : HealthOwnershipState
    data object ProviderUnavailable : HealthOwnershipState
    data object PermissionMissing : HealthOwnershipState
    data object AuthorizationRequired : HealthOwnershipState
    data object TransferRequired : HealthOwnershipState
    data object HistoricalAuthorizationRequired : HealthOwnershipState
    data object Revoked : HealthOwnershipState
    data object TransitionPending : HealthOwnershipState
    data object MigrationRequired : HealthOwnershipState
    data object StorageFailure : HealthOwnershipState
    data object ClockUncertain : HealthOwnershipState
    data object QueryFailure : HealthOwnershipState
    data class Authorized(val historical: Boolean, val since: Instant) : HealthOwnershipState
    data class PartialCoverage(val windows: List<StepWindow>) : HealthOwnershipState
    data class RecordingActive(val since: Instant) : HealthOwnershipState
}

interface OwnershipStorage {
    fun load(): Map<DeviceHealthProvider, ProviderBinding>
    /** Must durably and atomically replace the document or throw. */
    fun save(bindings: Map<DeviceHealthProvider, ProviderBinding>)
}

class HealthReadPermit internal constructor(
    val provider: DeviceHealthProvider, val owner: String, val generation: Long,
    val windows: List<StepWindow>, val sessionId: String? = null, val requiresSelection: Boolean = true
)

/** One Android-profile-local authority for provider ownership, never for authentication.
 * All calls are serialized; callers still must hold the coordinator's live account lease.
 */
class HealthOwnershipRegistry(private val storage: OwnershipStorage, private val clock: Clock = Clock.systemUTC()) {
    private var failed = false
    private var bindings = try { storage.load() } catch (_: Exception) { failed = true; emptyMap() }
    private val mutableChanges = MutableStateFlow(0L)
    val changes = mutableChanges.asStateFlow()
    @Synchronized fun binding(provider: DeviceHealthProvider): ProviderBinding = bindings[provider] ?: ProviderBinding()
    private fun write(provider: DeviceHealthProvider, value: ProviderBinding) {
        check(!failed) { "Health ownership storage unavailable" }
        val next = bindings + (provider to value.copy(generation = binding(provider).generation + 1))
        try { storage.save(next) } catch (e: Exception) { failed = true; mutableChanges.value++; throw e }
        bindings = next
        mutableChanges.value++
    }
    @Synchronized fun state(provider: DeviceHealthProvider, owner: String): HealthOwnershipState {
        if (failed) return HealthOwnershipState.StorageFailure
        val b = binding(provider)
        if (b.phase == RecordingPhase.LegacyUnknown) return HealthOwnershipState.MigrationRequired
        if (b.owner != null && b.owner != owner) return HealthOwnershipState.TransferRequired
        if (b.phase == RecordingPhase.Starting || b.phase == RecordingPhase.Closing) return HealthOwnershipState.TransitionPending
        if (b.authorization == HealthAuthorization.Revoked) return HealthOwnershipState.Revoked
        if (b.owner == null || b.authorization == HealthAuthorization.None) return HealthOwnershipState.AuthorizationRequired
        if (b.floor != null && clock.instant() < b.floor) return HealthOwnershipState.ClockUncertain
        if (b.phase == RecordingPhase.Active) return HealthOwnershipState.RecordingActive(checkNotNull(b.session).start)
        return HealthOwnershipState.Authorized(b.authorization == HealthAuthorization.Historical, b.intervals.firstOrNull()?.start ?: clock.instant())
    }
    @Synchronized fun authorize(provider:DeviceHealthProvider,owner:String,historicalStart:Instant?=null) = authorizeAt(provider,owner,historicalStart,clock.instant())
    @Synchronized fun authorizeRecentHistory(owner:String) {
        val now=clock.instant()
        authorizeAt(DeviceHealthProvider.HealthConnect,owner,now.minusSeconds(30L*86400),now)
    }
    private fun authorizeAt(provider:DeviceHealthProvider,owner:String,historicalStart:Instant?,now:Instant) {
        require(owner.isNotBlank())
        val b = binding(provider)
        check(b.owner == null || b.owner == owner) { "Explicit ownership release required" }
        check(b.phase == RecordingPhase.Idle) { "Recording transition must finish" }
        check(b.floor == null || now >= b.floor) { "Clock precedes ownership boundary" }
        // Once any binding has been released, earlier history can never be reassigned.
        if (historicalStart != null) {
            check(provider == DeviceHealthProvider.HealthConnect && b.floor == null && b.owner == null) { "Historical ownership is ambiguous" }
            require(historicalStart <= now && historicalStart >= now.minusSeconds(30L * 86400))
        }
        val since = historicalStart ?: now
        val oldIntervals = if (b.owner == owner && b.authorization != HealthAuthorization.Revoked) b.intervals.map { if (it.end == null) it.copy(end = maxOf(it.start,now)) else it } else emptyList()
        write(provider,b.copy(owner=owner,authorization=if(historicalStart==null) HealthAuthorization.ForwardOnly else HealthAuthorization.Historical,
            intervals=oldIntervals+HealthInterval(since), selected=true,reason=null,permissions=null,
            session=if(provider==DeviceHealthProvider.PhoneRecording) null else b.session))
    }
    /** Restore only the SAME durable authorization; signed-out gaps are never filled. */
    @Synchronized fun restoreConnected(owner: String) {
        val b=binding(DeviceHealthProvider.HealthConnect)
        if (!failed && b.owner==owner && b.authorization in setOf(HealthAuthorization.ForwardOnly,HealthAuthorization.Historical) && b.intervals.none { it.end==null }) {
            val now=clock.instant()
            if (b.floor==null || now>=b.floor) write(DeviceHealthProvider.HealthConnect,b.copy(intervals=b.intervals+HealthInterval(now)))
        }
    }
    @Synchronized fun suspendOwner(owner: String, reason: String = "Account transition") {
        DeviceHealthProvider.entries.forEach { p ->
            val b=binding(p)
            if (b.owner==owner) {
                val now=maxOf(clock.instant(),b.intervals.maxOfOrNull { it.end ?: it.start } ?: Instant.MIN,b.session?.start ?: Instant.MIN)
                write(p,b.copy(intervals=b.intervals.map { if(it.end==null) it.copy(end=now) else it },
                    floor=maxOf(b.floor ?: Instant.MIN,now),
                    phase=if(b.phase in setOf(RecordingPhase.Active,RecordingPhase.Starting)) RecordingPhase.Closing else b.phase,
                    session=b.session?.let { if(it.end==null) it.copy(end=now) else it },reason=reason))
            }
        }
    }
    @Synchronized fun revoke(provider: DeviceHealthProvider, owner: String, release: Boolean = false) {
        val b=binding(provider); check(b.owner==null || b.owner==owner) { "Ownership conflict" }
        if (b.owner==null) return
        suspendOwnerForProvider(provider,b,"Authorization revoked")
        val closed=binding(provider)
        check(!release || closed.phase==RecordingPhase.Idle) { "Stop recording before releasing ownership" }
        write(provider,closed.copy(owner=if(release) null else owner, authorization=if(release) HealthAuthorization.None else HealthAuthorization.Revoked,
            intervals=if(release) emptyList() else closed.intervals,selected=false))
    }
    private fun suspendOwnerForProvider(p: DeviceHealthProvider,b: ProviderBinding,reason:String) {
        val now=maxOf(clock.instant(),b.session?.start ?: Instant.MIN,b.floor ?: Instant.MIN)
        write(p,b.copy(intervals=b.intervals.map { if(it.end==null) it.copy(end=maxOf(it.start,now)) else it },floor=now,
            phase=if(b.phase in setOf(RecordingPhase.Active,RecordingPhase.Starting)) RecordingPhase.Closing else b.phase,
            session=b.session?.let { if(it.end==null) it.copy(end=maxOf(it.start,now)) else it },reason=reason))
    }
    /** OS permission belongs to the application, not the account observing it.
     * A B-side observation can revoke A's dormant grant, but never authorize B. */
    @Synchronized fun observeProviderPermissions(granted:Set<String>) {
        binding(DeviceHealthProvider.HealthConnect).owner?.let { observePermissions(it,granted) }
    }
    @Synchronized fun observeRecordingPermission(granted:Boolean) {
        val b=binding(DeviceHealthProvider.PhoneRecording)
        if(!granted && b.owner!=null && b.session!=null && b.authorization==HealthAuthorization.ForwardOnly) revoke(DeviceHealthProvider.PhoneRecording,b.owner)
    }
    @Synchronized fun observePermissions(owner:String,granted:Set<String>) {
        val p=DeviceHealthProvider.HealthConnect;val b=binding(p)
        if(b.owner!=owner || failed || b.permissions==granted) return
        if(b.permissions?.any { it !in granted }==true && b.authorization in setOf(HealthAuthorization.ForwardOnly,HealthAuthorization.Historical)) {
            revoke(p,owner)
        }
        write(p,binding(p).copy(permissions=granted))
    }
    @Synchronized fun select(provider: DeviceHealthProvider, owner: String) {
        DeviceHealthProvider.entries.forEach { p -> val b=binding(p); if(b.owner==owner && b.selected!=(p==provider)) write(p,b.copy(selected=p==provider)) }
    }
    @Synchronized fun beginRecording(owner:String): OwnedRecording {
        val p=DeviceHealthProvider.PhoneRecording;val b=binding(p)
        check(b.owner==owner && b.authorization==HealthAuthorization.ForwardOnly && b.phase==RecordingPhase.Idle && !failed)
        val now=clock.instant(); check(b.floor==null || now>=b.floor)
        val session=OwnedRecording(UUID.randomUUID().toString(),recordingBoundaryStart(now))
        write(p,b.copy(phase=RecordingPhase.Starting,session=session,selected=true))
        return session
    }
    @Synchronized fun recordingStarted(owner:String,id:String): OwnedRecording {
        val p=DeviceHealthProvider.PhoneRecording; val b=binding(p)
        check(b.owner==owner && b.session?.id==id && b.phase==RecordingPhase.Starting)
        val s=OwnedRecording(id,maxOf(recordingBoundaryStart(clock.instant()),b.session.start))
        write(p,b.copy(phase=RecordingPhase.Active,session=s,intervals=b.intervals.map { if(it.end==null) it.copy(end=maxOf(it.start,s.start)) else it }+HealthInterval(s.start)))
        return s
    }
    @Synchronized fun beginStop(owner:String): ProviderBinding {
        val p=DeviceHealthProvider.PhoneRecording;val b=binding(p);check(b.owner==owner)
        if(b.phase==RecordingPhase.Active || b.phase==RecordingPhase.Starting) suspendOwnerForProvider(p,b,"Recording stopped")
        return binding(p)
    }
    @Synchronized fun recordingStopped(owner:String?,id:String?) {
        val p=DeviceHealthProvider.PhoneRecording;val b=binding(p)
        check(b.owner==owner && b.session?.id==id)
        write(p,b.copy(phase=RecordingPhase.Idle))
    }
    @Synchronized fun markLegacyRecording() {
        val p=DeviceHealthProvider.PhoneRecording
        if(p !in bindings) write(p,ProviderBinding(phase=RecordingPhase.LegacyUnknown,floor=clock.instant(),reason="Unverified provider subscription boundary"))
    }
    @Synchronized fun deleteOwner(owner:String) {
        check(!failed) { "Health ownership storage unavailable" }
        DeviceHealthProvider.entries.forEach { p ->
            val b=binding(p)
            if(b.owner==owner) { suspendOwnerForProvider(p,b,"Deleted account"); val v=binding(p)
                write(p,ProviderBinding(generation=v.generation,floor=v.floor,phase=if(v.phase==RecordingPhase.Idle) RecordingPhase.Idle else RecordingPhase.LegacyUnknown,reason="Deleted account")) }
        }
    }
    @Synchronized fun permit(provider:DeviceHealthProvider,owner:String,requested:StepWindow,sessionId:String?=null,requiresSelection:Boolean=true):HealthReadPermit {
        check(!failed);require(requested.start<requested.end)
        val b=binding(provider)
        check(b.owner==owner && (!requiresSelection || b.selected) && b.authorization in setOf(HealthAuthorization.ForwardOnly,HealthAuthorization.Historical)) { "Sprint provider authorization required" }
        if(provider==DeviceHealthProvider.PhoneRecording) check(requiresSelection && b.phase==RecordingPhase.Active && b.session?.id==sessionId) { "Recording session unavailable" }
        val windows=b.intervals.mapNotNull { interval ->
            val start=maxOf(requested.start,interval.start,if(provider==DeviceHealthProvider.PhoneRecording) checkNotNull(b.session).start else Instant.MIN)
            val end=minOf(requested.end,interval.end ?: clock.instant())
            if(start<end) StepWindow(start,end) else null
        }.sortedBy { it.start }.fold(emptyList<StepWindow>()) { all,w ->
            val prior=all.lastOrNull(); if(prior!=null && w.start<=prior.end) all.dropLast(1)+StepWindow(prior.start,maxOf(prior.end,w.end)) else all+w
        }
        return HealthReadPermit(provider,owner,b.generation,windows,sessionId,requiresSelection)
    }
    @Synchronized fun validate(permit:HealthReadPermit) {
        val b=binding(permit.provider)
        check(!failed && b.owner==permit.owner && b.generation==permit.generation && (!permit.requiresSelection || b.selected)) { "Obsolete provider authorization" }
    }
}
