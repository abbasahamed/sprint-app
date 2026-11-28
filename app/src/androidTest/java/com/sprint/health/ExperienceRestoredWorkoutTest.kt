package com.sprint.health

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.*
import com.sprint.health.data.local.relation.*
import com.sprint.health.data.sync.*
import com.sprint.health.data.workout.RoomWorkoutRepository
import com.sprint.health.feature.training.WorkoutDetailScreen
import com.sprint.health.feature.training.WorkoutHistoryViewModel
import com.sprint.health.ui.theme.SprintTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Production replay + actual empty Room + native UI; deterministic transport, not HTTP/Auth evidence. */
class ExperienceRestoredWorkoutTest {
    @get:Rule val compose=createComposeRule()
    @Test fun restoredFieldsRenderInBothThemesWithoutInventedMissingRepetitions()=runBlocking {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val db=SprintDatabase.createInMemory(context)
        val store=ViewModelStore()
        val root=WorkoutSessionEntity("visual-restored","Synthetic restored workout","COMPLETED",1000,2000,123,null,"2026-11-16","UTC",null,null,1000,2000)
        val exercise=WorkoutExerciseEntity("visual-ex",root.id,"barbell_back_squat","Synthetic squat",0,"WEIGHT_AND_REPS",null)
        val known=WorkoutSetEntity("visual-known",exercise.id,1,weightGrams=74551,reps=7,durationSeconds=12,distanceMeters=37,isCompleted=true,rpe=7.5)
        val missing=WorkoutSetEntity("visual-missing",exercise.id,2,isCompleted=true)
        val graph=TrainingGraph.workout(WorkoutSessionWithExercises(root,listOf(WorkoutExerciseWithSets(exercise,listOf(known,missing)))),"synthetic-visual-owner")
        val transport=object:SupabaseSyncService {
            override val isConfigured=true
            override suspend fun upsertRecords(tableName:String,records:List<JSONObject>,accessToken:String):Result<JSONArray> = error("Unexpected push")
            override suspend fun deleteUserAccount(accessToken:String):Result<Unit> = error("Unexpected deletion")
            override suspend fun pullRecords(tableName:String,userId:String,updatedAfterIso:String?,accessToken:String)=
                Result.success(if(tableName=="user_workout_sessions") JSONArray().put(graph) else JSONArray())
            override suspend fun pullTrainingGraph(type:String,id:String,accessToken:String)=Result.success<JSONObject?>(if(id==root.id) graph else null)
        }
        lateinit var vm:WorkoutHistoryViewModel
        var dark by mutableStateOf(true)
        try {
            assertNull(db.workoutSessionDao().getSessionById(root.id))
            val sync=SyncRepository(db,transport)
            repeat(2) { sync.pullRemoteChanges("synthetic-visual-owner","fixture-token").getOrThrow() }
            assertEquals(listOf(known,missing),db.workoutSetDao().getSetsForSession(root.id))
            assertEquals(0,sync.getPendingCount())
            compose.runOnIdle { vm=WorkoutHistoryViewModel(RoomWorkoutRepository(db));store.put("restored",vm) }
            compose.setContent { SprintTheme(darkTheme=dark) { Surface(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) { WorkoutDetailScreen(root.id,vm,{}) } } }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Synthetic restored workout").fetchSemanticsNodes().isNotEmpty() }
            for(appearance in listOf("dark","light")) {
                compose.runOnIdle { dark=appearance=="dark" }
                compose.onNodeWithText("RPE 7.5").performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("12 seconds recorded").assertExists()
                compose.onNodeWithText("37 m recorded").assertExists()
                compose.onNodeWithText("Weight not recorded × Reps not recorded").performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("0 reps").assertDoesNotExist()
                compose.onNodeWithText("Bodyweight").assertDoesNotExist()
                compose.waitForIdle()
                android.os.SystemClock.sleep(300) // Visual settlement only, not a synchronization race.
                val dir=File(context.getExternalFilesDir(null),"phase-5b/restored").apply { mkdirs() }
                val bitmap=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                File(dir,"$appearance-restored-details.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            }
        } finally { compose.runOnIdle { store.clear() };db.close() }
        Unit
    }
}
