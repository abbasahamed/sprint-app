package com.sprint.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.sync.*
import com.sprint.health.data.workout.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class TrainingGraphLeaseTest {
    @Test fun accountSwitchDuringNonCooperativeGraphUploadCannotAcknowledgeOrPublishToB()=runBlocking {
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        val service=object:SupabaseSyncService {
            override val isConfigured=true
            override suspend fun upsertRecords(tableName:String,records:List<JSONObject>,accessToken:String): Result<JSONArray> = Result.success(JSONArray().apply { records.forEach { put(it) } })
            override suspend fun commitTrainingGraph(type:String,graph:JSONObject,accessToken:String,mutationId:String)=
                pushTrainingGraph(type,graph,accessToken).map { GraphCommit(1,false) }
            override suspend fun pushTrainingGraph(type:String,graph:JSONObject,accessToken:String):Result<Unit> {
                assertEquals("token-a",accessToken)
                withContext(NonCancellable) { entered.complete(Unit);release.await() }
                return Result.success(Unit)
            }
            override suspend fun pullRecords(tableName:String,userId:String,updatedAfterIso:String?,accessToken:String)=Result.success(JSONArray())
            override suspend fun deleteUserAccount(accessToken:String)=Result.success(Unit)
        }
        val context=ApplicationProvider.getApplicationContext<Context>();val a="lease-a-${UUID.randomUUID()}";val b="lease-b-${UUID.randomUUID()}"
        val coordinator=AccountScopeCoordinator(context,service)
        coordinator.switchToAccount(a);val first=coordinator.requireScope(a);first.lease.bindSession(a,"token-a");first.profile.setSyncEnabled(true)
        val root=first.workout.startEmptySession("Synthetic",LocalDate.now(),ZoneId.of("UTC"))
        val ex=first.workout.addExerciseToSession(root.id,"squat","Squat",WorkoutMeasurementType.WEIGHT_AND_REPS)
        first.workout.updateSet(ex.sets.single().copy(isCompleted=true,reps=7));first.workout.finishSession(root.id,10,System.currentTimeMillis()).getOrThrow()
        try {
            val pending=async { runCatching { first.sync.syncAll(a,"token-a") } }
            entered.await();coordinator.switchToAccount(b)
            val second=coordinator.requireScope(b);second.lease.bindSession(b,"token-b")
            release.complete(Unit)
            assertTrue(pending.await().isFailure);first.lease.closed.await()
            assertTrue(second.database.workoutSessionDao().getCompletedSessions().isEmpty())
            assertEquals(0,second.sync.getPendingCount())
            val retained=SprintDatabase.forAccount(context,a)
            assertEquals(1,retained.syncOutboxDao().countPendingDirect());SprintDatabase.closeAccount(a)
        } finally {
            release.complete(Unit);val active=coordinator.currentScope();coordinator.signOut();active?.lease?.closed?.await()
            for(id in listOf(a,b)) context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(id)}.db")
        }
    }
}
