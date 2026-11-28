package com.sprint.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.*
import com.sprint.health.data.sync.*
import com.sprint.health.data.workout.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Actual Room/repositories with deterministic transport. Real REST is tested separately. */
class TrainingGraphRepositoryTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private val user="training-${UUID.randomUUID()}"
    private lateinit var db: SprintDatabase
    private lateinit var sync: SyncRepository
    private val service=Service()
    private class Service: SupabaseSyncService {
        override val isConfigured=true
        val roots=mutableMapOf<String,JSONArray>(); val graphs=mutableMapOf<String,JSONObject>()
        var fail=false; var writes=0
        override suspend fun upsertRecords(tableName:String,records:List<JSONObject>,accessToken:String): Result<JSONArray> = Result.success(JSONArray().apply { records.forEach { put(it) } })
        var revision=0
        override suspend fun commitTrainingGraph(type:String,graph:JSONObject,accessToken:String,mutationId:String)=
            pushTrainingGraph(type,graph,accessToken).map { GraphCommit(++revision,false) }
        override suspend fun pushTrainingGraph(type:String,graph:JSONObject,accessToken:String):Result<Unit> {
            writes++;graphs[graph.getString("id")]=JSONObject(graph.toString())
            if(fail) { fail=false;return Result.failure(Exception("Lost response")) }
            return Result.success(Unit)
        }
        override suspend fun pullTrainingGraph(type:String,id:String,accessToken:String)=Result.success(graphs[id])
        override suspend fun pullRecords(tableName:String,userId:String,updatedAfterIso:String?,accessToken:String)=Result.success(roots[tableName]?:JSONArray())
        override suspend fun deleteUserAccount(accessToken:String)=Result.success(Unit)
    }
    @Before fun setup() { db=SprintDatabase.forAccount(context,user);sync=SyncRepository(db,service) }
    @After fun cleanup() { SprintDatabase.closeAccount(user);context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(user)}.db") }
    private suspend fun workout():String {
        val repo=RoomWorkoutRepository(db)
        val root=repo.startEmptySession("Synthetic graph",LocalDate.of(2026,11,16),ZoneId.of("UTC"))
        val ex=repo.addExerciseToSession(root.id,"retired-catalog","Historical squat",WorkoutMeasurementType.WEIGHT_AND_REPS)
        val set=ex.sets.single().copy(weightGrams=74551,reps=7,isCompleted=true,completedAtEpochMs=1000,rpe=7.5)
        repo.updateSet(set)
        repo.finishSession(root.id,123,System.currentTimeMillis()).getOrThrow()
        return root.id
    }
    private suspend fun routine():String=RoomRoutineRepository(db).saveCustomRoutine(CustomWorkoutRoutine("opaque-routine","Synthetic routine",exercises=listOf(
        CustomRoutineExercise("ex-second","opaque-routine","old-catalog","Second",9,1,"7",73,listOf(CustomRoutineSet("set-second","ex-second",1,74551,7,12))),
        CustomRoutineExercise("ex-first","opaque-routine","squat","First",0,1,"5",61,listOf(CustomRoutineSet("set-first","ex-first",1,null,5,null))))))
    @Test fun completeWorkoutDurablyQueuesEverySupportedChild()=runBlocking {
        val id=workout();val payload=JSONObject(db.syncOutboxDao().getPendingMutations().single().payloadJson)
        assertEquals(id,payload.getString("id"));assertEquals(74551,payload.getJSONArray("sets").getJSONObject(0).getInt("weight_grams"))
        assertEquals(7.5,payload.getJSONArray("sets").getJSONObject(0).getDouble("rpe"),0.0)
    }
    @Test fun routineSaveAndOutboxAreOneTransaction()=runBlocking {
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_queue BEFORE INSERT ON sync_outbox BEGIN SELECT RAISE(ABORT,'controlled failure'); END")
        assertTrue(runCatching { routine() }.isFailure)
        assertTrue(db.workoutRoutineDao().getAllRoutines().isEmpty())
        assertTrue(db.workoutRoutineDao().getRoutineExercises("opaque-routine").isEmpty())
        assertEquals(0,sync.getPendingCount())
    }
    @Test fun failedWorkoutCompletionRollsBackGraphAndStatus()=runBlocking {
        val repo=RoomWorkoutRepository(db);val root=repo.startEmptySession("Pending",LocalDate.now(),ZoneId.of("UTC"))
        val ex=repo.addExerciseToSession(root.id,"squat","Squat",WorkoutMeasurementType.WEIGHT_AND_REPS)
        repo.updateSet(ex.sets.single().copy(isCompleted=true,reps=5))
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_queue BEFORE INSERT ON sync_outbox BEGIN SELECT RAISE(ABORT,'controlled failure'); END")
        assertTrue(runCatching { repo.finishSession(root.id,10,System.currentTimeMillis()) }.isFailure)
        assertEquals("ACTIVE",db.workoutSessionDao().getSessionById(root.id)?.status)
        assertEquals(1,db.workoutSetDao().getSetsForSession(root.id).size)
    }
    @Test fun rejectedEmptyFinishPreservesEditorBuffers()=runBlocking {
        val repo=RoomWorkoutRepository(db);val root=repo.startEmptySession("Pending",LocalDate.now(),ZoneId.of("UTC"))
        repo.addExerciseToSession(root.id,"squat","Squat",WorkoutMeasurementType.WEIGHT_AND_REPS)
        assertTrue(repo.finishSession(root.id,10,System.currentTimeMillis()).isFailure)
        assertEquals(1,db.workoutSetDao().getSetsForSession(root.id).size)
        assertEquals(0,sync.getPendingCount())
    }
    @Test fun offlineHistoricalEditDurablyQueuesFullGraph()=runBlocking {
        val id=workout();db.syncOutboxDao().clearAll();val set=db.workoutSetDao().getSetsForSession(id).single()
        RoomWorkoutRepository(db).updateHistoricalSet(id,set.id,74551,9,null,null).getOrThrow()
        assertEquals(9,JSONObject(db.syncOutboxDao().getPendingMutations().single().payloadJson).getJSONArray("sets").getJSONObject(0).getInt("reps"))
    }
    @Test fun routineEditingRetainsStableChildIdsAndOrder()=runBlocking {
        val id=routine();val repo=RoomRoutineRepository(db);val original=repo.getCustomRoutineSnapshot(id)!!
        repo.saveCustomRoutine(original.copy(exercises=original.exercises.reversed()))
        val edited=repo.getCustomRoutineSnapshot(id)!!
        assertEquals(listOf("ex-first","ex-second"),edited.exercises.map { it.id })
        assertEquals(listOf(0,1),edited.exercises.map { it.displayOrder })
        assertEquals(setOf("set-first","set-second"),edited.exercises.flatMap { it.sets }.map { it.id }.toSet())
    }
    @Test fun pendingGraphSurvivesDatabaseRecreation()=runBlocking {
        val id=workout();SprintDatabase.closeAccount(user);db=SprintDatabase.forAccount(context,user)
        sync=SyncRepository(db,service);sync.pushPendingMutations(user,"test").getOrThrow()
        assertEquals(1,service.graphs[id]?.getJSONArray("sets")?.length());assertEquals(0,sync.getPendingCount())
    }
    @Test fun lostSuccessfulResponseRetriesWithoutDuplicateGraph()=runBlocking {
        val id=workout();service.fail=true
        assertTrue(sync.pushPendingMutations(user,"test").isFailure);assertEquals(1,sync.getPendingCount())
        sync.pushPendingMutations(user,"test").getOrThrow()
        assertEquals(1,service.graphs.size);assertEquals(1,service.graphs[id]?.getJSONArray("sets")?.length())
        assertEquals(0,sync.getPendingCount())
    }
    @Test fun completeRemoteGraphRestoresIntoEmptyRoomIdempotently()=runBlocking {
        val id=workout();val expected=db.workoutSessionDao().getSessionWithExercises(id)!!
        val row=TrainingGraph.owned(JSONObject(db.syncOutboxDao().getPendingMutations().single().payloadJson),user)
        db.workoutSessionDao().deleteSessionById(id);db.syncOutboxDao().clearAll()
        service.roots["user_workout_sessions"]=JSONArray().put(row);service.graphs[id]=row
        repeat(2) { sync.pullRemoteChanges(user,"test").getOrThrow() }
        assertEquals(expected,db.workoutSessionDao().getSessionWithExercises(id))
        assertEquals(0,sync.getPendingCount())
    }
    @Test fun metadataOnlyRemoteRootNeverErasesLocalDetail()=runBlocking {
        val id=workout();val expected=db.workoutSetDao().getSetsForSession(id)
        val row=SyncMappers.workoutSessionToJson(db.workoutSessionDao().getSessionById(id)!!,user)
        db.syncOutboxDao().clearAll();service.roots["user_workout_sessions"]=JSONArray().put(row)
        sync.pullRemoteChanges(user,"test").getOrThrow()
        assertEquals(expected,db.workoutSetDao().getSetsForSession(id))
    }
    @Test fun malformedChildRollsBackEntireReplayAndCompletionTime()=runBlocking {
        val id=workout();val row=TrainingGraph.owned(JSONObject(db.syncOutboxDao().getPendingMutations().single().payloadJson),user)
        row.getJSONArray("sets").getJSONObject(0).put("exercise_id","missing")
        db.workoutSessionDao().deleteSessionById(id);db.syncOutboxDao().clearAll()
        service.roots["user_workout_sessions"]=JSONArray().put(row);service.graphs[id]=row
        assertTrue(runCatching { sync.pullRemoteChanges(user,"test").getOrThrow() }.isFailure)
        assertNull(db.workoutSessionDao().getSessionById(id));assertNull(sync.getLastSyncTimestampEpochMs())
    }
    @Test fun backfillIsDurableAndIdempotentForExistingGraphs()=runBlocking {
        val id=workout();routine();db.syncOutboxDao().clearAll()
        repeat(2) { sync.backfillTrainingGraphs(user) }
        assertEquals(2,sync.getPendingCount());assertNotNull(db.syncStateDao().getState("training_backfill_v1:WORKOUT_SESSION:$id"))
    }
    @Test fun oldMetadataOutboxUpgradesFromCorrectLocalGraph()=runBlocking {
        val id=workout();db.syncOutboxDao().clearAll()
        sync.enqueueMutation(SyncEntityType.WORKOUT_SESSION,id,SyncMutationType.UPSERT,SyncMappers.workoutSessionToJson(db.workoutSessionDao().getSessionById(id)!!,""))
        sync.pushPendingMutations(user,"test").getOrThrow();assertEquals(1,service.graphs[id]?.getJSONArray("sets")?.length())
    }
    @Test fun descendantReceiptInvalidatesQueuedGraphAndLateSnapshot()=runBlocking {
        val id=workout();val set=db.workoutSetDao().getSetsForSession(id).single()
        service.roots["sync_deleted_ids"]=JSONArray().put(JSONObject().put("user_id",user).put("entity_table","user_workout_sets").put("entity_id",set.id))
        sync.pullRemoteChanges(user,"test").getOrThrow()
        assertTrue(db.workoutSetDao().getSetsForSession(id).isEmpty());assertEquals(0,sync.getPendingCount())
    }
    @Test fun disabledConsentMakesNoNetworkRequest()=runBlocking {
        workout();val denied=SyncRepository(db,service,isSyncAllowed={false})
        assertTrue(denied.syncAll(user,"test") is SyncResult.Failure)
        assertEquals(0,service.writes);assertEquals(1,sync.getPendingCount())
    }
    @Test fun accountOwnedFilesNeverShareGraphs()=runBlocking {
        val id=workout();val other="other-${UUID.randomUUID()}";val b=SprintDatabase.forAccount(context,other)
        try { assertNull(b.workoutSessionDao().getSessionWithExercises(id));assertEquals(0,b.syncOutboxDao().countPendingDirect()) }
        finally { SprintDatabase.closeAccount(other);context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(other)}.db") }
    }
    @Test fun freshLegacyRoutineIsNotBackfilledAsIntentionallyEmpty()=runBlocking {
        val id=routine();val entity=db.workoutRoutineDao().getRoutineById(id)!!
        db.workoutRoutineDao().deleteRoutineById(id);db.syncOutboxDao().clearAll()
        service.roots["user_workout_routines"]=JSONArray().put(SyncMappers.workoutRoutineToJson(entity,user))
        sync.pullRemoteChanges(user,"test").getOrThrow()
        sync.backfillTrainingGraphs(user)
        assertEquals(0,sync.getPendingCount());assertNotNull(db.workoutRoutineDao().getRoutineById(id))
    }
    @Test fun newerLegacyMetadataRebasesEligibleExistingGraphBackfill()=runBlocking {
        val id=workout();db.syncOutboxDao().clearAll()
        val row=SyncMappers.workoutSessionToJson(db.workoutSessionDao().getSessionById(id)!!,user).put("title","Newer remote title").put("updated_at","2090-01-01T00:00:00Z")
        sync.backfillTrainingGraphs(user);sync.pushPendingMutations(user,"test").getOrThrow()
        service.roots["user_workout_sessions"]=JSONArray().put(row)
        sync.pullRemoteChanges(user,"test").getOrThrow();sync.backfillTrainingGraphs(user)
        val pending=JSONObject(db.syncOutboxDao().getPendingMutations().single().payloadJson)
        assertEquals("Newer remote title",pending.getString("title"));assertEquals(1,pending.getJSONArray("sets").length())
    }
    @Test fun equalTimestampOutboxKeepsLatestPersistedSnapshot()=runBlocking {
        val id=workout();val original=db.syncOutboxDao().getPendingMutations().single();db.syncOutboxDao().clearAll()
        val first=JSONObject(original.payloadJson).put("title","First")
        val latest=JSONObject(original.payloadJson).put("title","Latest")
        db.syncOutboxDao().insert(original.copy(id="first",payloadJson=first.toString()))
        db.syncOutboxDao().insert(original.copy(id="last",payloadJson=latest.toString()))
        sync.pushPendingMutations(user,"test").getOrThrow()
        assertEquals("Latest",service.graphs[id]?.getString("title"));assertEquals(0,sync.getPendingCount())
    }

}
