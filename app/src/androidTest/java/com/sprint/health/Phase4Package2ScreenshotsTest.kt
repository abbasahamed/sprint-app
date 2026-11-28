package com.sprint.health

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sprint.health.data.account.AccountProfileRepository
import com.sprint.health.data.auth.AuthSession
import com.sprint.health.data.auth.FitnessGoalIds
import com.sprint.health.data.auth.OnboardingDraft
import com.sprint.health.data.auth.UserProfile
import com.sprint.health.data.workout.*
import com.sprint.health.feature.auth.AuthViewModel
import com.sprint.health.feature.onboarding.*
import com.sprint.health.feature.profile.ProfileScreen
import com.sprint.health.feature.today.TodayDataProviderImpl
import com.sprint.health.feature.today.TodayScreen
import com.sprint.health.feature.today.TodayUiState
import com.sprint.health.feature.training.TrainingScreen
import com.sprint.health.feature.training.TrainingViewModel
import com.sprint.health.ui.components.SprintPrimaryButton
import com.sprint.health.ui.components.SprintTextAction
import com.sprint.health.ui.theme.BarlowCondensedFontFamily
import com.sprint.health.ui.theme.SprintTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class Phase4Package2ScreenshotsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        uiAutomation.executeShellCommand("mkdir -p /sdcard/Download/phase-4-package-2").close()
        uiAutomation.executeShellCommand("cmd uimode night yes").close()
        uiAutomation.executeShellCommand("settings put system font_scale 1.0").close()
        Thread.sleep(500)
    }

    @After
    fun tearDown() {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        uiAutomation.executeShellCommand("cmd uimode night yes").close()
        uiAutomation.executeShellCommand("settings put system font_scale 1.0").close()
        Thread.sleep(300)
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(800)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.getExternalFilesDir(null), "phase-4-package-2").apply { mkdirs() }
        val localFile = File(dir, "$name.png")
        FileOutputStream(localFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        try {
            val downloadDir = File("/sdcard/Download/phase-4-package-2").apply { mkdirs() }
            val downloadFile = File(downloadDir, "$name.png")
            FileOutputStream(downloadFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (_: Exception) {}
        Thread.sleep(300)
    }

    @Test
    fun captureAllPhase4Package2Screenshots() {
        var screenState by mutableStateOf("01-personal-details")

        val athleteSession = AuthSession(
            userId = "00000000-0000-0000-0000-000000000001",
            email = "alex.rivera@sprint-health.org",
            accessToken = "mock_access_token_123",
            refreshToken = "mock_refresh_token_123",
            expiresAtEpochSeconds = (System.currentTimeMillis() / 1000) + 3600
        )

        val completedProfile = UserProfile(
            id = "00000000-0000-0000-0000-000000000001",
            displayName = "Alex Rivera",
            dateOfBirth = "1996-08-24",
            heightMm = 1820,
            preferredUnits = "METRIC",
            fitnessGoals = listOf(FitnessGoalIds.BUILD_STRENGTH, FitnessGoalIds.IMPROVE_ENDURANCE),
            weeklyWorkoutTarget = 4,
            onboardingCompleted = true,
            recordVersion = 2
        )

        val profileRepo = AndroidTestInMemoryProfileRepo().apply {
            runBlocking { saveProfile(completedProfile) }
        }

        val today = LocalDate.now()
        val fakeWorkoutRepo = AndroidTestFakeWorkoutRepo().apply {
            completedWorkouts.add(createSession("s1", today))
            completedWorkouts.add(createSession("s2", today.minusDays(1)))
            completedWorkouts.add(createSession("s3", today.minusDays(2)))
        }

        val trainingVm = TrainingViewModel(
            workoutRepository = fakeWorkoutRepo,
            profileRepository = profileRepo
        )

        val todayProvider = TodayDataProviderImpl()
        val demoDate = todayProvider.today
        val todayState = TodayUiState(
            today = demoDate,
            selectedDate = demoDate,
            weekStart = demoDate.minusDays(demoDate.dayOfWeek.value.toLong() - 1),
            measurements = todayProvider.measurements(demoDate),
            weekSteps = (0..6).associate { d ->
                val date = demoDate.minusDays(demoDate.dayOfWeek.value.toLong() - 1).plusDays(d.toLong())
                date to todayProvider.steps(date)
            }
        )

        compose.setContent {
            SprintTheme {
                when (screenState) {
                    "01-personal-details" -> {
                        val state = OnboardingUiState(
                            currentStep = OnboardingStep.PersonalDetails,
                            displayName = "Alex Rivera",
                            birthYear = "1996",
                            birthMonth = "08",
                            birthDay = "24"
                        )
                        OnboardingTestFrame(
                            uiState = state,
                            onBack = {},
                            onSkip = null,
                            buttonLabel = "CONTINUE TO MEASUREMENTS",
                            content = {
                                PersonalDetailsStepContent(
                                    uiState = state,
                                    onDisplayNameChange = {},
                                    onBirthDateChange = { _, _, _ -> }
                                )
                            }
                        )
                    }
                    "02-height-weight-units" -> {
                        val state = OnboardingUiState(
                            currentStep = OnboardingStep.BodyMeasurements,
                            preferredUnits = "METRIC",
                            heightCmInput = "182",
                            weightKgInput = "76.5"
                        )
                        OnboardingTestFrame(
                            uiState = state,
                            onBack = {},
                            onSkip = {},
                            buttonLabel = "CONTINUE TO GOALS",
                            content = {
                                BodyMeasurementsStepContent(
                                    uiState = state,
                                    onUnitsChange = {},
                                    onHeightChange = { _, _, _ -> },
                                    onWeightChange = { _, _ -> }
                                )
                            }
                        )
                    }
                    "03-fitness-goals" -> {
                        val state = OnboardingUiState(
                            currentStep = OnboardingStep.FitnessGoals,
                            selectedGoals = setOf(FitnessGoalIds.BUILD_STRENGTH, FitnessGoalIds.IMPROVE_ENDURANCE)
                        )
                        OnboardingTestFrame(
                            uiState = state,
                            onBack = {},
                            onSkip = null,
                            buttonLabel = "CONTINUE TO TARGETS",
                            content = {
                                FitnessGoalsStepContent(
                                    uiState = state,
                                    onToggleGoal = {}
                                )
                            }
                        )
                    }
                    "04-step-hydration-targets" -> {
                        val state = OnboardingUiState(
                            currentStep = OnboardingStep.Targets,
                            stepTarget = 10_000L,
                            hydrationTargetMl = 2_500,
                            weeklyWorkoutTarget = 4
                        )
                        OnboardingTestFrame(
                            uiState = state,
                            onBack = {},
                            onSkip = null,
                            buttonLabel = "CONTINUE TO DATA SOURCES",
                            content = {
                                TargetsStepContent(
                                    uiState = state,
                                    onStepTargetChange = {},
                                    onHydrationTargetChange = {},
                                    onWorkoutTargetChange = {}
                                )
                            }
                        )
                    }
                    "05-weekly-workout-target" -> {
                        val state = OnboardingUiState(
                            currentStep = OnboardingStep.Targets,
                            stepTarget = 10_000L,
                            hydrationTargetMl = 2_500,
                            weeklyWorkoutTarget = 4
                        )
                        OnboardingTestFrame(
                            uiState = state,
                            onBack = {},
                            onSkip = null,
                            buttonLabel = "CONTINUE TO DATA SOURCES",
                            content = {
                                TargetsStepContent(
                                    uiState = state,
                                    onStepTargetChange = {},
                                    onHydrationTargetChange = {},
                                    onWorkoutTargetChange = {}
                                )
                            }
                        )
                    }
                    "06-optional-health-data-connection" -> {
                        val state = OnboardingUiState(
                            currentStep = OnboardingStep.ActivitySource,
                            selectedSource = "HEALTH_CONNECT"
                        )
                        OnboardingTestFrame(
                            uiState = state,
                            onBack = {},
                            onSkip = {},
                            buttonLabel = "REVIEW SETUP",
                            content = {
                                ActivitySourceStepContent(
                                    uiState = state,
                                    onSelectSource = {}
                                )
                            }
                        )
                    }
                    "07-review-screen" -> {
                        val state = OnboardingUiState(
                            currentStep = OnboardingStep.Review,
                            displayName = "Alex Rivera",
                            birthYear = "1996",
                            birthMonth = "08",
                            birthDay = "24",
                            preferredUnits = "METRIC",
                            heightCmInput = "182",
                            weightKgInput = "76.5",
                            selectedGoals = setOf(FitnessGoalIds.BUILD_STRENGTH, FitnessGoalIds.IMPROVE_ENDURANCE),
                            stepTarget = 10_000L,
                            hydrationTargetMl = 2_500,
                            weeklyWorkoutTarget = 4,
                            selectedSource = "HEALTH_CONNECT"
                        )
                        OnboardingTestFrame(
                            uiState = state,
                            onBack = {},
                            onSkip = null,
                            buttonLabel = "COMPLETE SETUP & START TRAINING",
                            content = {
                                ReviewStepContent(
                                    uiState = state,
                                    onEditStep = {}
                                )
                            }
                        )
                    }
                    "08-completed-personalized-home" -> {
                        TodayScreen(
                            state = todayState,
                            isDevelopment = false,
                            onDate = {},
                            onPreviousWeek = {},
                            onNextWeek = {},
                            onToday = {},
                            onNavigate = {},
                            onSaveGoal = { true },
                            onAddHydration = {},
                            displayName = "Alex"
                        )
                    }
                    "09-editable-profile" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            onUpdateProfile = { _, _ -> }
                        )
                    }
                    "10-training-goal-progress" -> {
                        TrainingScreen(
                            viewModel = trainingVm,
                            onNavigateToExercise = {},
                            onNavigateToRoutine = {},
                            onStartWorkout = {},
                            onProfileClick = {}
                        )
                    }
                    "11-porcelain-light-theme" -> {
                        val state = OnboardingUiState(
                            currentStep = OnboardingStep.Review,
                            displayName = "Alex Rivera",
                            birthYear = "1996",
                            birthMonth = "08",
                            birthDay = "24",
                            preferredUnits = "METRIC",
                            heightCmInput = "182",
                            weightKgInput = "76.5",
                            selectedGoals = setOf(FitnessGoalIds.BUILD_STRENGTH, FitnessGoalIds.IMPROVE_ENDURANCE),
                            stepTarget = 10_000L,
                            hydrationTargetMl = 2_500,
                            weeklyWorkoutTarget = 4,
                            selectedSource = "HEALTH_CONNECT"
                        )
                        OnboardingTestFrame(
                            uiState = state,
                            onBack = {},
                            onSkip = null,
                            buttonLabel = "COMPLETE SETUP & START TRAINING",
                            content = {
                                ReviewStepContent(
                                    uiState = state,
                                    onEditStep = {}
                                )
                            }
                        )
                    }
                    "12-increased-font-scale" -> {
                        val state = OnboardingUiState(
                            currentStep = OnboardingStep.PersonalDetails,
                            displayName = "Alex Rivera",
                            birthYear = "1996",
                            birthMonth = "08",
                            birthDay = "24"
                        )
                        OnboardingTestFrame(
                            uiState = state,
                            onBack = {},
                            onSkip = null,
                            buttonLabel = "CONTINUE TO MEASUREMENTS",
                            content = {
                                PersonalDetailsStepContent(
                                    uiState = state,
                                    onDisplayNameChange = {},
                                    onBirthDateChange = { _, _, _ -> }
                                )
                            }
                        )
                    }
                }
            }
        }

        // 01 - Personal Details
        screenState = "01-personal-details"
        capture("01-personal-details")

        // 02 - Height, Weight & Units
        screenState = "02-height-weight-units"
        capture("02-height-weight-units")

        // 03 - Fitness Goals
        screenState = "03-fitness-goals"
        capture("03-fitness-goals")

        // 04 - Step & Hydration Targets
        screenState = "04-step-hydration-targets"
        capture("04-step-hydration-targets")

        // 05 - Weekly Workout Target
        screenState = "05-weekly-workout-target"
        capture("05-weekly-workout-target")

        // 06 - Optional Health Data Connection
        screenState = "06-optional-health-data-connection"
        capture("06-optional-health-data-connection")

        // 07 - Review Screen
        screenState = "07-review-screen"
        capture("07-review-screen")

        // 08 - Completed Personalized Home
        screenState = "08-completed-personalized-home"
        capture("08-completed-personalized-home")

        // 09 - Editable Profile
        screenState = "09-editable-profile"
        capture("09-editable-profile")

        // 10 - Training Goal Progress
        screenState = "10-training-goal-progress"
        capture("10-training-goal-progress")

        // 11 - Porcelain Light Theme
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night no")
            .close()
        Thread.sleep(600)
        screenState = "11-porcelain-light-theme"
        capture("11-porcelain-light-theme")

        // Reset night mode
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night yes")
            .close()
        Thread.sleep(300)

        // 12 - Increased Font Scale (1.3x)
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale 1.3")
            .close()
        Thread.sleep(600)
        screenState = "12-increased-font-scale"
        capture("12-increased-font-scale")

        // Reset font scale
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale 1.0")
            .close()
        Thread.sleep(300)
    }

    private fun createSession(id: String, date: LocalDate): WorkoutSession {
        return WorkoutSession(
            id = id,
            title = "Training Session",
            status = WorkoutStatus.COMPLETED,
            startTimeEpochMs = System.currentTimeMillis() - 3600_000,
            endTimeEpochMs = System.currentTimeMillis(),
            elapsedSeconds = 3600L,
            localDate = date,
            timeZoneId = ZoneId.systemDefault()
        )
    }
}

@Composable
private fun OnboardingTestFrame(
    uiState: OnboardingUiState,
    onBack: () -> Unit,
    onSkip: (() -> Unit)?,
    buttonLabel: String,
    content: @Composable () -> Unit
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Top Bar with Progress Bar & Step Counter
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.space12)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (uiState.currentStep != OnboardingStep.PersonalDetails) {
                    SprintTextAction(label = "Back", onClick = onBack)
                } else {
                    Spacer(modifier = Modifier.width(48.dp))
                }

                Text(
                    text = "STEP ${uiState.stepNumber} OF ${uiState.totalSteps}",
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 1.sp,
                    color = colors.brandAccent
                )

                if (onSkip != null) {
                    SprintTextAction(label = "Skip", onClick = onSkip)
                } else {
                    Spacer(modifier = Modifier.width(48.dp))
                }
            }

            Spacer(modifier = Modifier.height(spacing.space8))

            // Multi-segment progress indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (i in 1..uiState.totalSteps) {
                    val isActive = i <= uiState.stepNumber
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(SprintTheme.shapes.pill)
                            .background(if (isActive) colors.brandAccent else colors.surfaceElevated)
                    )
                }
            }
        }

        // Step Content Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.space8)
        ) {
            content()
        }

        // Bottom Action Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.space16)
        ) {
            SprintPrimaryButton(
                label = buttonLabel,
                onClick = {},
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private class AndroidTestInMemoryProfileRepo : AccountProfileRepository {
    private val _profile = MutableStateFlow<UserProfile?>(null)
    override val profile: StateFlow<UserProfile?> = _profile.asStateFlow()
    private var draft: OnboardingDraft? = null

    override suspend fun getProfile(): UserProfile? = _profile.value

    override suspend fun saveProfile(profile: UserProfile): Result<Unit> {
        _profile.value = profile
        return Result.success(Unit)
    }

    override suspend fun clearProfile() {
        _profile.value = null
    }

    override fun getDraft(): OnboardingDraft? = draft

    override fun saveDraft(draft: OnboardingDraft) {
        this.draft = draft
    }

    override fun clearDraft() {
        this.draft = null
    }

    private var syncEnabled = false
    private var legacyAdopted = false

    override fun isSyncEnabled(): Boolean = syncEnabled

    override fun setSyncEnabled(enabled: Boolean) {
        syncEnabled = enabled
    }

    override fun isLegacyDataAdopted(): Boolean = legacyAdopted

    override fun setLegacyDataAdopted(adopted: Boolean) {
        legacyAdopted = adopted
    }
}

private class AndroidTestFakeWorkoutRepo : WorkoutRepository {
    val completedWorkouts = mutableListOf<WorkoutSession>()

    override fun getCompletedWorkouts(): Flow<List<WorkoutSession>> = flowOf(completedWorkouts)
    override fun getActiveSession(): Flow<WorkoutSession?> = flowOf(null)
    override suspend fun getActiveSessionSnapshot(): WorkoutSession? = null
    override suspend fun startEmptySession(title: String, date: LocalDate, timeZoneId: ZoneId): WorkoutSession = error("Unused")
    override suspend fun startFromRoutine(routine: com.sprint.health.feature.training.WorkoutRoutine, date: LocalDate, timeZoneId: ZoneId): WorkoutSession = error("Unused")
    override suspend fun startFromCustomRoutine(routine: CustomWorkoutRoutine, date: LocalDate, timeZoneId: ZoneId): WorkoutSession = error("Unused")
    override suspend fun addExerciseToSession(sessionId: String, exerciseCatalogId: String, name: String, measurementType: WorkoutMeasurementType): WorkoutExercise = error("Unused")
    override suspend fun removeExerciseFromSession(exerciseId: String) {}
    override suspend fun reorderExercises(sessionId: String, orderedExerciseIds: List<String>) {}
    override suspend fun addSetToExercise(exerciseId: String, category: WorkoutSetCategory, weightGrams: Int?, reps: Int?, durationSeconds: Int?): WorkoutSet = error("Unused")
    override suspend fun updateSet(set: WorkoutSet) {}
    override suspend fun removeSet(setId: String) {}
    override suspend fun toggleSetCompletion(setId: String, completed: Boolean) {}
    override suspend fun updateSessionStatus(sessionId: String, status: WorkoutStatus, elapsedSeconds: Long) {}
    override suspend fun updateSessionTitle(sessionId: String, title: String) {}
    override suspend fun updateSessionNotes(sessionId: String, notes: String?) {}
    override suspend fun finishSession(sessionId: String, elapsedSeconds: Long, endEpochMs: Long): Result<WorkoutSession> = error("Unused")
    override suspend fun discardSession(sessionId: String) {}
    override suspend fun deleteCompletedWorkout(sessionId: String) {}
    override suspend fun updateCompletedWorkout(session: WorkoutSession, exercises: List<WorkoutExercise>) {}
    override suspend fun updateHistoricalSet(sessionId: String, setId: String, weightGrams: Int?, reps: Int?, durationSeconds: Int?, distanceMeters: Int?): Result<WorkoutSet> = error("Unused")
    override suspend fun deleteHistoricalSet(sessionId: String, setId: String): Result<Unit> = Result.success(Unit)
    override fun getCompletedWorkoutById(id: String): Flow<WorkoutSession?> = flowOf(null)
    override suspend fun getCompletedWorkoutSnapshot(id: String): WorkoutSession? = null
    override suspend fun getPreviousPerformance(exerciseCatalogId: String): List<PreviousSetPerformance> = emptyList()
    override suspend fun getExerciseProgression(exerciseCatalogId: String, exerciseName: String): ExerciseProgression =
        ExerciseProgression(exerciseCatalogId, exerciseName, null, null, null, 0, emptyList())
    override suspend fun getWorkoutMetricsForPeriod(startDate: LocalDate, endDate: LocalDate): WorkoutPeriodMetrics =
        WorkoutPeriodMetrics(0, 0L, 0, 0.0)
}
