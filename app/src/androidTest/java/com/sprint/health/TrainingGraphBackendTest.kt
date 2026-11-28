package com.sprint.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.auth.AuthSession
import com.sprint.health.data.auth.RealSupabaseAuthService
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.sync.RealSupabaseSyncService
import com.sprint.health.data.sync.SyncResult
import com.sprint.health.data.workout.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID

/** Real native Auth + Mailpit + sync + account Room. No UI or physical sensor claim. */
class TrainingGraphBackendTest {
    private fun mail(path:String):JSONObject {
        val c=URL("http://10.0.2.2:54324$path").openConnection() as HttpURLConnection
        c.connectTimeout=10000;c.readTimeout=10000
        return try { check(c.responseCode==200);JSONObject(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
    }
    private suspend fun account(auth:RealSupabaseAuthService):AuthSession {
        val email="training-native-${UUID.randomUUID()}@sprint.local";val password=UUID.randomUUID().toString()+"aA!9"
        check(auth.register(email,password).getOrThrow().isVerificationRequired)
        var link:String?=null
        val deadline=System.nanoTime()+15_000_000_000L
        while(link==null && System.nanoTime()<deadline) {
            val messages=mail("/api/v1/messages").getJSONArray("messages")
            for(i in 0 until messages.length()) {
                val m=messages.getJSONObject(i);val to=m.getJSONArray("To")
                if((0 until to.length()).any { to.getJSONObject(it).getString("Address")==email }) {
                    val body=mail("/api/v1/message/"+m.getString("ID"))
                    link=Regex("https?://[^\\s<>\"']+/auth/v1/verify[^\\s<>\"']*").find(body.optString("HTML")+body.optString("Text"))?.value?.replace("&amp;","&")
                }
            }
            if(link==null) kotlinx.coroutines.delay(100)
        }
        val original=URL(checkNotNull(link));check(original.host in listOf("localhost","127.0.0.1"))
        val verify=URL("http://10.0.2.2:54321"+original.file).openConnection() as HttpURLConnection
        verify.instanceFollowRedirects=false
        try { check(verify.responseCode in listOf(302,303)) } finally { verify.disconnect() }
        return auth.login(email,password).getOrThrow()
    }
    @Test fun actualGraphPushEmptyDatabaseRestoreAndAccountIsolation()=runBlocking {
        check(BuildConfig.SPRINT_LOCAL_BACKEND) { "Required local backend integration must not silently skip" }
        val config=BackendConfiguration.load();check(config.url=="http://10.0.2.2:54321")
        val auth=RealSupabaseAuthService(config);val remote=RealSupabaseSyncService(config)
        val a=account(auth);val b=account(auth)
        val context=ApplicationProvider.getApplicationContext<Context>()
        val coordinator=AccountScopeCoordinator(context,remote)
        suspend fun close() {
            val prior=coordinator.currentScope();coordinator.signOut();prior?.lease?.closed?.await()
        }
        try {
            coordinator.switchToAccount(a.userId)
            val scope=coordinator.requireScope(a.userId);scope.lease.bindSession(a.userId,a.accessToken);scope.profile.setSyncEnabled(true)
            val routineId=scope.routine.saveCustomRoutine(CustomWorkoutRoutine("opaque-native-routine","Synthetic full routine",exercises=listOf(
                CustomRoutineExercise("opaque-native-ex","opaque-native-routine","retired-exercise","Historical exercise",0,2,"7 reps",73,
                    listOf(CustomRoutineSet("opaque-native-set-1","opaque-native-ex",1,74551,7,null),CustomRoutineSet("opaque-native-set-2","opaque-native-ex",2,0,9,12))))))
            val routine=scope.routine.getCustomRoutineSnapshot(routineId)!!
            val workout=scope.workout.startFromCustomRoutine(routine,LocalDate.of(2026,11,16),ZoneId.of("Asia/Kolkata"))
            for(ex in workout.exercises) for(set in ex.sets) scope.workout.updateSet(set.copy(isCompleted=true,completedAtEpochMs=System.currentTimeMillis(),rpe=7.5,distanceMeters=37))
            scope.workout.finishSession(workout.id,123,System.currentTimeMillis()).getOrThrow()
            val expected=scope.database.workoutSessionDao().getSessionWithExercises(workout.id)!!
            val expectedRoutine=scope.database.workoutRoutineDao().getRoutineWithExercises(routineId)!!
            assertTrue(scope.sync.syncAll(a.userId,a.accessToken) is SyncResult.Success)
            assertEquals(0,scope.sync.getPendingCount())
            val tables=listOf("user_workout_sessions","user_workout_exercises","user_workout_sets","user_workout_routines","user_routine_exercises","user_routine_sets")
            val ownedRoots = mutableMapOf<String, JSONObject>()
            for(table in tables) {
                val rows=remote.pullRecords(table,a.userId,null,a.accessToken).getOrThrow()
                assertTrue(rows.length()>0)
                for(i in 0 until rows.length()) assertEquals(a.userId,rows.getJSONObject(i).getString("user_id"))
                assertEquals(0,remote.pullRecords(table,a.userId,null,b.accessToken).getOrThrow().length())
                if (table == "user_workout_sessions" || table == "user_workout_routines") {
                    assertEquals(1, rows.length())
                    ownedRoots[table] = rows.getJSONObject(0)
                }
            }
            val canonicalSession = ownedRoots.getValue("user_workout_sessions")
            val canonicalRoutine = ownedRoots.getValue("user_workout_routines")
            assertEquals(workout.id, canonicalSession.getString("id"))
            assertEquals(routineId, canonicalRoutine.getString("id"))
            assertEquals(2,remote.pullRecords("user_workout_sets",a.userId,null,a.accessToken).getOrThrow().length())
            close()
            assertTrue(context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(a.userId)}.db"))
            coordinator.switchToAccount(b.userId)
            val scopeB=coordinator.requireScope(b.userId);scopeB.lease.bindSession(b.userId,b.accessToken);scopeB.profile.setSyncEnabled(true)
            assertTrue(scopeB.sync.syncAll(b.userId,b.accessToken) is SyncResult.Success)
            assertTrue(scopeB.database.workoutSessionDao().getCompletedSessions().isEmpty())
            close()
            coordinator.switchToAccount(a.userId)
            val restored=coordinator.requireScope(a.userId);restored.lease.bindSession(a.userId,a.accessToken)
            assertTrue(restored.database.workoutSessionDao().getCompletedSessions().isEmpty())
            assertTrue(restored.database.workoutRoutineDao().getAllRoutines().isEmpty())
            assertTrue(restored.sync.syncAll(a.userId,a.accessToken) is SyncResult.Success)
            // Authoritative graph writers assign updated_at. Compare that field with the
            // owner-authorized server row and retain exact equality for all original data.
            assertEquals(expected.copy(session = expected.session.copy(
                updatedAtEpochMs = OffsetDateTime.parse(canonicalSession.getString("updated_at")).toInstant().toEpochMilli()
            )), restored.database.workoutSessionDao().getSessionWithExercises(workout.id))
            assertEquals(expectedRoutine.copy(routine = expectedRoutine.routine.copy(
                updatedAtEpochMs = OffsetDateTime.parse(canonicalRoutine.getString("updated_at")).toInstant().toEpochMilli()
            )), restored.database.workoutRoutineDao().getRoutineWithExercises(routineId))
            val sessionRevision = canonicalSession.getInt("revision")
            val routineRevision = canonicalRoutine.getInt("revision")
            assertTrue(sessionRevision > 0 && routineRevision > 0)
            val state = restored.database.syncStateDao()
            assertEquals(sessionRevision.toString(), state.getState("remote_revision:WORKOUT_SESSION:${workout.id}")?.value)
            assertEquals(routineRevision.toString(), state.getState("remote_revision:WORKOUT_ROUTINE:$routineId")?.value)
            assertEquals(0,restored.sync.getPendingCount())
            repeat(2) { assertTrue(restored.sync.syncAll(a.userId,a.accessToken) is SyncResult.Success) }
            assertEquals(2,restored.database.workoutSetDao().getSetsForSession(workout.id).size)
            assertEquals(0,restored.sync.getPendingCount())
        } finally {
            close()
            remote.deleteUserAccount(a.accessToken).getOrThrow();remote.deleteUserAccount(b.accessToken).getOrThrow()
            for(user in listOf(a.userId,b.userId)) context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(user)}.db")
        }
    }
}
