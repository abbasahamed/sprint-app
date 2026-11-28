package com.sprint.health

import com.sprint.health.data.auth.AuthSession
import com.sprint.health.data.auth.FitnessGoalIds
import com.sprint.health.data.auth.InMemorySessionStore
import com.sprint.health.data.auth.OnboardingDraft
import com.sprint.health.data.auth.UserProfile
import com.sprint.health.feature.auth.AuthViewModel
import com.sprint.health.feature.onboarding.OnboardingStep
import com.sprint.health.feature.onboarding.OnboardingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private lateinit var fakeService: FakeSupabaseAuthService
    private lateinit var fakeSessionStore: InMemorySessionStore
    private lateinit var fakeCoordinator: FakeAccountScopeCoordinator
    private lateinit var authRepository: com.sprint.health.data.auth.AuthRepository
    private lateinit var authViewModel: AuthViewModel
    private lateinit var profileRepo: InMemoryAccountProfileRepository

    private val testSession = AuthSession(
        userId = "athlete_test_id",
        email = "athlete@sprint.org",
        accessToken = "valid_tok",
        refreshToken = "valid_ref",
        expiresAtEpochSeconds = System.currentTimeMillis() / 1000 + 3600
    )

    private val initialProfile = UserProfile(
        id = "athlete_test_id",
        displayName = "Athlete Init",
        onboardingCompleted = false,
        recordVersion = 1
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeService = FakeSupabaseAuthService().apply { isConfigured = true }
        fakeSessionStore = InMemorySessionStore().apply { saveSession(testSession) }
        profileRepo = InMemoryAccountProfileRepository()
        fakeCoordinator = FakeAccountScopeCoordinator(profileRepo).apply { switchToAccount("athlete_test_id") }
        fakeService.profiles["athlete_test_id"] = initialProfile

        authRepository = com.sprint.health.data.auth.AuthRepository(
            service = fakeService,
            sessionStore = fakeSessionStore,
            accountScopeCoordinator = fakeCoordinator,
            scope = testScope,
            accountDispatcher = testDispatcher
        )
        authViewModel = AuthViewModel(authRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): OnboardingViewModel {
        return OnboardingViewModel(
            session = testSession,
            initialProfile = initialProfile,
            authViewModel = authViewModel,
            profileRepository = profileRepo
        )
    }

    @Test
    fun defaultState_startsAtStep1WithSensibleDefaults() {
        val vm = createViewModel()
        val state = vm.uiState.value

        assertEquals(OnboardingStep.PersonalDetails, state.currentStep)
        assertEquals(1, state.stepNumber)
        assertEquals("Athlete Init", state.displayName)
        assertEquals("METRIC", state.preferredUnits)
        assertEquals(setOf(FitnessGoalIds.STAY_ACTIVE), state.selectedGoals)
        assertEquals(10_000L, state.stepTarget)
        assertEquals(2_500, state.hydrationTargetMl)
        assertEquals(3, state.weeklyWorkoutTarget)
        assertEquals("LATER", state.selectedSource)
    }

    @Test
    fun restoredFromDraft_populatesAllFields() {
        val draft = OnboardingDraft(
            step = 3,
            displayName = "Restored Athlete",
            dateOfBirth = "1994-08-20",
            heightMm = 1820,
            weightGrams = 78000,
            preferredUnits = "METRIC",
            fitnessGoals = listOf(FitnessGoalIds.BUILD_STRENGTH, FitnessGoalIds.IMPROVE_ENDURANCE),
            stepGoal = 12000L,
            hydrationGoalMl = 3000,
            weeklyWorkoutTarget = 4,
            activitySource = "HEALTH_CONNECT"
        )
        profileRepo.saveDraft(draft)

        val vm = createViewModel()
        val state = vm.uiState.value

        assertEquals(OnboardingStep.FitnessGoals, state.currentStep)
        assertEquals("Restored Athlete", state.displayName)
        assertEquals("1994", state.birthYear)
        assertEquals("8", state.birthMonth)
        assertEquals("20", state.birthDay)
        assertEquals("182.0", state.heightCmInput)
        assertEquals("78.0", state.weightKgInput)
        assertEquals(setOf(FitnessGoalIds.BUILD_STRENGTH, FitnessGoalIds.IMPROVE_ENDURANCE), state.selectedGoals)
        assertEquals(12000L, state.stepTarget)
        assertEquals(3000, state.hydrationTargetMl)
        assertEquals(4, state.weeklyWorkoutTarget)
        assertEquals("HEALTH_CONNECT", state.selectedSource)
    }

    @Test
    fun step1_displayNameValidation() {
        val vm = createViewModel()
        vm.updateDisplayName("   ")
        assertFalse(vm.validatePersonalDetails())
        assertNotNull(vm.uiState.value.errorMessage)

        vm.updateDisplayName("Champion Athlete")
        assertTrue(vm.validatePersonalDetails())
    }

    @Test
    fun step1_birthDateValidation() {
        val vm = createViewModel()
        vm.updateDisplayName("Valid Name")

        // Future birth date
        val futureYear = (LocalDate.now().year + 1).toString()
        vm.updateBirthDate(futureYear, "01", "01")
        assertFalse(vm.validatePersonalDetails())
        assertTrue(vm.uiState.value.birthDateError?.contains("future") == true)

        // Age < 13
        val youngYear = (LocalDate.now().year - 10).toString()
        vm.updateBirthDate(youngYear, "05", "10")
        assertFalse(vm.validatePersonalDetails())
        assertTrue(vm.uiState.value.birthDateError?.contains("13 years") == true)

        // Valid birth date
        vm.updateBirthDate("1995", "06", "15")
        assertTrue(vm.validatePersonalDetails())
        assertNull(vm.uiState.value.birthDateError)
        assertEquals(LocalDate.of(1995, 6, 15), vm.uiState.value.calculatedDateOfBirth)
        assertTrue((vm.uiState.value.calculatedAge ?: 0) >= 13)
    }

    @Test
    fun step2_metricAndImperialCalculations() {
        val vm = createViewModel()

        // Metric: 180.5 cm -> 1805 mm; 75.2 kg -> 75200 grams
        vm.updatePreferredUnits("METRIC")
        vm.updateHeight(cm = "180.5")
        vm.updateWeight(kg = "75.2")
        assertEquals(1805, vm.uiState.value.canonicalHeightMm)
        assertEquals(75200, vm.uiState.value.canonicalWeightGrams)
        assertTrue(vm.validateBodyMeasurements())

        // Imperial: 6 ft 0 in -> ~1829 mm; 165.3 lbs -> ~74979 grams
        vm.updatePreferredUnits("IMPERIAL")
        vm.updateHeight(ft = "6", inches = "0")
        vm.updateWeight(lbs = "165.3")
        assertEquals(1829, vm.uiState.value.canonicalHeightMm)
        val grams = vm.uiState.value.canonicalWeightGrams ?: 0
        assertTrue(grams in 74000..76000)
        assertTrue(vm.validateBodyMeasurements())
    }

    @Test
    fun step2_outOfBoundsRejected() {
        val vm = createViewModel()
        vm.updatePreferredUnits("METRIC")

        // Height < 50 cm
        vm.updateHeight(cm = "30")
        assertFalse(vm.validateBodyMeasurements())
        assertTrue(vm.uiState.value.measurementError?.contains("50 cm") == true)

        // Height > 300 cm
        vm.updateHeight(cm = "310")
        assertFalse(vm.validateBodyMeasurements())

        // Weight < 20 kg
        vm.updateHeight(cm = "175")
        vm.updateWeight(kg = "15")
        assertFalse(vm.validateBodyMeasurements())
        assertTrue(vm.uiState.value.measurementError?.contains("20 kg") == true)

        // Weight > 350 kg
        vm.updateWeight(kg = "380")
        assertFalse(vm.validateBodyMeasurements())
    }

    @Test
    fun step3_fitnessGoalsToggle_maintainsAtLeastOneGoal() {
        val vm = createViewModel()
        assertEquals(setOf(FitnessGoalIds.STAY_ACTIVE), vm.uiState.value.selectedGoals)

        // Add BUILD_STRENGTH
        vm.toggleGoal(FitnessGoalIds.BUILD_STRENGTH)
        assertTrue(vm.uiState.value.selectedGoals.contains(FitnessGoalIds.BUILD_STRENGTH))
        assertTrue(vm.uiState.value.selectedGoals.contains(FitnessGoalIds.STAY_ACTIVE))

        // Remove STAY_ACTIVE -> now only BUILD_STRENGTH
        vm.toggleGoal(FitnessGoalIds.STAY_ACTIVE)
        assertEquals(setOf(FitnessGoalIds.BUILD_STRENGTH), vm.uiState.value.selectedGoals)

        // Attempting to remove last remaining goal should not clear it
        vm.toggleGoal(FitnessGoalIds.BUILD_STRENGTH)
        assertEquals(setOf(FitnessGoalIds.BUILD_STRENGTH), vm.uiState.value.selectedGoals)
    }

    @Test
    fun step4_targetClamping() {
        val vm = createViewModel()

        // Step target clamping: 1k to 100k
        vm.updateStepTarget(200L)
        assertEquals(1000L, vm.uiState.value.stepTarget)
        vm.updateStepTarget(150_000L)
        assertEquals(100_000L, vm.uiState.value.stepTarget)
        vm.updateStepTarget(15_000L)
        assertEquals(15_000L, vm.uiState.value.stepTarget)

        // Hydration target clamping: 500 to 10,000
        vm.updateHydrationTarget(100)
        assertEquals(500, vm.uiState.value.hydrationTargetMl)
        vm.updateHydrationTarget(20_000)
        assertEquals(10_000, vm.uiState.value.hydrationTargetMl)
        vm.updateHydrationTarget(3_200)
        assertEquals(3_200, vm.uiState.value.hydrationTargetMl)

        // Workout target clamping: 0 to 14
        vm.updateWeeklyWorkoutTarget(-2)
        assertEquals(0, vm.uiState.value.weeklyWorkoutTarget)
        vm.updateWeeklyWorkoutTarget(25)
        assertEquals(14, vm.uiState.value.weeklyWorkoutTarget)
        vm.updateWeeklyWorkoutTarget(5)
        assertEquals(5, vm.uiState.value.weeklyWorkoutTarget)
    }

    @Test
    fun stepNavigation_advancesAndPersistsDraft() {
        val vm = createViewModel()
        vm.updateDisplayName("Sprint Athlete")

        assertTrue(vm.nextStep())
        assertEquals(OnboardingStep.BodyMeasurements, vm.uiState.value.currentStep)
        assertNotNull(profileRepo.getDraft())
        assertEquals(2, profileRepo.getDraft()?.step)

        // Skip body measurements -> goes to FitnessGoals
        vm.skipStep()
        assertEquals(OnboardingStep.FitnessGoals, vm.uiState.value.currentStep)
        assertEquals(3, profileRepo.getDraft()?.step)

        // Next to Targets
        assertTrue(vm.nextStep())
        assertEquals(OnboardingStep.Targets, vm.uiState.value.currentStep)

        // Next to ActivitySource
        assertTrue(vm.nextStep())
        assertEquals(OnboardingStep.ActivitySource, vm.uiState.value.currentStep)

        // Select HEALTH_CONNECT
        vm.selectActivitySource("HEALTH_CONNECT")
        assertEquals("HEALTH_CONNECT", vm.uiState.value.selectedSource)

        // Next to Review
        assertTrue(vm.nextStep())
        assertEquals(OnboardingStep.Review, vm.uiState.value.currentStep)

        // Go back
        assertTrue(vm.previousStep())
        assertEquals(OnboardingStep.ActivitySource, vm.uiState.value.currentStep)
    }

    @Test
    fun completeSetup_persistsProfileAndClearsDraft() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.updateDisplayName("Finisher Athlete")
        vm.updatePreferredUnits("METRIC")
        vm.updateHeight(cm = "178")
        vm.updateWeight(kg = "72.5")
        vm.updateStepTarget(12_000L)
        vm.updateHydrationTarget(2_800)
        vm.updateWeeklyWorkoutTarget(4)
        vm.goToStep(OnboardingStep.Review)

        var completed = false
        vm.completeSetup {
            completed = true
        }

        testScheduler.advanceUntilIdle()

        assertTrue(completed)
        assertFalse(vm.uiState.value.isSaving)
        assertNull(profileRepo.getDraft())

        val savedProfile = profileRepo.getProfile()
        assertNotNull(savedProfile)
        assertEquals("Finisher Athlete", savedProfile?.displayName)
        assertEquals(1780, savedProfile?.heightMm)
        assertEquals(4, savedProfile?.weeklyWorkoutTarget)
        assertTrue(savedProfile?.onboardingCompleted == true)
    }
}
