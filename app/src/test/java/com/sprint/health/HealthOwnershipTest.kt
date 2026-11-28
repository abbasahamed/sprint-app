package com.sprint.health

import com.sprint.health.data.health.*
import com.sprint.health.data.health.ownership.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class HealthOwnershipTest {
    private class Store:OwnershipStorage {
        var value=emptyMap<DeviceHealthProvider,ProviderBinding>();var broken=false
        override fun load()=value
        override fun save(bindings:Map<DeviceHealthProvider,ProviderBinding>) { check(!broken);value=bindings }
    }
    private class Time(var now:Instant=Instant.parse("2026-11-15T14:00:00Z")):Clock() {
        override fun getZone()=ZoneOffset.UTC
        override fun withZone(zone:ZoneId)=this
        override fun instant()=now
    }
    private val hc=DeviceHealthProvider.HealthConnect
    private val phone=DeviceHealthProvider.PhoneRecording
    private val store=Store();private val clock=Time();private val registry=HealthOwnershipRegistry(store,clock)
    private fun denied(block:()->Unit) { assertTrue(runCatching(block).isFailure) }
    private fun window(start:String,end:String)=StepWindow(Instant.parse(start),Instant.parse(end))
    @Test fun osPermissionIsNotAnAccountGrant() { assertEquals(HealthOwnershipState.AuthorizationRequired,registry.state(hc,"A"));denied { registry.permit(hc,"A",StepWindow(clock.now.minusSeconds(60),clock.now)) } }
    @Test fun firstForwardAuthorizationExcludesMorning() {
        registry.authorize(hc,"A");clock.now=clock.now.plusSeconds(3600)
        assertEquals(listOf(window("2026-11-15T14:00:00Z","2026-11-15T15:00:00Z")),registry.permit(hc,"A",window("2026-11-15T00:00:00Z","2026-11-15T15:00:00Z")).windows)
    }
    @Test fun competingAccountCannotReadOrClaimBinding() { registry.authorize(hc,"A");assertEquals(HealthOwnershipState.TransferRequired,registry.state(hc,"B"));denied { registry.authorize(hc,"B") };denied { registry.permit(hc,"B",StepWindow(clock.now.minusSeconds(1),clock.now)) } }
    @Test fun releaseDoesNotTransferHistoricalCoverage() { registry.authorize(hc,"A");registry.revoke(hc,"A",true);denied { registry.authorize(hc,"B",clock.now.minusSeconds(3600)) };registry.authorize(hc,"B");assertTrue(registry.permit(hc,"B",StepWindow(clock.now.minusSeconds(3600),clock.now)).windows.isEmpty()) }
    @Test fun firstHistoricalGrantIsExplicitAndBounded() { registry.authorize(hc,"A",clock.now.minusSeconds(86400));assertEquals(HealthAuthorization.Historical,registry.binding(hc).authorization) }
    @Test fun broaderHistoryIsNotRequestedAutomatically() { denied { registry.authorize(hc,"A",clock.now.minusSeconds(31L*86400)) } }
    @Test fun revokedGenerationNeverBecomesValidAgain() { registry.authorize(hc,"A",clock.now.minusSeconds(60));val ticket=registry.permit(hc,"A",StepWindow(clock.now.minusSeconds(30),clock.now));registry.revoke(hc,"A");registry.authorize(hc,"A");denied { registry.validate(ticket) } }
    @Test fun guestCannotBecomeAuthenticatedOwnership() { registry.authorize(hc,"explicit-guest");assertEquals(HealthOwnershipState.TransferRequired,registry.state(hc,"account:A"));denied { registry.authorize(hc,"account:A") } }
    @Test fun sameAccountRestorationDoesNotFillSignedOutGap() {
        registry.authorize(hc,"A");clock.now=clock.now.plusSeconds(60);registry.suspendOwner("A")
        clock.now=clock.now.plusSeconds(60);registry.restoreConnected("A");clock.now=clock.now.plusSeconds(60)
        val windows=registry.permit(hc,"A",window("2026-11-15T14:00:00Z","2026-11-15T14:03:00Z")).windows
        assertEquals(2,windows.size);assertEquals(120L,windows.sumOf { Duration.between(it.start,it.end).seconds })
    }
    @Test fun durableRecordingRestoresOnlyItsOwnerAndSession() { registry.authorize(phone,"A");val s=registry.beginRecording("A");registry.recordingStarted("A",s.id);val loaded=HealthOwnershipRegistry(store,clock);assertEquals(s.id,loaded.binding(phone).session?.id);assertEquals(HealthOwnershipState.TransferRequired,loaded.state(phone,"B")) }
    @Test fun concurrentClaimsPublishOneWinner() {
        val start=CountDownLatch(1);val pool=Executors.newFixedThreadPool(2)
        try { val results=listOf("A","B").map { owner -> pool.submit<Boolean> { start.await();runCatching { registry.authorize(hc,owner) }.isSuccess } };start.countDown();assertEquals(1,results.count { it.get(5,TimeUnit.SECONDS) }) } finally { pool.shutdownNow() }
    }
    @Test fun deletingOwnerRemovesIdentityButRetainsHistoricalBarrier() { registry.authorize(hc,"A",clock.now.minusSeconds(60));registry.deleteOwner("A");assertNull(registry.binding(hc).owner);denied { registry.authorize(hc,"B",clock.now.minusSeconds(60)) } }
    @Test fun deletionDuringRecordingLeavesAnonymousTransitionBarrier() { registry.authorize(phone,"A");val s=registry.beginRecording("A");registry.recordingStarted("A",s.id);registry.deleteOwner("A");assertNull(registry.binding(phone).owner);assertEquals(HealthOwnershipState.MigrationRequired,registry.state(phone,"B"));denied { registry.authorize(phone,"B") } }
    @Test fun failedPersistenceFailsClosed() { registry.authorize(hc,"A");store.broken=true;denied { registry.revoke(hc,"A") };assertEquals(HealthOwnershipState.StorageFailure,registry.state(hc,"A"));denied { registry.permit(hc,"A",StepWindow(clock.now.minusSeconds(1),clock.now)) } }
    @Test fun ambiguousLegacySubscriptionRequiresDecision() { registry.markLegacyRecording();assertEquals(HealthOwnershipState.MigrationRequired,registry.state(phone,"A"));denied { registry.authorize(phone,"A") } }
    @Test fun clockRollbackCannotCrossTransferFloor() { registry.authorize(hc,"A");registry.revoke(hc,"A",true);clock.now=clock.now.minusSeconds(60);denied { registry.authorize(hc,"B") } }
    @Test fun dstDayDoesNotBroadenAbsoluteCoverage() { val zone=ZoneId.of("America/New_York");clock.now=Instant.parse("2026-11-01T06:30:00Z");registry.authorize(hc,"A");clock.now=clock.now.plusSeconds(3600);val w=ActivityDates.window(LocalDate.parse("2026-11-01"),zone,clock.now)!!;assertEquals(3600L,registry.permit(hc,"A",w).windows.sumOf { Duration.between(it.start,it.end).seconds }) }
    @Test fun sourceChangeInvalidatesInFlightPermit() { registry.authorize(hc,"A",clock.now.minusSeconds(60));val p=registry.permit(hc,"A",StepWindow(clock.now.minusSeconds(30),clock.now));registry.select(phone,"A");denied { registry.validate(p) } }
    @Test fun workNeedsExactOwnerSessionAndGeneration() { registry.authorize(phone,"A");val s=registry.beginRecording("A");registry.recordingStarted("A",s.id);val t=RecordingWorkToken.capture(registry,"A")!!;denied { t.copy(owner="B").validate(registry) };denied { t.copy(session="other").validate(registry) };denied { t.copy(generation=t.generation-1).validate(registry) };registry.revoke(phone,"A");denied { t.validate(registry) } }
    @Test fun signOutFreezesRecordingAndRejectsLateWork() { registry.authorize(phone,"A");val s=registry.beginRecording("A");registry.recordingStarted("A",s.id);val t=RecordingWorkToken.capture(registry,"A")!!;clock.now=clock.now.plusSeconds(5);registry.suspendOwner("A");assertEquals(clock.now,registry.binding(phone).session?.end);denied { t.validate(registry) };denied { registry.authorize(phone,"B") } }
    @Test fun observedPermissionRevocationRequiresNewSprintConsent() { registry.authorize(hc,"A");registry.observePermissions("A",setOf("steps","distance"));registry.observePermissions("A",setOf("distance"));assertEquals(HealthOwnershipState.Revoked,registry.state(hc,"A"));registry.observePermissions("A",setOf("steps","distance"));registry.restoreConnected("A");assertEquals(HealthOwnershipState.Revoked,registry.state(hc,"A")) }

    private class FakeHealth:HealthMeasurementGateway {
        var granted=AndroidStepGateway.AllReadPermissions
        var distanceReads=0
        val windows=mutableListOf<StepWindow>();var barrier:CompletableDeferred<Unit>?=null
        var availabilityState=HealthAvailability.Available
        override fun availability()=availabilityState
        override fun phoneRecordingSupported()=false
        override suspend fun hasReadPermission()=AndroidStepGateway.ReadStepsPermission in granted
        override suspend fun getGrantedPermissions()=granted
        override suspend fun aggregate(window:StepWindow):StepAggregate? { windows+=window;barrier?.await();return StepAggregate(11) }
        override suspend fun aggregateDistance(window:StepWindow):DistanceAggregate { distanceReads++;return DistanceAggregate(1.0) }
        override suspend fun aggregateActiveEnergy(window:StepWindow)=EnergyAggregate(1.0)
        override suspend fun aggregateExerciseDuration(window:StepWindow)=ExerciseDurationAggregate(1)
        var sleep=emptyList<SleepSession>()
        override suspend fun readSleepSessions(start:Instant,end:Instant,zone:ZoneId)=sleep
    }
    @Test fun grantedOsPermissionWithoutConsentPerformsNoDataRead()=runTest { val raw=FakeHealth();val g=OwnedHealthConnectGateway(raw,raw,HealthOwnerAccess(registry,"A"){});assertFalse(g.hasReadPermission());assertTrue(runCatching { g.aggregate(StepWindow(clock.now.minusSeconds(60),clock.now)) }.isFailure);assertTrue(raw.windows.isEmpty()) }
    @Test fun aggregateClipsAndMarksPartialRatherThanSplittingAFullDayCount()=runTest { registry.authorize(hc,"A");clock.now=clock.now.plusSeconds(60);val raw=FakeHealth();val g=OwnedHealthConnectGateway(raw,raw,HealthOwnerAccess(registry,"A"){});val result=g.aggregate(StepWindow(clock.now.minusSeconds(3600),clock.now))!!;assertTrue(result.coverageMayBeLimited);assertEquals(11L,result.count);assertEquals(60L,Duration.between(raw.windows.single().start,raw.windows.single().end).seconds) }
    @Test fun delayedResultCannotSurviveAccountInvalidation()=runTest { registry.authorize(hc,"A",clock.now.minusSeconds(60));val raw=FakeHealth();val gate=CompletableDeferred<Unit>();raw.barrier=gate;var active=true;val g=OwnedHealthConnectGateway(raw,raw,HealthOwnerAccess(registry,"A"){check(active)});val read=async { runCatching { g.aggregate(StepWindow(clock.now.minusSeconds(30),clock.now)) } };yield();active=false;gate.complete(Unit);assertTrue(read.await().isFailure) }
    @Test fun permissionRevocationDuringReadRejectsResult()=runTest { registry.authorize(hc,"A",clock.now.minusSeconds(60));val raw=FakeHealth();val gate=CompletableDeferred<Unit>();raw.barrier=gate;val g=OwnedHealthConnectGateway(raw,raw,HealthOwnerAccess(registry,"A"){});val read=async { runCatching { g.aggregate(StepWindow(clock.now.minusSeconds(30),clock.now)) } };yield();raw.granted=emptySet();gate.complete(Unit);assertTrue(read.await().isFailure);assertEquals(HealthOwnershipState.Revoked,registry.state(hc,"A")) }
    @Test fun accountBHasNoAccessToAccountAProviderEvenWithSameOsPermission()=runTest { registry.authorize(hc,"A",clock.now.minusSeconds(60));val raw=FakeHealth();val g=OwnedHealthConnectGateway(raw,raw,HealthOwnerAccess(registry,"B"){});assertFalse(g.hasReadPermission());assertTrue(raw.windows.isEmpty()) }
    private class FakePhone:LocalRecordingGateway {
        var permitted=true;var starts=0;var stops=0;var failStop=false
        var capabilityState=LocalCapability.Ready
        override fun capability()=capabilityState
        override fun hasPermission()=permitted
        override suspend fun subscribe(){starts++}
        override suspend fun unsubscribe(){stops++;check(!failStop)}
        override suspend fun aggregate(window:StepWindow):Long?=null
    }
    @Test fun startWithoutSprintAuthorizationDoesNotSubscribe()=runTest { val raw=FakePhone();val g=OwnedRecordingGateway(raw,HealthOwnerAccess(registry,"A"){});assertTrue(runCatching { g.subscribe() }.isFailure);assertEquals(0,raw.starts) }
    @Test fun successfulStartBindsSessionOnlyAfterProviderSuccess()=runTest { registry.authorize(phone,"A");val raw=FakePhone();OwnedRecordingGateway(raw,HealthOwnerAccess(registry,"A"){}).subscribe();assertEquals(1,raw.starts);assertEquals(RecordingPhase.Active,registry.binding(phone).phase) }
    @Test fun failedStopCannotPermitANewSubscription()=runTest { registry.authorize(phone,"A");val raw=FakePhone();val g=OwnedRecordingGateway(raw,HealthOwnerAccess(registry,"A"){});g.subscribe();raw.failStop=true;assertTrue(runCatching { g.unsubscribe() }.isFailure);assertEquals(RecordingPhase.Closing,registry.binding(phone).phase);assertTrue(runCatching { g.subscribe() }.isFailure);assertEquals(1,raw.starts) }
    @Test fun phonePermissionRevocationClosesAuthorization()=runTest { registry.authorize(phone,"A");val raw=FakePhone();val g=OwnedRecordingGateway(raw,HealthOwnerAccess(registry,"A"){});g.subscribe();raw.permitted=false;assertFalse(g.hasPermission());assertEquals(RecordingPhase.Closing,registry.binding(phone).phase);assertNull(RecordingWorkToken.capture(registry,"A")) }
    @Test fun boundaryStraddlingRecordingPointIsUnavailableRatherThanEstimated() {
        val w=StepWindow(clock.now,clock.now.plusSeconds(60));val point=RecordingPoint(clock.now.minusSeconds(60),w.end,120)
        assertEquals(LocalWindowReading.CannotPartition,partitionRecordingWindow(w,listOf(point)))
        assertEquals(LocalWindowReading.Missing,partitionRecordingWindow(w,emptyList()))
        assertEquals(LocalWindowReading.CannotPartition,partitionRecordingWindow(w,listOf(
            RecordingPoint(w.start,w.end,10),RecordingPoint(w.start.plusSeconds(1),w.end,8))))
    }
    @Test fun exactRecordingPointsPreserveZeroAndRejectInvalidCounts() { val w=StepWindow(clock.now,clock.now.plusSeconds(60));assertEquals(LocalWindowReading.Recorded(0),partitionRecordingWindow(w,listOf(RecordingPoint(w.start,w.end,0))));denied { partitionRecordingWindow(w,listOf(RecordingPoint(w.start,w.end,-1))) } }
    @Test fun sleepCrossingOwnershipBoundaryIsNotDisclosed()=runTest { registry.authorize(hc,"A");clock.now=clock.now.plusSeconds(3600);val raw=FakeHealth();raw.sleep=listOf(SleepSession("foreign-start",clock.now.minusSeconds(7200),clock.now,120,LocalDate.parse("2026-11-15")),SleepSession("allowed",clock.now.minusSeconds(1800),clock.now,30,LocalDate.parse("2026-11-15")));val g=OwnedHealthConnectGateway(raw,raw,HealthOwnerAccess(registry,"A"){});assertEquals(listOf("allowed"),g.readSleepSessions(clock.now.minusSeconds(7200),clock.now,ZoneOffset.UTC).map { it.id }) }
    @Test fun disjointOwnedIntervalsUseSeparateOfficialAggregates()=runTest { registry.authorize(hc,"A");clock.now=clock.now.plusSeconds(60);registry.suspendOwner("A");clock.now=clock.now.plusSeconds(60);registry.restoreConnected("A");clock.now=clock.now.plusSeconds(60);val raw=FakeHealth();val g=OwnedHealthConnectGateway(raw,raw,HealthOwnerAccess(registry,"A"){});val result=g.aggregate(StepWindow(clock.now.minusSeconds(180),clock.now))!!;assertEquals(22L,result.count);assertEquals(2,raw.windows.size);assertTrue(raw.windows[0].end<raw.windows[1].start) }

    @Test fun newConsentAfterRevocationDoesNotReactivateOldHistoricalCoverage() {
        registry.authorizeRecentHistory("A");val former=clock.now
        registry.revoke(hc,"A");clock.now=clock.now.plusSeconds(60);registry.authorize(hc,"A")
        assertTrue(registry.permit(hc,"A",StepWindow(former.minusSeconds(60),former)).windows.isEmpty())
    }

    @Test fun auxiliaryDailyTotalsStayUnavailableWhenDayIsOnlyPartlyAuthorized()=runTest {
        registry.authorize(hc,"A");clock.now=clock.now.plusSeconds(60);val raw=FakeHealth();val access=HealthOwnerAccess(registry,"A"){}
        val g=OwnedHealthConnectGateway(raw,raw,access)
        assertNull(g.aggregateDistance(StepWindow(clock.now.minusSeconds(3600),clock.now)))
        assertEquals(0,raw.distanceReads);assertTrue(access.states.value[hc] is HealthOwnershipState.PartialCoverage)
    }

    @Test fun invalidSavedRecordingRowsRemainUnavailableRatherThanNegativeOrZero() {
        val row=com.sprint.health.data.local.entity.LocalStepDayEntity("invalid","2026-11-15","UTC",-1,0,1,1,"Unknown")
        assertNull(reconcileDayCandidates(listOf(row)))
        assertNull(reconcileDayCandidates(listOf(row.copy(count=0,windowEnd=0))))
    }
    @Test fun disjointSessionTotalCannotOverflowIntoNegativeSteps() {
        val first=com.sprint.health.data.local.entity.LocalStepDayEntity("first","2026-11-15","UTC",Long.MAX_VALUE,0,1,1,"Unknown")
        val second=first.copy(sessionId="second",windowStart=2,windowEnd=3)
        denied { reconcileDayCandidates(listOf(first,second)) }
    }

    @Test fun providerCapabilityLossRevokesConnectedAuthorization()=runTest {
        registry.authorizeRecentHistory("A");val raw=FakeHealth();val g=OwnedHealthConnectGateway(raw,raw,HealthOwnerAccess(registry,"A"){})
        raw.availabilityState=HealthAvailability.Unsupported;assertEquals(HealthAvailability.Unsupported,g.availability())
        raw.availabilityState=HealthAvailability.Available;assertFalse(g.hasReadPermission())
    }
    @Test fun phoneCapabilityLossInvalidatesPreviouslyScheduledWork()=runTest {
        registry.authorize(phone,"A");val raw=FakePhone();val g=OwnedRecordingGateway(raw,HealthOwnerAccess(registry,"A"){});g.subscribe()
        val token=RecordingWorkToken.capture(registry,"A")!!;raw.capabilityState=LocalCapability.PlayServicesMissing;g.capability()
        assertEquals(RecordingPhase.Closing,registry.binding(phone).phase);denied { token.validate(registry) }
    }
    @Test fun delayedConsentCannotAuthorizeAFormerOrReplacementAccount() {
        var active=true;val old=HealthOwnerAccess(registry,"A"){check(active)}
        val callback={old.requestAuthorization(hc)};active=false;registry.authorize(hc,"B")
        assertEquals(HealthOwnershipState.AccountUnavailable,callback());assertEquals("B",registry.binding(hc).owner)
    }

    @Test fun missingOsPermissionDoesNotHideTheRequiredSprintDecision()=runTest {
        val raw=FakeHealth();raw.granted=emptySet();val access=HealthOwnerAccess(registry,"A"){}
        assertFalse(OwnedHealthConnectGateway(raw,raw,access).hasReadPermission())
        assertEquals(HealthOwnershipState.AuthorizationRequired,access.states.value[hc])
    }

    @Test fun globalOsRevocationObservedByBRevokesADormantGrantWithoutAuthorizingB()=runTest {
        registry.authorizeRecentHistory("A");registry.observeProviderPermissions(AndroidStepGateway.AllReadPermissions)
        registry.suspendOwner("A");val raw=FakeHealth();raw.granted=emptySet()
        val b=OwnedHealthConnectGateway(raw,raw,HealthOwnerAccess(registry,"B"){})
        assertFalse(b.hasReadPermission());assertEquals(HealthOwnershipState.Revoked,registry.state(hc,"A"))
        raw.granted=AndroidStepGateway.AllReadPermissions;assertFalse(b.hasReadPermission())
        assertEquals(HealthOwnershipState.Revoked,registry.state(hc,"A"));assertTrue(raw.windows.isEmpty())
    }
    @Test fun phonePermissionLossDoesNotBelongOnlyToTheForegroundAccount()=runTest {
        registry.authorize(phone,"A");val s=registry.beginRecording("A");registry.recordingStarted("A",s.id)
        val raw=FakePhone();raw.permitted=false
        assertFalse(OwnedRecordingGateway(raw,HealthOwnerAccess(registry,"B"){}).hasPermission())
        assertEquals(HealthAuthorization.Revoked,registry.binding(phone).authorization)
        assertEquals(RecordingPhase.Closing,registry.binding(phone).phase)
    }

    @Test fun invalidatedHealthChildrenCancelInsteadOfCrashingTheirSupervisor()=runTest {
        var uncaught:Throwable?=null
        val scope=CoroutineScope(SupervisorJob()+kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)+CoroutineExceptionHandler { _,e -> uncaught=e })
        val access=HealthOwnerAccess(registry,"A"){}
        access.invalidate()
        scope.launch { access.requireActive() }
        testScheduler.runCurrent()
        assertNull(uncaught)
        scope.cancel()
    }

    @Test fun phoneStepSelectionDoesNotRevokeIndependentlyAuthorizedConnectedMetrics()=runTest {
        registry.authorizeRecentHistory("A");registry.select(phone,"A")
        val raw=FakeHealth();val gateway=OwnedHealthConnectGateway(raw,raw,HealthOwnerAccess(registry,"A"){})
        assertFalse(gateway.hasReadPermission())
        assertTrue(AndroidStepGateway.ReadDistancePermission in gateway.getGrantedPermissions())
        assertNotNull(gateway.aggregateDistance(StepWindow(clock.now.minusSeconds(60),clock.now)))
        assertEquals(1,raw.distanceReads)
    }

    @Test fun partialCoveragePreservesPermittedReadAndDoesNotOverwriteState()=runTest {
        registry.authorize(hc,"A")
        clock.now=clock.now.plusSeconds(3600)
        val raw=FakeHealth()
        val access=HealthOwnerAccess(registry,"A"){}
        val g=OwnedHealthConnectGateway(raw,raw,access)
        val fullDay=StepWindow(clock.now.minusSeconds(7200),clock.now)
        val result=g.aggregate(fullDay)
        assertNotNull(result)
        assertTrue(result!!.coverageMayBeLimited)
        assertTrue(access.states.value[hc] is HealthOwnershipState.PartialCoverage)
        assertTrue(g.hasReadPermission())
        assertTrue(access.states.value[hc] is HealthOwnershipState.PartialCoverage)
        assertEquals(AndroidStepGateway.AllReadPermissions, g.getGrantedPermissions())
    }

    @Test fun partialCoverageDoesNotAuthorizeQueryOutsideAllowedInterval()=runTest {
        val authTime=clock.now
        registry.authorize(hc,"A")
        clock.now=clock.now.plusSeconds(3600)
        val raw=FakeHealth()
        val access=HealthOwnerAccess(registry,"A"){}
        val g=OwnedHealthConnectGateway(raw,raw,access)
        val beforeAuth=StepWindow(authTime.minusSeconds(7200),authTime.minusSeconds(3600))
        val result=g.aggregate(beforeAuth)
        assertNull(result)
        assertTrue(raw.windows.isEmpty())
    }

    @Test fun missingAndroidReadPermissionRemainsADenialUnderPartialCoverage()=runTest {
        registry.authorize(hc,"A")
        clock.now=clock.now.plusSeconds(3600)
        val raw=FakeHealth()
        raw.granted=emptySet()
        val access=HealthOwnerAccess(registry,"A"){}
        val g=OwnedHealthConnectGateway(raw,raw,access)
        assertFalse(g.hasReadPermission())
        assertEquals(emptySet<String>(), g.getGrantedPermissions())
        denied { runBlocking { g.aggregate(StepWindow(clock.now.minusSeconds(1800),clock.now)) } }
        assertTrue(raw.windows.isEmpty())
        assertEquals(HealthOwnershipState.PermissionMissing, access.states.value[hc])
    }

    @Test fun competingAccountCannotUseOwnersPartialCoverageState()=runTest {
        registry.authorize(hc,"A")
        clock.now=clock.now.plusSeconds(3600)
        val raw=FakeHealth()
        val accessA=HealthOwnerAccess(registry,"A"){}
        OwnedHealthConnectGateway(raw,raw,accessA).aggregate(StepWindow(clock.now.minusSeconds(7200),clock.now))
        assertTrue(accessA.states.value[hc] is HealthOwnershipState.PartialCoverage)

        val accessB=HealthOwnerAccess(registry,"B"){}
        val gB=OwnedHealthConnectGateway(raw,raw,accessB)
        assertFalse(gB.hasReadPermission())
        assertEquals(emptySet<String>(), gB.getGrantedPermissions())
        denied { runBlocking { gB.aggregate(StepWindow(clock.now.minusSeconds(1800),clock.now)) } }
        assertEquals(HealthOwnershipState.TransferRequired, registry.state(hc,"B"))
    }

    @Test fun revokedAuthorizationCannotBeTreatedAsValidPartialCoverage()=runTest {
        registry.authorize(hc,"A")
        clock.now=clock.now.plusSeconds(3600)
        val raw=FakeHealth()
        val access=HealthOwnerAccess(registry,"A"){}
        val g=OwnedHealthConnectGateway(raw,raw,access)
        g.aggregate(StepWindow(clock.now.minusSeconds(7200),clock.now))
        assertTrue(access.states.value[hc] is HealthOwnershipState.PartialCoverage)

        registry.revoke(hc,"A")
        assertFalse(g.hasReadPermission())
        assertEquals(emptySet<String>(), g.getGrantedPermissions())
        denied { runBlocking { g.aggregate(StepWindow(clock.now.minusSeconds(1800),clock.now)) } }
        assertEquals(HealthOwnershipState.Revoked, registry.state(hc,"A"))
    }

    @Test fun staleAccountOrAuthorizationGenerationCannotPublishResults()=runTest {
        registry.authorize(hc,"A")
        clock.now=clock.now.plusSeconds(3600)
        val raw=FakeHealth()
        val gate=CompletableDeferred<Unit>()
        raw.barrier=gate
        val access=HealthOwnerAccess(registry,"A"){}
        val g=OwnedHealthConnectGateway(raw,raw,access)
        val read=async { runCatching { g.aggregate(StepWindow(clock.now.minusSeconds(1800),clock.now)) } }
        yield()
        registry.select(phone,"A")
        gate.complete(Unit)
        val result=read.await()
        assertTrue(result.isFailure)
    }

}
