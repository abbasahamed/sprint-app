package com.sprint.health

import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.auth.*
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.workout.WorkoutMeasurementType
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Fixed synthetic debug workload, same harness before/after. Not a release FPS claim. */
class ExperiencePerformanceTest {
    @get:Rule val compose=createEmptyComposeRule()
    private fun shell(command:String):String = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).use {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(it).bufferedReader().use { reader -> reader.readText() }
    }
    @Test(timeout=240_000) fun representativeInteractionWorkloads()=runBlocking {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val originalKeyboardSetting=shell("settings get secure show_ime_with_hard_keyboard").trim()
        val originalHandwritingSetting=shell("settings get secure stylus_handwriting_enabled").trim()
        val stage=InstrumentationRegistry.getArguments().getString("sprintExperienceStage")?:"verification"
        require(stage in listOf("before","after","verification"))
        val dir=File(context.getExternalFilesDir(null),"phase-5b/$stage").apply { mkdirs() }
        val user="experience-perf-${UUID.randomUUID()}";val coordinator=AccountScopeCoordinator(context)
        val session=AuthSession(user,"synthetic@sprint.local","fixture-token","fixture-refresh",System.currentTimeMillis()/1000+3600)
        val service=object:SupabaseAuthService by RealSupabaseAuthService(SupabaseConfig.Unconfigured) {
            override val isConfigured=true
            override suspend fun fetchProfile(userId:String,accessToken:String)=Result.success<UserProfile?>(UserProfile(userId,"Synthetic athlete",onboardingCompleted=true))
        }
        val auth=AuthRepository(service,InMemorySessionStore().apply { saveSession(session) },coordinator)
        auth.initialize();val scope=coordinator.requireScope(user)
        val workout=scope.workout.startEmptySession("Synthetic performance session",LocalDate.now(),ZoneId.of("UTC"))
        val ex=scope.workout.addExerciseToSession(workout.id,"barbell_back_squat","Synthetic squat",WorkoutMeasurementType.WEIGHT_AND_REPS)
        scope.workout.updateSet(ex.sets.single().copy(weightGrams=74551,reps=7))
        MainActivity.authRepositoryForTest=auth;MainActivity.defaultGuestModeForTest=false
        if(stage!="verification") { shell("cmd uimode night yes");shell("settings put system font_scale 1.0") }
        fun measure(name:String, action:()->Unit) {
            shell("dumpsys gfxinfo com.sprint.health reset")
            val begin=SystemClock.elapsedRealtimeNanos();action();compose.waitForIdle()
            val elapsed=SystemClock.elapsedRealtimeNanos()-begin
            File(dir,"$name.txt").writeText("workload=$name\nelapsed_ns=$elapsed\n"+shell("dumpsys gfxinfo com.sprint.health"))
        }
        fun capture(name:String) {
            if(stage!="after") return
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            android.os.SystemClock.sleep(500) // Let platform window/configuration transitions finish before a visual-only capture.
            val bitmap=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            File(dir,"$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        }
        var scenario:ActivityScenario<DemoActivity>?=null
        fun imeBottom():Int {
            var bottom=0
            scenario?.onActivity { bottom=androidx.core.view.ViewCompat.getRootWindowInsets(it.window.decorView)
                ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())?.bottom?:0 }
            return bottom
        }
        try {
            measure("activity_startup") { scenario=ActivityScenario.launch(DemoActivity::class.java);compose.onNodeWithContentDescription("Health").assertExists() }
            measure("home_scroll") { repeat(4) { compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp();swipeDown() } } }
            measure("tabs") { repeat(3) { for(label in listOf("Health","Training","Trends",context.getString(R.string.sprint_home))) compose.onNodeWithContentDescription(label).performClick() } }
            compose.onNodeWithContentDescription("Trends").performClick()
            measure("chart_periods") { repeat(3) { for(label in listOf("Month","Year","Week")) compose.onNodeWithText(label).performClick() } }
            compose.onNodeWithContentDescription("Training").performClick()
            compose.onNodeWithText("Synthetic performance session").performClick()
            measure("workout_logging") { repeat(3) {
                compose.onNodeWithContentDescription("Complete set 1",useUnmergedTree=true).performScrollTo().performClick()
                compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Mark set 1 incomplete",useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithContentDescription("Mark set 1 incomplete",useUnmergedTree=true).performScrollTo().performClick()
                compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Complete set 1",useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty() }
            } }
            if(stage=="verification") {
                shell("settings put secure show_ime_with_hard_keyboard 1")
                shell("settings put secure stylus_handwriting_enabled 0")
                val repsField=compose.onNode(hasSetTextAction() and hasText("Reps"))
                repsField.performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus) { it() }
                repsField.assertIsFocused()
                scenario?.onActivity {
                    (it.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                        .showSoftInput(it.currentFocus ?: it.window.decorView, 0)
                }
                var keyboardBottom=0
                var windowHeight=0
                try { compose.waitUntil(5_000) {
                    scenario?.onActivity {
                        windowHeight=it.window.decorView.height
                        keyboardBottom=androidx.core.view.ViewCompat.getRootWindowInsets(it.window.decorView)
                            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())?.bottom?:0
                    }
                    keyboardBottom>0
                } } catch(failure:Throwable) {
                    var diagnostic=""
                    scenario?.onActivity {
                        val manager=it.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                        diagnostic="windowFocus=${it.hasWindowFocus()} currentFocus=${it.currentFocus?.javaClass?.simpleName} activeEditor=${manager.isActive} acceptingText=${manager.isAcceptingText} softInputMode=${it.window.attributes.softInputMode} imeBottom=$keyboardBottom windowHeight=$windowHeight"
                    }
                    File(dir,"keyboard-diagnostic.txt").writeText(diagnostic)
                    val image=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                    File(dir,"keyboard-diagnostic.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
                    throw AssertionError(diagnostic,failure)
                }
                repsField.performScrollTo()
                org.junit.Assert.assertTrue("Focused reps must remain above the keyboard",
                    repsField.fetchSemanticsNode().boundsInRoot.bottom <= windowHeight-keyboardBottom+2)
                repsField.performImeAction()
                compose.waitUntil(5_000) { imeBottom()==0 }
                org.junit.Assert.assertEquals(74551,scope.workout.getActiveSessionSnapshot()!!.exercises.single().sets.single().weightGrams)
            }
            capture("dark-active-workout")
            scenario?.onActivity { it.onBackPressedDispatcher.onBackPressed() };compose.waitForIdle()
            // Configuration-change timing is an explicit isolated diagnostic, not a shared-suite workload.
            if(stage!="verification") measure("theme_switch") { for(mode in listOf("no","yes","no","yes")) { shell("cmd uimode night $mode");compose.waitForIdle() } }
            if(stage=="after") {
                fun back() { scenario?.onActivity { it.onBackPressedDispatcher.onBackPressed() };compose.waitForIdle() }
                for((appearance,mode) in listOf("dark" to "yes","light" to "no")) {
                    shell("cmd uimode night $mode");compose.waitForIdle()
                    for(label in listOf("Today","Health","Training","Trends")) {
                        compose.onNodeWithContentDescription(label).performClick();capture("$appearance-${label.lowercase()}")
                    }
                    compose.onNodeWithContentDescription("Health").performClick()
                    for(label in listOf("Steps","Hydration","Weight","Sleep")) {
                        compose.onNodeWithText(label).performScrollTo().performClick();capture("$appearance-${label.lowercase()}");back()
                    }
                    compose.onNodeWithContentDescription("Profile and settings").performScrollTo().performClick()
                    compose.waitUntil(5_000) { compose.onAllNodesWithText("Data sources").fetchSemanticsNodes().isNotEmpty() }
                    capture("$appearance-profile")
                    compose.onNodeWithText("Data sources").performScrollTo().performClick();capture("$appearance-data-sources");back();back()
                    compose.onNodeWithContentDescription("Training").performClick()
                    compose.onNodeWithText("Synthetic performance session").performScrollTo().performClick()
                    compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Complete set 1").fetchSemanticsNodes().isNotEmpty() }
                    capture("$appearance-active-workout")
                    shell("settings put secure show_ime_with_hard_keyboard 1")
                shell("settings put secure stylus_handwriting_enabled 0")
                    compose.onNode(hasSetTextAction() and hasText("Reps")).performScrollTo()
                        .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus) { it() }
                    scenario?.onActivity {
                        (it.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                            .showSoftInput(it.currentFocus ?: it.window.decorView, 0)
                    }
                    compose.waitUntil(5_000) { imeBottom()>0 }
                    capture("$appearance-workout-keyboard")
                    compose.onNode(hasSetTextAction() and hasText("Reps")).performImeAction()
                    compose.waitUntil(5_000) { imeBottom()==0 }
                    back()
                    compose.onNodeWithContentDescription("Workout history").performClick();capture("$appearance-workout-history");back()
                    compose.onNodeWithText("Create routine").performScrollTo().performClick()
                    compose.waitUntil(5_000) { compose.onAllNodesWithText("Save routine").fetchSemanticsNodes().isNotEmpty() }
                    capture("$appearance-routine-editor");back()
                    compose.onNodeWithContentDescription("Today").performClick()
                    for(scale in listOf("1.3","2.0")) {
                        shell("settings put system font_scale $scale");android.os.SystemClock.sleep(300);capture("$appearance-today-font-$scale")
                    }
                    shell("settings put system font_scale 1.0");compose.waitForIdle()
                }
            }
        } finally {
            if(originalHandwritingSetting in listOf("0","1")) shell("settings put secure stylus_handwriting_enabled $originalHandwritingSetting")
            else shell("settings delete secure stylus_handwriting_enabled")
            if(originalKeyboardSetting in listOf("0","1")) shell("settings put secure show_ime_with_hard_keyboard $originalKeyboardSetting")
            else shell("settings delete secure show_ime_with_hard_keyboard")
            scenario?.close();MainActivity.authRepositoryForTest=null;MainActivity.defaultGuestModeForTest=null
            val captured=coordinator.currentScope();coordinator.signOut();kotlinx.coroutines.withTimeout(15_000) { captured?.lease?.closed?.await() }
            context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(user)}.db")
            if(stage!="verification") { shell("cmd uimode night yes");shell("settings put system font_scale 1.0") }
        }
    }
}
