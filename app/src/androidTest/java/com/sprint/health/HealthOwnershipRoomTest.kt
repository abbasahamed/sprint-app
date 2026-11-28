package com.sprint.health

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sprint.health.data.account.AccountLease
import com.sprint.health.data.health.*
import com.sprint.health.data.health.ownership.*
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.LocalStepDayEntity
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.time.*
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class HealthOwnershipRoomTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private lateinit var a:SprintDatabase
    private lateinit var b:SprintDatabase
    private lateinit var registry:HealthOwnershipRegistry
    private class Store:OwnershipStorage { var data=emptyMap<DeviceHealthProvider,ProviderBinding>();override fun load()=data;override fun save(bindings:Map<DeviceHealthProvider,ProviderBinding>){data=bindings} }
    private class Time(var now:Instant=Instant.parse("2026-11-15T14:00:00Z")):Clock() { override fun getZone()=ZoneOffset.UTC;override fun withZone(zone:ZoneId)=this;override fun instant()=now }
    private val time=Time()
    private val phone=DeviceHealthProvider.PhoneRecording
    private class Fake:LocalRecordingGateway {
        var cannotPartition=false
        var permission=true;var stopFails=false;var reads=0;var subscriptions=0;var stops=0
        val subscribeEntered=CompletableDeferred<Unit>();var subscribeRelease:CompletableDeferred<Unit>?=null
        var entered=CompletableDeferred<Unit>();var release:CompletableDeferred<Unit>?=null
        override fun capability()=if(permission) LocalCapability.Ready else LocalCapability.PermissionRequired
        override fun hasPermission()=permission
        override suspend fun subscribe(){subscriptions++;subscribeEntered.complete(Unit);subscribeRelease?.await()}
        override suspend fun unsubscribe(){stops++;check(!stopFails)}
        override suspend fun readOwnedWindow(window:StepWindow):LocalWindowReading = if(cannotPartition) LocalWindowReading.CannotPartition else LocalWindowReading.Recorded(aggregate(window)!!)
        override suspend fun aggregate(window:StepWindow):Long? {reads++;entered.complete(Unit);release?.await();return 37}
    }
    @Before fun setup() {
        a=Room.inMemoryDatabaseBuilder(context,SprintDatabase::class.java).build()
        b=Room.inMemoryDatabaseBuilder(context,SprintDatabase::class.java).build()
        registry=HealthOwnershipRegistry(Store(),time)
    }
    @After fun close(){a.close();b.close()}
    private fun session(owner:String="A"):OwnedRecording { registry.authorize(phone,owner);val s=registry.beginRecording(owner);return registry.recordingStarted(owner,s.id) }
    private fun row(id:String)=LocalStepDayEntity(id,"2026-11-15","UTC",37,time.now.minusSeconds(60).toEpochMilli(),time.now.toEpochMilli(),time.millis(),RecordingCoverage.Unknown.name)
    @Test fun actualAtomicRegistryRestoresIntervalsAndSession() {
        val file=File(context.noBackupFilesDir,"ownership-test-${UUID.randomUUID()}.json")
        try { val first=HealthOwnershipRegistry(FileOwnershipStorage(file),time);first.authorize(phone,"A");val s=first.beginRecording("A");first.recordingStarted("A",s.id)
            val second=HealthOwnershipRegistry(FileOwnershipStorage(file),time);assertEquals(s.id,second.binding(phone).session?.id);assertEquals(HealthOwnershipState.TransferRequired,second.state(phone,"B"))
        } finally { file.delete() }
    }
    @Test fun corruptRegistryFailsClosedWithoutDeletingRoomHistory()=runBlocking {
        val file=File(context.noBackupFilesDir,"ownership-corrupt-${UUID.randomUUID()}.json")
        try { time.now=time.now.plusSeconds(60);a.localStepDayDao().reconcile(row("old-saved"));file.writeText("not a valid registry")
            val broken=HealthOwnershipRegistry(FileOwnershipStorage(file),time)
            assertEquals(HealthOwnershipState.StorageFailure,broken.state(phone,"A"));assertTrue(runCatching { broken.authorize(phone,"A") }.isFailure)
            assertEquals(1,a.localStepDayDao().daysForDates(listOf("2026-11-15")).size)
        } finally { file.delete() }
    }
    @Test fun separateRoomDatabasesNeverMixRecordingSessionsOrOutbox()=runBlocking {
        val s=session();time.now=time.now.plusSeconds(60)
        val owner=HealthOwnerAccess(registry,"A"){}
        OwnedLocalStepDao(a,owner){true}.reconcile(row(s.id))
        assertEquals(37L,a.localStepDayDao().daysForDates(listOf("2026-11-15")).single().count)
        assertTrue(b.localStepDayDao().daysForDates(listOf("2026-11-15")).isEmpty())
        assertEquals(0,a.syncOutboxDao().countPendingDirect())
    }
    @Test fun matchingAccountWithRevokedGenerationPerformsNoProviderRead()=runBlocking {
        session();val token=RecordingWorkToken.capture(registry,"A")!!;registry.revoke(phone,"A");val raw=Fake();time.now=time.now.plusSeconds(60)
        val access=HealthOwnerAccess(registry,"A"){}
        assertTrue(runCatching { importAuthorizedRecording(a,OwnedRecordingGateway(raw,access),access,token,time,ZoneOffset.UTC) }.isFailure)
        assertEquals(0,raw.reads);assertTrue(a.localStepDayDao().daysForDates(listOf("2026-11-15")).isEmpty())
    }
    @Test fun lateWorkerResponseIsRejectedBeforeRoomWrite()=runBlocking {
        session();val token=RecordingWorkToken.capture(registry,"A")!!;time.now=time.now.plusSeconds(60)
        val raw=Fake();val barrier=CompletableDeferred<Unit>();raw.release=barrier
        val access=HealthOwnerAccess(registry,"A"){}
        val work=async { runCatching { importAuthorizedRecording(a,OwnedRecordingGateway(raw,access),access,token,time,ZoneOffset.UTC) } }
        raw.entered.await();registry.suspendOwner("A");barrier.complete(Unit)
        assertTrue(work.await().isFailure);assertTrue(a.localStepDayDao().daysForDates(listOf("2026-11-15")).isEmpty())
    }
    @Test fun permissionRevocationDuringQueryCannotPersistCount()=runBlocking {
        session();val token=RecordingWorkToken.capture(registry,"A")!!;time.now=time.now.plusSeconds(60)
        val raw=Fake();val barrier=CompletableDeferred<Unit>();raw.release=barrier;val access=HealthOwnerAccess(registry,"A"){}
        val work=async { runCatching { importAuthorizedRecording(a,OwnedRecordingGateway(raw,access),access,token,time,ZoneOffset.UTC) } }
        raw.entered.await();raw.permission=false;barrier.complete(Unit)
        assertTrue(work.await().isFailure);assertTrue(a.localStepDayDao().daysForDates(listOf("2026-11-15")).isEmpty())
    }
    @Test fun stopFailureKeepsBarrierAndRetrySavesOnlyFormerOwner()=runBlocking {
        session();time.now=time.now.plusSeconds(60);registry.suspendOwner("A");val raw=Fake();raw.stopFails=true
        assertFalse(RecordingTransitionCleanup.finish(registry,"A",a,raw,clock=time))
        assertEquals(HealthOwnershipState.TransferRequired,registry.state(phone,"B"))
        assertEquals(RecordingPhase.Closing,registry.binding(phone).phase)
        assertEquals(1,a.localStepDayDao().daysForDates(listOf("2026-11-15")).size)
        assertTrue(b.localStepDayDao().daysForDates(listOf("2026-11-15")).isEmpty())
        raw.stopFails=false;assertTrue(RecordingTransitionCleanup.finish(registry,"A",a,raw,clock=time))
        assertTrue(RecordingTransitionCleanup.finish(registry,"A",a,raw,clock=time))
        assertEquals(1,a.localStepDayDao().daysForDates(listOf("2026-11-15")).size)
    }
    @Test fun unattributedRemainderRequiresExplicitDiscardAndStopSuccess()=runBlocking {
        registry.markLegacyRecording();val raw=Fake();raw.stopFails=true
        assertFalse(RecordingTransitionCleanup.discardUnattributed(registry,raw));assertEquals(RecordingPhase.LegacyUnknown,registry.binding(phone).phase)
        raw.stopFails=false;assertTrue(RecordingTransitionCleanup.discardUnattributed(registry,raw))
        registry.authorize(phone,"B");assertTrue(a.localStepDayDao().daysForDates(listOf("2026-11-15")).isEmpty())
        assertEquals(0,raw.reads)
    }
    @Test fun accountLeaseInvalidatesLateRecordingResponse()=runBlocking {
        session();time.now=time.now.plusSeconds(60);val lease=AccountLease("A",1);val raw=Fake();val gate=CompletableDeferred<Unit>();raw.release=gate
        val access=HealthOwnerAccess(registry,"A"){lease.requireActive()}
        val query=async { runCatching { OwnedRecordingGateway(raw,access).aggregate(StepWindow(time.now.minusSeconds(60),time.now)) } }
        raw.entered.await();lease.invalidate();gate.complete(Unit);assertTrue(query.await().isFailure)
        assertTrue(b.localStepDayDao().daysForDates(listOf("2026-11-15")).isEmpty())
    }
    @Test fun authoritativeCoordinatorInvalidatesOldHealthCapabilityOnSwitch()=runBlocking {
        val aId="health-scope-a-${UUID.randomUUID()}";val bId="health-scope-b-${UUID.randomUUID()}"
        val coordinator=com.sprint.health.data.account.AccountScopeCoordinator(context,providedHealthOwnership=registry)
        var first:com.sprint.health.data.account.AccountScope?=null
        var second:com.sprint.health.data.account.AccountScope?=null
        try {
            assertTrue(coordinator.lifecycle.value is com.sprint.health.data.account.AccountLifecycle.Unresolved)
            assertTrue(runCatching { coordinator.requireScope(aId) }.isFailure)
            coordinator.switchToAccount(aId);first=coordinator.requireScope(aId)
            registry.authorize(DeviceHealthProvider.HealthConnect,first.healthAccess.owner)
            coordinator.switchToAccount(bId);second=coordinator.requireScope(bId)
            assertTrue(runCatching { first.healthAccess.requireActive() }.isFailure)
            assertEquals(HealthOwnershipState.TransferRequired,registry.state(DeviceHealthProvider.HealthConnect,second.healthAccess.owner))
            assertTrue(second.database.localStepDayDao().daysForDates(listOf("2026-11-15")).isEmpty())
        } finally {
            coordinator.signOut();first?.lease?.closed?.await();second?.lease?.closed?.await()
            context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(aId)}.db")
            context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(bId)}.db")
        }
    }
    @Test fun retainedAccountDataDoesNotGrantNewProviderOrLegacyAuthorization()=runBlocking {
        time.now=time.now.plusSeconds(60)
        a.localStepDayDao().reconcile(row("pre-ownership-account-record"))
        assertEquals(HealthOwnershipState.AuthorizationRequired,registry.state(DeviceHealthProvider.PhoneRecording,"A"))
        val access=HealthOwnerAccess(registry,"A"){}
        assertEquals(1,OwnedLocalStepDao(a,access){true}.daysForDates(listOf("2026-11-15")).size)
        assertNull(RecordingWorkToken.capture(registry,"A"))
        assertTrue(b.localStepDayDao().daysForDates(listOf("2026-11-15")).isEmpty())
        assertEquals(0,a.syncOutboxDao().countPendingDirect())
    }

    @Test fun unsafeProviderBoundaryDoesNotSilentlyDiscardUnsavedHistory()=runBlocking {
        session();time.now=time.now.plusSeconds(60);registry.suspendOwner("A");val raw=Fake();raw.cannotPartition=true
        assertFalse(RecordingTransitionCleanup.finish(registry,"A",a,raw,clock=time))
        assertEquals(0,raw.stops);assertEquals(RecordingPhase.Closing,registry.binding(phone).phase)
        assertTrue(a.localStepDayDao().daysForDates(listOf("2026-11-15")).isEmpty())
        assertTrue(RecordingTransitionCleanup.finish(registry,"A",a,raw,discardRemainder=true,clock=time))
        assertEquals(1,raw.stops)
    }

    @Test fun subMillisecondSessionBoundaryIsRoundedInwardBeforeRoomWrite()=runBlocking {
        time.now=Instant.parse("2026-11-15T14:00:00.000123456Z")
        val original=time.now;val s=session();assertTrue(s.start>=original)
        assertEquals(Instant.parse("2026-11-15T14:00:00.001Z"),s.start)
        val token=RecordingWorkToken.capture(registry,"A")!!;time.now=time.now.plusSeconds(60)
        val raw=Fake();val access=HealthOwnerAccess(registry,"A"){}
        importAuthorizedRecording(a,OwnedRecordingGateway(raw,access),access,token,time,ZoneOffset.UTC)
        val saved=a.localStepDayDao().daysForDates(listOf("2026-11-15")).single()
        assertTrue(Instant.ofEpochMilli(saved.windowStart)>=original)
        assertTrue(Instant.ofEpochMilli(saved.windowEnd)<=time.now)
    }

    @Test(timeout=15000) fun stopWaitsForTheEarlierSubscribeEvenAfterItsOwnerIsInvalidated()=runBlocking {
        registry.authorize(phone,"A");val raw=Fake();val gate=CompletableDeferred<Unit>();raw.subscribeRelease=gate
        val access=HealthOwnerAccess(registry,"A"){}
        try {
            val starting=async { runCatching { OwnedRecordingGateway(raw,access).subscribe() } }
            raw.subscribeEntered.await();access.invalidate();registry.suspendOwner("A")
            val stopping=async { RecordingTransitionCleanup.finish(registry,"A",a,raw,discardRemainder=true,clock=time) }
            yield();assertEquals(0,raw.stops)
            gate.complete(Unit)
            assertTrue(starting.await().isFailure);assertTrue(stopping.await());assertEquals(1,raw.stops)
            assertEquals(RecordingPhase.Idle,registry.binding(phone).phase)
        } finally { gate.complete(Unit) }
    }

    @Test(timeout=15000) fun sourceSwitchDuringSubscribeCannotReactivateOldRecording()=runBlocking {
        registry.authorize(phone,"A");val raw=Fake();val gate=CompletableDeferred<Unit>();raw.subscribeRelease=gate
        val access=HealthOwnerAccess(registry,"A"){}
        try {
            val start=async { runCatching { OwnedRecordingGateway(raw,access).subscribe() } }
            raw.subscribeEntered.await();registry.select(DeviceHealthProvider.HealthConnect,"A");gate.complete(Unit)
            assertTrue(start.await().isFailure)
            assertEquals(RecordingPhase.Closing,registry.binding(phone).phase)
            assertFalse(registry.binding(phone).selected)
            assertNull(RecordingWorkToken.capture(registry,"A"))
            assertTrue(RecordingTransitionCleanup.finish(registry,"A",a,raw,discardRemainder=true,clock=time))
        } finally { gate.complete(Unit) }
    }

}
