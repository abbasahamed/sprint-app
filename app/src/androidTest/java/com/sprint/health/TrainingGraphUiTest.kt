package com.sprint.health

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.WorkoutSessionEntity
import com.sprint.health.data.workout.RoomWorkoutRepository
import com.sprint.health.feature.training.WorkoutDetailScreen
import com.sprint.health.feature.training.WorkoutHistoryScreen
import com.sprint.health.feature.training.WorkoutHistoryViewModel
import com.sprint.health.ui.theme.SprintTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.io.File

class TrainingGraphUiTest {
    @get:Rule val compose=createComposeRule()
    @Test fun metadataOnlyWorkoutShowsUnavailableDetailsInsteadOfInventedCounts()=runBlocking {
        val context=ApplicationProvider.getApplicationContext<Context>();val db=SprintDatabase.createInMemory(context)
        val store=ViewModelStore()
        db.workoutSessionDao().insertSession(WorkoutSessionEntity("legacy","Synthetic historical workout","COMPLETED",1000,2000,123,null,"2026-11-16","UTC",null,null,1000,2000))
        lateinit var vm:WorkoutHistoryViewModel
        compose.runOnIdle { vm=WorkoutHistoryViewModel(RoomWorkoutRepository(db));store.put("workout",vm) }
        try {
            compose.setContent { SprintTheme { Surface { WorkoutDetailScreen("legacy",vm,{}) } } }
            compose.waitUntil(10000) { compose.onAllNodesWithText("Workout details unavailable.",substring=true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Workout details unavailable.",substring=true).assertIsDisplayed()
            compose.onAllNodesWithText("—",useUnmergedTree=true).assertCountEquals(3)
            File(context.filesDir,"training-metadata-only.png").outputStream().use {
                compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
        } finally { compose.runOnIdle { store.clear() };db.close() }
        Unit
    }
    @Test fun metadataOnlyHistoryDoesNotInventZeroExerciseOrSetTotals()=runBlocking {
        val context=ApplicationProvider.getApplicationContext<Context>();val db=SprintDatabase.createInMemory(context)
        val store=ViewModelStore()
        db.workoutSessionDao().insertSession(WorkoutSessionEntity("legacy","Synthetic historical workout","COMPLETED",1000,2000,123,null,"2026-11-16","UTC",null,null,1000,2000))
        lateinit var vm:WorkoutHistoryViewModel
        compose.runOnIdle { vm=WorkoutHistoryViewModel(RoomWorkoutRepository(db));store.put("workout",vm) }
        try {
            compose.setContent { SprintTheme { Surface { WorkoutHistoryScreen(vm,{}, {}) } } }
            compose.waitUntil(10000) { compose.onAllNodesWithText("Synthetic historical workout").fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodesWithText("—",useUnmergedTree=true).assertCountEquals(3)
            File(context.filesDir,"training-metadata-history.png").outputStream().use {
                compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
        } finally { compose.runOnIdle { store.clear() };db.close() }
        Unit
    }

}
