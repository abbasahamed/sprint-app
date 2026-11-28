package com.sprint.health

import android.content.ActivityNotFoundException
import android.content.Intent
import com.sprint.health.data.health.ownership.*
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.navigation3.ui.NavDisplay
import com.sprint.health.data.health.AndroidStepGateway
import com.sprint.health.data.health.HealthConnectStepsRepository
import com.sprint.health.data.health.StepAccess
import com.sprint.health.data.health.*
import com.sprint.health.data.health.StepGateway
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.repository.BodyWeightRepository
import com.sprint.health.data.repository.HydrationRepository
import com.sprint.health.data.repository.RoomBodyWeightRepository
import com.sprint.health.data.repository.RoomHydrationRepository
import com.sprint.health.data.repository.RoomStepGoalRepository
import com.sprint.health.data.repository.StepGoalRepository
import com.sprint.health.data.repository.WeightUnitPreferenceRepository
import com.sprint.health.data.repository.SharedPreferencesWeightUnitRepository
import com.sprint.health.data.workout.RoomRoutineRepository
import com.sprint.health.data.workout.RoomWorkoutRepository
import com.sprint.health.data.workout.RoutineRepository
import com.sprint.health.data.workout.WorkoutRepository
import com.sprint.health.feature.health.HealthConnectionStatus
import com.sprint.health.feature.health.DataSourcesScreen
import com.sprint.health.feature.health.LocalRecordingStatus
import com.sprint.health.feature.health.HealthScreen
import com.sprint.health.feature.health.details.*
import com.sprint.health.feature.steps.StepsScreen
import com.sprint.health.feature.steps.StepsViewModel
import com.sprint.health.feature.today.ConnectedTodayDataProvider
import com.sprint.health.feature.today.TodayDataProvider
import com.sprint.health.feature.today.TodayScreen
import com.sprint.health.feature.today.TodayViewModel
import com.sprint.health.feature.training.*
import com.sprint.health.feature.trends.TrendsScreen
import com.sprint.health.feature.trends.TrendsViewModel
import com.sprint.health.ui.components.SprintDestination
import com.sprint.health.ui.components.SprintFluidNavigationBar
import com.sprint.health.ui.components.SprintSecondaryButton
import com.sprint.health.ui.components.SprintTextAction
import com.sprint.health.ui.theme.SprintTheme
import androidx.lifecycle.lifecycleScope
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.adoption.LegacyDataAdoptionManager
import com.sprint.health.data.adoption.LegacyDataSummary
import com.sprint.health.data.auth.*
import com.sprint.health.data.privacy.AccountDeletionManager
import com.sprint.health.feature.profile.containAccountOperation
import com.sprint.health.feature.profile.runSyncOperation
import com.sprint.health.data.privacy.DataExportManager
import com.sprint.health.data.sync.*
import com.sprint.health.feature.auth.*
import com.sprint.health.feature.onboarding.*
import com.sprint.health.feature.profile.ProfileScreen
import androidx.core.content.FileProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

enum class SprintRoute : NavKey {
    Home, Health, Training, Trends, Steps, Sleep, Profile, DataSources, ExerciseDetail, RoutineDetail, WorkoutSession,
    DistanceDetail, ActiveEnergyDetail, ActiveTimeDetail, ActiveDaysDetail, SleepDetail, HydrationDetail, WeightDetail,
    WorkoutHistory, WorkoutDetail, CreateRoutine,
    Welcome, Register, Login, CheckEmail, ForgotPassword, ResetPassword, OnboardingBoundary;

    companion object {
        val Today: SprintRoute get() = Home
    }
}

fun SprintRoute.isAuthRoute(): Boolean = this in listOf(
    SprintRoute.Welcome,
    SprintRoute.Register,
    SprintRoute.Login,
    SprintRoute.CheckEmail,
    SprintRoute.ForgotPassword,
    SprintRoute.ResetPassword,
    SprintRoute.OnboardingBoundary
)

internal fun sprintRouteOf(name: String): SprintRoute = when (name) {
    "Welcome" -> SprintRoute.Welcome
    "Register" -> SprintRoute.Register
    "Login" -> SprintRoute.Login
    "CheckEmail" -> SprintRoute.CheckEmail
    "ForgotPassword" -> SprintRoute.ForgotPassword
    "ResetPassword" -> SprintRoute.ResetPassword
    "OnboardingBoundary" -> SprintRoute.OnboardingBoundary
    "Home", "Today" -> SprintRoute.Home
    "Health" -> SprintRoute.Health
    "Training" -> SprintRoute.Training
    "Trends" -> SprintRoute.Trends
    "Steps", "Activity" -> SprintRoute.Steps
    "Sleep", "SleepDetail" -> SprintRoute.SleepDetail
    "Profile" -> SprintRoute.Profile
    "DataSources" -> SprintRoute.DataSources
    "ExerciseDetail" -> SprintRoute.ExerciseDetail
    "RoutineDetail" -> SprintRoute.RoutineDetail
    "WorkoutSession" -> SprintRoute.WorkoutSession
    "Distance", "DistanceDetail" -> SprintRoute.DistanceDetail
    "ActiveEnergy", "ActiveEnergyDetail" -> SprintRoute.ActiveEnergyDetail
    "ActiveTime", "ActiveTimeDetail" -> SprintRoute.ActiveTimeDetail
    "ActiveDays", "ActiveDaysDetail" -> SprintRoute.ActiveDaysDetail
    "Hydration", "HydrationDetail" -> SprintRoute.HydrationDetail
    "Weight", "WeightDetail" -> SprintRoute.WeightDetail
    "WorkoutHistory" -> SprintRoute.WorkoutHistory
    "WorkoutDetail" -> SprintRoute.WorkoutDetail
    "CreateRoutine" -> SprintRoute.CreateRoutine
    else -> SprintRoute.Home
}

internal fun navigateStack(stack: List<String>, route: SprintRoute): List<String> =
    if (stack.lastOrNull() == route.name) stack
    else if (route.ordinal <= SprintRoute.Trends.ordinal) stack.filterNot { it == route.name } + route.name
    else stack + route.name

open class MainActivity : ComponentActivity() {
    private val protectedModels by viewModels<ProtectedScreenModels>()
    private fun <T : ViewModel> protectedModel(clazz: Class<T>, factory: ViewModelProvider.Factory): T =
        protectedModels.model(clazz, factory)
    protected open fun demoProvider(): TodayDataProvider? = null
    protected open fun isDemoOrTestMode(): Boolean =
        demoProvider() != null || isRunningUnderInstrumentation()

    private fun isRunningUnderInstrumentation(): Boolean =
        runCatching {
            val clazz = Class.forName("androidx.test.platform.app.InstrumentationRegistry")
            clazz.getMethod("getInstrumentation").invoke(null) != null
        }.getOrDefault(false)
    protected open fun stepGateway(): StepGateway = AndroidStepGateway(applicationContext)
    protected open fun healthMeasurementGateway(): HealthMeasurementGateway =
        (stepGateway() as? HealthMeasurementGateway) ?: AndroidStepGateway(applicationContext)

    protected open fun createSupabaseSyncService(): SupabaseSyncService =
        RealSupabaseSyncService(BackendConfiguration.load())

    var syncServiceForTest: SupabaseSyncService? = null
    private val accountRuntime by lazy { com.sprint.health.data.account.AccountRuntime.get(applicationContext) }
    protected open fun usesTestAccountCoordinator(): Boolean = false
    private val hasTestAccountDependencies by lazy {
        BuildConfig.DEBUG && (usesTestAccountCoordinator() || authRepositoryForTest != null || syncServiceForTest != null)
    }
    val syncService by lazy {
        if (hasTestAccountDependencies) syncServiceForTest ?: createSupabaseSyncService()
        else accountRuntime.syncService
    }

    protected open fun createAccountCoordinator(): AccountScopeCoordinator =
        AccountScopeCoordinator(applicationContext, syncService)

    protected open fun createSessionStore(): SessionStore =
        BackendConfiguration.sessionStore(applicationContext)

    protected open fun createSupabaseAuthService(): SupabaseAuthService =
        RealSupabaseAuthService(BackendConfiguration.load())

    protected open fun createGoogleSignInHelper(): GoogleSignInHelper =
        GoogleSignInHelper()

    protected open fun createAuthRepository(
        service: SupabaseAuthService,
        store: SessionStore,
        coordinator: AccountScopeCoordinator
    ): AuthRepository = AuthRepository(service, store, coordinator)

    private class AccountCoordinatorModel(val coordinator: AccountScopeCoordinator) : ViewModel() {
        override fun onCleared() { coordinator.signOut() }
    }
    val accountCoordinator get() = if (!hasTestAccountDependencies) accountRuntime.authRepository.accountScopeCoordinator
    else authRepositoryForTest?.accountScopeCoordinator ?: ViewModelProvider(this, object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AccountCoordinatorModel(createAccountCoordinator()) as T
    })[AccountCoordinatorModel::class.java].coordinator
    val sessionStore by lazy { createSessionStore() }
    val supabaseService by lazy { createSupabaseAuthService() }
    private val initialAuthRepository by lazy {
        if (!hasTestAccountDependencies) accountRuntime.authRepository
        else authRepositoryForTest ?: createAuthRepository(supabaseService, sessionStore, accountCoordinator)
    }
    val authRepository get() = authViewModel.authRepository
    val googleSignInHelper by lazy {
        (if (BuildConfig.DEBUG) googleSignInHelperForTest else null) ?: createGoogleSignInHelper()
    }

    val authViewModel by viewModels<AuthViewModel> {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AuthViewModel(initialAuthRepository, ownsRepository = hasTestAccountDependencies) as T
        }
    }

    private fun guestOnly() { check(authViewModel.isGuestMode.value && accountCoordinator.currentScope() == null) }
    private val database by lazy { SprintDatabase.getInstance(applicationContext) }
    protected open fun stepGoalRepository(): StepGoalRepository =
        protectedModels.account?.stepGoal ?: run { guestOnly(); RoomStepGoalRepository(database.stepGoalDao()) }
    protected open fun hydrationRepository(): HydrationRepository =
        protectedModels.account?.hydration ?: run { guestOnly(); RoomHydrationRepository(database.hydrationEntryDao(), database.hydrationGoalDao()) }
    protected open fun bodyWeightRepository(): BodyWeightRepository =
        protectedModels.account?.bodyWeight ?: run { guestOnly(); RoomBodyWeightRepository(database.bodyWeightEntryDao()) }
    protected open fun weightUnitPreferenceRepository(): WeightUnitPreferenceRepository =
        SharedPreferencesWeightUnitRepository(applicationContext, protectedModels.account?.userId)
    protected open fun workoutRepository(): WorkoutRepository =
        protectedModels.account?.workout ?: run { guestOnly(); RoomWorkoutRepository(database) }
    protected open fun routineRepository(): RoutineRepository =
        protectedModels.account?.routine ?: run { guestOnly(); RoomRoutineRepository(database) }
    protected open fun profileRepository(): com.sprint.health.data.account.AccountProfileRepository? =
        protectedModels.account?.profile

    private fun guestAuthorization(): () -> Unit {
        val guest = authViewModel.isGuestMode
        val coordinator = accountCoordinator
        return { check(guest.value && coordinator.lifecycle.value is com.sprint.health.data.account.AccountLifecycle.SignedOut) }
    }

    private val connected: ConnectedActivityModel get() = protectedModel(ConnectedActivityModel::class.java,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ConnectedActivityModel(
                    gateway = stepGateway(),
                    healthGateway = healthMeasurementGateway(),
                    localGateway = PlayServicesRecordingGateway(applicationContext),
                    database = (protectedModels.account?.database ?: run { guestOnly(); database }),
                    registry = accountCoordinator.healthOwnership,
                    guestAuthorization = guestAuthorization(),
                    preferences = RecordingPreferences(applicationContext, protectedModels.account?.userId),
                    accountLease = protectedModels.account?.lease,
                    appContext = applicationContext
                ) as T
        }
    )
    private val permissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        onStepPermissionResult(AndroidStepGateway.ReadStepsPermission in granted)
    }
    private val activityPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val target=protectedModels.pendingRecordingPermission;protectedModels.pendingRecordingPermission=null
        val stopOnly=protectedModels.pendingRecordingStopOnly;protectedModels.pendingRecordingStopOnly=false
        val expected=protectedModels.pendingRecordingGeneration;protectedModels.pendingRecordingGeneration=-1L
        if(target?.isAuthorizedAccount()==true && target.ownership.registry.binding(DeviceHealthProvider.PhoneRecording).generation==expected) {
            target.repository.recordingPermissionResult(granted)
            if(granted) { if(stopOnly) target.retryStop(false) else target.repository.phone.start() }
        }
    }
    internal val today: TodayViewModel get() = protectedModel(TodayViewModel::class.java,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                TodayViewModel(
                    provider = checkNotNull(protectedModels.provider),
                    stepGoalRepository = stepGoalRepository(),
                    hydrationRepository = hydrationRepository(),
                    bodyWeightRepository = bodyWeightRepository(),
                    weightUnitPreferenceRepository = weightUnitPreferenceRepository()
                ) as T
        }
    )
    private val steps: StepsViewModel get() = protectedModel(StepsViewModel::class.java,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                StepsViewModel(
                    provider = checkNotNull(protectedModels.provider),
                    stepGoalRepository = stepGoalRepository()
                ) as T
        }
    )
    internal val training: TrainingViewModel get() = protectedModel(TrainingViewModel::class.java,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                TrainingViewModel(
                    workoutRepository = workoutRepository(),
                    routineRepository = routineRepository(),
                    weightUnitPreferenceRepository = weightUnitPreferenceRepository(),
                    profileRepository = profileRepository()
                ) as T
        }
    )
    private val workoutHistory: WorkoutHistoryViewModel get() = protectedModel(WorkoutHistoryViewModel::class.java,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                WorkoutHistoryViewModel(workoutRepository()) as T
        }
    )
    private val customRoutine: CustomRoutineViewModel get() = protectedModel(CustomRoutineViewModel::class.java,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                CustomRoutineViewModel(routineRepository()) as T
        }
    )
    private val exerciseProgression: ExerciseProgressionViewModel get() = protectedModel(ExerciseProgressionViewModel::class.java,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ExerciseProgressionViewModel(workoutRepository()) as T
        }
    )
    private val trends: TrendsViewModel get() = protectedModel(TrendsViewModel::class.java,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                TrendsViewModel(
                    provider = checkNotNull(protectedModels.provider),
                    stepGoalRepository = stepGoalRepository(),
                    hydrationRepository = hydrationRepository(),
                    bodyWeightRepository = bodyWeightRepository(),
                    weightUnitPreferenceRepository = weightUnitPreferenceRepository(),
                    workoutRepository = workoutRepository()
                ) as T
        }
    )
    private val hydration: HydrationViewModel get() = protectedModel(HydrationViewModel::class.java,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HydrationViewModel(
                    provider = checkNotNull(protectedModels.provider),
                    hydrationRepository = hydrationRepository()
                ) as T
        }
    )
    private val weight: WeightViewModel get() = protectedModel(WeightViewModel::class.java,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                WeightViewModel(
                    repository = bodyWeightRepository(),
                    provider = checkNotNull(protectedModels.provider),
                    preferenceRepository = weightUnitPreferenceRepository()
                ) as T
        }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val shouldDefaultToGuest = (if (BuildConfig.DEBUG) defaultGuestModeForTest else null) ?: isDemoOrTestMode()
        if (shouldDefaultToGuest && savedInstanceState == null) {
            authViewModel.continueAsGuest()
        }
        protectedModels.observe(accountCoordinator, authViewModel)
        handleAuthIntent(intent)
        setContent {
            SprintTheme {
                val lifecycle by accountCoordinator.lifecycle.collectAsStateWithLifecycle()
                val guest by authViewModel.isGuestMode.collectAsStateWithLifecycle()
                val auth by authViewModel.authState.collectAsStateWithLifecycle()
                LaunchedEffect(auth) {
                    val error = (auth as? AuthState.RecoverableError)?.error
                    if (error is AuthError.DeletionPending) {
                        Toast.makeText(this@MainActivity, error.message, Toast.LENGTH_LONG).show()
                    }
                }
                val account = (lifecycle as? com.sprint.health.data.account.AccountLifecycle.Ready)?.account
                val guestReady = guest && account == null &&
                    (auth is AuthState.SignedOut || auth is AuthState.ConfigurationRequired)
                if (isStaleIdentitySnapshot(lifecycle, auth, guest)) return@SprintTheme
                val identity = protectedModels.select(account, guestReady)
                if (account != null || guestReady) {
                    if (protectedModels.provider == null) {
                        protectedModels.provider = demoProvider() ?: ConnectedTodayDataProvider(
                            repository = connected.repository,
                            measurementsRepository = connected.measurementsRepository
                        )
                    }
                    if (protectedModels.provider is ConnectedTodayDataProvider) {
                        val model = connected
                        androidx.compose.runtime.DisposableEffect(model) {
                            val observer = object : androidx.lifecycle.DefaultLifecycleObserver {
                                override fun onResume(owner: androidx.lifecycle.LifecycleOwner) = model.resume()
                                override fun onPause(owner: androidx.lifecycle.LifecycleOwner) = model.pause()
                            }
                            this@MainActivity.lifecycle.addObserver(observer)
                            onDispose {
                                this@MainActivity.lifecycle.removeObserver(observer)
                                model.pause()
                            }
                        }
                    }
                }
                protectedModels.ownershipPrompt.value?.let { target ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest={protectedModels.ownershipPrompt.value=null},
                        title={androidx.compose.material3.Text("Authorize Health Connect?")},
                        text={androidx.compose.material3.Text("Use device health data for this account or explicit guest starting now? Earlier history is excluded. This does not prove who generated the measurements.")},
                        confirmButton={androidx.compose.material3.TextButton(onClick={
                            protectedModels.ownershipPrompt.value=null
                            if(target.isAuthorizedAccount()) {
                                target.authorize(DeviceHealthProvider.HealthConnect,false)
                                protectedModels.pendingHealthPermission=target
                                protectedModels.pendingHealthGeneration=target.ownership.registry.binding(DeviceHealthProvider.HealthConnect).generation
                                launchStepPermissionRequest()
                            }
                        }) { androidx.compose.material3.Text("Use from now") }},
                        dismissButton={androidx.compose.material3.TextButton(onClick={protectedModels.ownershipPrompt.value=null}) { androidx.compose.material3.Text("Cancel") }}
                    )
                }
                androidx.compose.runtime.key(identity.key) {
                SprintApp(
                    { today }, { steps }, { training }, { trends }, { hydration }, { weight },
                    { workoutHistory }, { customRoutine }, { exerciseProgression },
                    navigation = identity,
                    authViewModel = authViewModel,
                    authRepository = authRepository,
                    syncService = syncService,
                    accountCoordinator = accountCoordinator,
                    onGoogleSignIn = ::performGoogleSignIn,
                    isDevelopment = protectedModels.provider?.isDevelopment == true,
                    accountScope = account,
                    activityStatus = if (protectedModels.provider is ConnectedTodayDataProvider) {
                        { date, period ->
                            val history by connected.repository.history.collectAsStateWithLifecycle()
                            val mode by connected.repository.mode.collectAsStateWithLifecycle()
                            if (mode == StepSourceMode.Connected) HealthConnectionStatus(
                                history, date,
                                onPermission = ::requestStepPermission,
                                onSettings = { openSystemScreen(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) },
                                onProviderUpdate = ::openProviderUpdate,
                                onRefresh = { connected.repository.refresh() },
                                periodDates = period
                            ) else {
                                val recording by connected.repository.phone.state.collectAsStateWithLifecycle()
                                LocalRecordingStatus(history, date, recording, period)
                            }
                        }
                    } else null,
                    dataSources = { back ->
                        val hc by connected.repository.connected.history.collectAsStateWithLifecycle()
                        val local by connected.repository.phone.history.collectAsStateWithLifecycle()
                        val recorder by connected.repository.phone.state.collectAsStateWithLifecycle()
                        val mode by connected.repository.mode.collectAsStateWithLifecycle()
                        val healthHistory by connected.measurementsRepository.history.collectAsStateWithLifecycle()
                        DataSourcesScreen(
                            connected = hc,
                            lastConnectedQuery = connected.repository.connected.lastSuccessfulQuery,
                            nativePhoneSupported = stepGateway().phoneRecordingSupported(),
                            hardwareSensorPresent = packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_STEP_COUNTER) ||
                                packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_STEP_DETECTOR),
                            phone = local, recorder = recorder, mode = mode,
                            healthMeasurements = healthHistory,
                            ownershipControls = {
                                val ownership by connected.ownership.states.collectAsStateWithLifecycle()
                                com.sprint.health.feature.health.HealthOwnershipControls(
                                    ownership,
                                    onAuthorize = { p,history -> connected.authorize(p,history) },
                                    onDisconnect = { p,release -> connected.disconnect(p,release) },
                                    onRetryStop = { discard -> connected.retryStop(discard) },
                                    onDiscardLegacy = { connected.discardLegacy() },
                                    // Existing gated flows: both re-check Sprint ownership before any OS prompt.
                                    onRequestPermission = { p ->
                                        if (p == DeviceHealthProvider.PhoneRecording) requestRecordingPermission() else requestStepPermission()
                                    }
                                )
                            },
                            onBack = back, onConnectedPermission = ::requestStepPermission,
                            onConnectedSettings = { openSystemScreen(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) },
                            onProviderUpdate = ::openProviderUpdate,
                            onRecordingPermission = ::requestRecordingPermission,
                            onStart = { connected.repository.phone.start() },
                            onStop = { connected.repository.phone.stop(saveRemainder = true) },
                            onForceStop = { connected.repository.phone.stop(saveRemainder = false) },
                            onConnectedMode = { connected.repository.chooseConnected(stopRecording = true) },
                            onPhoneMode = { connected.repository.choosePhone() },
                            onRefresh = {
                                connected.repository.refresh()
                                connected.measurementsRepository.refresh()
                            }
                        )
                    }
                )
                }
            }
        }
    }

    /**
     * R9: a collected identity that lags the authoritative sources must not key the retained protected
     * holder; the frame is skipped and recomposes once collection catches up.
     */
    private fun isStaleIdentitySnapshot(lifecycle: com.sprint.health.data.account.AccountLifecycle, auth: AuthState, guest: Boolean) =
        lifecycle !== accountCoordinator.lifecycle.value || auth != authViewModel.authState.value || guest != authViewModel.isGuestMode.value

    override fun onResume() {
        super.onResume()
        if ((authViewModel.authState.value as? AuthState.RecoverableError)?.error is AuthError.DeletionPending) {
            lifecycleScope.launch { authRepository.initialize() }
        }
    }

    protected fun onStepPermissionResult(granted: Boolean) {
        val target=protectedModels.pendingHealthPermission;protectedModels.pendingHealthPermission=null
        val expected=protectedModels.pendingHealthGeneration;protectedModels.pendingHealthGeneration=-1L
        if(target?.isAuthorizedAccount()==true && target.ownership.registry.binding(DeviceHealthProvider.HealthConnect).generation==expected) {
            target.repository.permissionResult(granted)
            target.measurementsRepository.permissionResult()
        }
    }

    protected open fun launchStepPermissionRequest() {
        permissionLauncher.launch(AndroidStepGateway.AllReadPermissions)
    }

    private fun requestStepPermission() {
        // OS permission is a separate decision, never an account ownership grant.
        // Missing Sprint authorization is resolved in Data sources.
        val target = connected
        if (!target.isAuthorizedAccount()) return
        val state=accountCoordinator.healthOwnership.state(DeviceHealthProvider.HealthConnect,target.ownership.owner)
        if(state !is HealthOwnershipState.Authorized && state !is HealthOwnershipState.PartialCoverage) {
            if(state==HealthOwnershipState.AuthorizationRequired || state==HealthOwnershipState.Revoked) {
                protectedModels.ownershipPrompt.value=target
            } else Toast.makeText(this,com.sprint.health.feature.health.ownershipDescription(state, this),Toast.LENGTH_LONG).show()
            return
        }
        val stepAccess = target.repository.connected.history.value.access
        val metricAccess = target.measurementsRepository.history.value.let {
            listOf(it.distanceAccess, it.energyAccess, it.exerciseAccess, it.sleepAccess)
        }
        if (stepAccess == StepAccess.Denied || stepAccess == StepAccess.Revoked ||
            metricAccess.any { it == MetricAccess.Denied || it == MetricAccess.Revoked }
        ) {
            openSystemScreen(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))
            return
        }
        if (stepAccess != StepAccess.Required && MetricAccess.Required !in metricAccess) return
        try {
            protectedModels.pendingHealthPermission=target
            protectedModels.pendingHealthGeneration=target.ownership.registry.binding(DeviceHealthProvider.HealthConnect).generation
            launchStepPermissionRequest()
        } catch (_: ActivityNotFoundException) {
            protectedModels.pendingHealthPermission=null
            protectedModels.pendingHealthGeneration=-1L
            target.repository.resume()
            target.measurementsRepository.resume()
            showUnavailableScreenMessage()
        }
    }

    private fun requestRecordingPermission() {
        val target=connected
        val state=target.ownership.registry.state(DeviceHealthProvider.PhoneRecording,target.ownership.owner)
        val stopping=state==HealthOwnershipState.TransitionPending
        if(state !is HealthOwnershipState.Authorized && state !is HealthOwnershipState.RecordingActive && !stopping) {
            Toast.makeText(this,"Prepare and authorize this source in Data sources first.",Toast.LENGTH_LONG).show()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED) {
            if(stopping) target.retryStop(false) else target.repository.phone.start()
        } else {
            protectedModels.pendingRecordingPermission=target
            protectedModels.pendingRecordingGeneration=target.ownership.registry.binding(DeviceHealthProvider.PhoneRecording).generation
            protectedModels.pendingRecordingStopOnly=stopping
            activityPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        }
    }

    private fun openProviderUpdate() {
        if (Build.VERSION.SDK_INT >= 34) {
            openSystemScreen(Intent("android.settings.SYSTEM_UPDATE_SETTINGS"), Intent(Settings.ACTION_SETTINGS))
        } else {
            val providerPackage = AndroidStepGateway.LegacyProviderPackage
            val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$providerPackage"))
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$providerPackage"))
            openSystemScreen(market, web)
        }
    }

    private fun openSystemScreen(intent: Intent, fallback: Intent? = null) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            if (fallback != null) openSystemScreen(fallback) else showUnavailableScreenMessage()
        }
    }

    private fun showUnavailableScreenMessage() {
        Toast.makeText(this, "That settings screen is unavailable on this device.", Toast.LENGTH_SHORT).show()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAuthIntent(intent)
    }

    private fun handleAuthIntent(incoming: Intent?) {
        val raw = incoming?.dataString ?: return
        val callback = AuthDeepLinkParser.parse(raw)
        if (callback == AuthCallback.NotAuthUri) return
        // Clear both delivered and retained Activity intents before any asynchronous work.
        incoming.data = null
        this.intent?.data = null
        authViewModel.handleAuthCallback(raw)
    }

    private fun performGoogleSignIn() {
        lifecycleScope.launch {
            val result = googleSignInHelper.signIn(this@MainActivity)
            result.fold(
                onSuccess = { idToken ->
                    authViewModel.loginWithGoogle(idToken)
                },
                onFailure = { error ->
                    val authError = error as? AuthError ?: AuthError.Unknown(error.message ?: "Google sign-in failed.")
                    authRepository.clearError()
                    Toast.makeText(this@MainActivity, authError.message, Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    companion object {
        var defaultGuestModeForTest: Boolean? = null
        var authRepositoryForTest: AuthRepository? = null
        var googleSignInHelperForTest: GoogleSignInHelper? = null
    }
}

internal class ConnectedActivityModel(
    gateway: StepGateway,
    healthGateway: HealthMeasurementGateway,
    localGateway: LocalRecordingGateway,
    database: com.sprint.health.data.local.SprintDatabase,
    registry: HealthOwnershipRegistry,
    guestAuthorization: () -> Unit,
    preferences: RecordingPreferences,
    accountLease: com.sprint.health.data.account.AccountLease?,
    appContext: android.content.Context
) : ViewModel() {
    private val modelJob = kotlinx.coroutines.SupervisorJob(accountLease?.scope?.coroutineContext?.get(kotlinx.coroutines.Job) ?: viewModelScope.coroutineContext[kotlinx.coroutines.Job])
    private val modelScope = kotlinx.coroutines.CoroutineScope(modelJob + kotlinx.coroutines.Dispatchers.Main.immediate)
    override fun onCleared() { ownership.invalidate();modelJob.cancel() }
    val repository: StepSourceCoordinator
    val measurementsRepository: HealthConnectMeasurementsRepository
    val ownership=HealthOwnerAccess(registry,DeviceHealthOwnership.owner(accountLease?.userId)) {
        if(accountLease!=null) accountLease.requireActive() else guestAuthorization()
    }
    private val rawLocal=localGateway
    private val database=database
    private val preferences = OwnedRecordingPreferences(preferences,ownership)
    private val accountId=accountLease?.userId
    private var resumed=false
    private val appContext = appContext
    private var foregroundRefresh: Job? = null
    private var phoneFastPolling: Job? = null

    init {
        val protectedGateway=OwnedHealthConnectGateway(gateway,healthGateway,ownership)
        val protectedPhone=OwnedRecordingGateway(localGateway,ownership)
        val connected = HealthConnectStepsRepository(protectedGateway, modelScope)
        val phone = LocalRecordingRepository(protectedPhone, OwnedLocalStepDao(database,ownership,localGateway::hasPermission), this.preferences, modelScope,
            scheduleHistory = { enabled -> if (enabled) LocalHistoryWork.schedule(appContext, accountId) else LocalHistoryWork.cancel(appContext, accountId) },
            authorizationEpoch = { registry.binding(DeviceHealthProvider.PhoneRecording).generation })
        repository = StepSourceCoordinator(connected, phone, this.preferences, modelScope)
        measurementsRepository = HealthConnectMeasurementsRepository(protectedGateway, modelScope)
        modelScope.launch {
            registry.changes.collect {
                if(isAuthorizedAccount()) {
                    repository.pause();measurementsRepository.pause();ownership.refreshState()
                    if(resumed) { repository.resume();measurementsRepository.resume() }
                }
            }
        }
    }

    fun resume() {
        if(resumed || !isAuthorizedAccount()) return
        resumed=true
        ownership.refreshState()
        if (repository.phone.state.value.status != RecordingStatus.PermissionRequired) {
            // Existing unique periodic work survives process death; KEEP avoids rescheduling its clock.
            if (preferences.enabled) LocalHistoryWork.schedule(appContext, accountId)
        }
        repository.resume()
        measurementsRepository.resume()
        startForegroundRefresh()
    }

    fun isAuthorizedAccount()=runCatching { ownership.requireActive() }.isSuccess
    fun authorize(provider:DeviceHealthProvider,historical:Boolean) {
        if(!isAuthorizedAccount()) return
        ownership.requestAuthorization(provider,historical)
        repository.refresh();measurementsRepository.refresh()
    }
    fun disconnect(provider:DeviceHealthProvider,release:Boolean) {
        if(!isAuthorizedAccount()) return
        runCatching { ownership.disconnect(provider,release) }.onFailure { ownership.refreshState() }
        LocalHistoryWork.cancel(appContext,accountId)
    }
    fun retryStop(discard:Boolean) { modelScope.launch {
        if(!isAuthorizedAccount()) return@launch
        ownership.registry.beginStop(ownership.owner)
        RecordingTransitionCleanup.finish(ownership.registry,ownership.owner,database,rawLocal,discard)
        ownership.refreshState()
    } }
    fun discardLegacy() { modelScope.launch {
        ownership.requireActive()
        RecordingTransitionCleanup.discardUnattributed(ownership.registry,rawLocal)
        ownership.refreshState()
    } }

    private fun startForegroundRefresh() {
        foregroundRefresh?.cancel()
        foregroundRefresh = modelScope.launch {
            while (true) {
                delay(60_000L)
                if (repository.mode.value == StepSourceMode.Connected) {
                    repository.refreshToday()
                }
                measurementsRepository.refresh(todayOnly = true)
            }
        }

        phoneFastPolling?.cancel()
        phoneFastPolling = modelScope.launch {
            combine(repository.mode, repository.phone.state) { mode, state ->
                mode == StepSourceMode.Phone && state.status == RecordingStatus.Active
            }.collectLatest { isFastPollingActive ->
                if (isFastPollingActive) {
                    while (true) {
                        repository.phone.refreshToday()
                        delay(3_000L)
                    }
                }
            }
        }
    }

    fun pause() {
        if (!resumed) return
        resumed=false
        foregroundRefresh?.cancel()
        phoneFastPolling?.cancel()
        repository.pause()
        measurementsRepository.pause()
    }
}

@Composable
private fun SprintApp(
    viewModelFactory: () -> TodayViewModel,
    stepsViewModelFactory: () -> StepsViewModel,
    trainingViewModelFactory: () -> TrainingViewModel,
    trendsViewModelFactory: () -> TrendsViewModel,
    hydrationViewModelFactory: () -> HydrationViewModel,
    weightViewModelFactory: () -> WeightViewModel,
    workoutHistoryViewModelFactory: () -> WorkoutHistoryViewModel,
    customRoutineViewModelFactory: () -> CustomRoutineViewModel,
    exerciseProgressionViewModelFactory: () -> ExerciseProgressionViewModel,
    navigation: ScreenNavigation,
    authViewModel: AuthViewModel,
    authRepository: AuthRepository,
    syncService: SupabaseSyncService,
    accountCoordinator: AccountScopeCoordinator,
    onGoogleSignIn: () -> Unit,
    isDevelopment: Boolean,
    accountScope: com.sprint.health.data.account.AccountScope?,
    activityStatus: (@Composable (java.time.LocalDate, Collection<java.time.LocalDate>) -> Unit)?,
    dataSources: (@Composable (() -> Unit) -> Unit)?
) {
    val viewModel by lazy { viewModelFactory() }
    val stepsViewModel by lazy { stepsViewModelFactory() }
    val trainingViewModel by lazy { trainingViewModelFactory() }
    val trendsViewModel by lazy { trendsViewModelFactory() }
    val hydrationViewModel by lazy { hydrationViewModelFactory() }
    val weightViewModel by lazy { weightViewModelFactory() }
    val workoutHistoryViewModel by lazy { workoutHistoryViewModelFactory() }
    val customRoutineViewModel by lazy { customRoutineViewModelFactory() }
    val exerciseProgressionViewModel by lazy { exerciseProgressionViewModelFactory() }
    val authState by authViewModel.authState.collectAsStateWithLifecycle()
    val isGuestMode by authViewModel.isGuestMode.collectAsStateWithLifecycle()
    val uiNotice by authViewModel.uiNotice.collectAsStateWithLifecycle()

    var stack by navigation.stack
    var selectedExerciseId by navigation.selectedExerciseId
    var selectedRoutineId by navigation.selectedRoutineId
    var selectedWorkoutId by navigation.selectedWorkoutId
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val authenticatedUser = when (val auth = authState) {
        is AuthState.Ready -> auth.session.userId
        is AuthState.OnboardingRequired -> auth.session.userId
        else -> null
    }
    val protectedReady = authenticatedUser != null && accountScope?.userId == authenticatedUser
    val guestReady = isGuestMode && authenticatedUser == null && accountScope == null &&
        (authState is AuthState.SignedOut || authState is AuthState.ConfigurationRequired)


    LaunchedEffect(authState, isGuestMode) {
        when (val state = authState) {
            is AuthState.VerificationRequired -> {
                if (stack.lastOrNull() != SprintRoute.CheckEmail.name) {
                    stack = listOf(SprintRoute.CheckEmail.name)
                }
            }
            is AuthState.OnboardingRequired -> {
                if (stack.lastOrNull() != SprintRoute.OnboardingBoundary.name) {
                    stack = listOf(SprintRoute.OnboardingBoundary.name)
                }
            }
            is AuthState.PasswordRecovery -> {
                if (stack.lastOrNull() != SprintRoute.ResetPassword.name) {
                    stack = listOf(SprintRoute.ResetPassword.name)
                }
            }
            is AuthState.Ready -> {
                val current = sprintRouteOf(stack.lastOrNull() ?: "")
                if (current.isAuthRoute()) {
                    stack = listOf(SprintRoute.Home.name)
                }
            }
            is AuthState.SignedOut, is AuthState.ConfigurationRequired -> {
                if (!isGuestMode) {
                    val current = sprintRouteOf(stack.lastOrNull() ?: "")
                    if (!current.isAuthRoute()) {
                        stack = listOf(SprintRoute.Welcome.name)
                    }
                } else {
                    val current = sprintRouteOf(stack.lastOrNull() ?: "")
                    if (current.isAuthRoute()) {
                        stack = listOf(SprintRoute.Home.name)
                    }
                }
            }
            is AuthState.RecoverableError -> {
                // Keep current auth screen so user can view error notice
            }
            is AuthState.Initializing, is AuthState.Authenticating -> {
                // In-flight progress
            }
        }
    }

    val routes = stack.map { sprintRouteOf(it) }.let { requested ->
        if (protectedReady || guestReady) requested else requested.filter { it.isAuthRoute() && it != SprintRoute.OnboardingBoundary }
            .ifEmpty { listOf(SprintRoute.Welcome) }
    }
    val currentRoute = routes.lastOrNull() ?: SprintRoute.Home
    val isAuthScreen = currentRoute.isAuthRoute()
    val experienceMotion = SprintTheme.motion
    val keyboardVisible = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val floatingNavigationVisible = !isAuthScreen && currentRoute != SprintRoute.WorkoutSession && currentRoute != SprintRoute.CreateRoutine && !keyboardVisible
    LaunchedEffect(currentRoute, protectedReady, guestReady) { if (protectedReady || guestReady) stepsViewModel.setVisible(currentRoute == SprintRoute.Steps) }
    val activePrimary = routes.lastOrNull { it.ordinal <= SprintRoute.Trends.ordinal } ?: SprintRoute.Home
    val stateHolder = if (protectedReady || guestReady) viewModel.uiState.collectAsStateWithLifecycle() else null
    val state by (stateHolder ?: remember { mutableStateOf<com.sprint.health.feature.today.TodayUiState?>(null) })
    val snackbar = remember { SnackbarHostState() }
    val todayScroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    fun navigate(route: SprintRoute) {
        stack = navigateStack(stack, route)
    }

    val renderHealthStatus: (@Composable (java.time.LocalDate, Collection<java.time.LocalDate>) -> Unit)? = activityStatus?.let { status ->
        { date, period ->
            // Status copy and its recovery action stack above the Data sources link at every
            // width so long provider CTAs never compete for one row.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                status(date, period)
                SprintTextAction("Data sources", { navigate(SprintRoute.DataSources) })
            }
        }
    }

    Scaffold(
        containerColor = SprintTheme.colors.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            CompositionLocalProvider(com.sprint.health.ui.components.LocalFloatingNavigationVisible provides floatingNavigationVisible) {
                SnackbarHost(snackbar, Modifier.padding(bottom = com.sprint.health.ui.components.rememberBottomBarClearance()).imePadding())
            }
        },
        bottomBar = {}
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            CompositionLocalProvider(com.sprint.health.ui.components.LocalFloatingNavigationVisible provides floatingNavigationVisible) {
                Box(Modifier.fillMaxSize()) {
                    NavDisplay(
                modifier = Modifier.fillMaxSize().imePadding(),
                backStack = routes,
                transitionSpec = { fadeIn(tween(experienceMotion.durationFast)) togetherWith fadeOut(tween(experienceMotion.durationPress)) },
                popTransitionSpec = { fadeIn(tween(experienceMotion.durationFast)) togetherWith fadeOut(tween(experienceMotion.durationPress)) },
                onBack = { if (stack.size > 1) stack = stack.dropLast(1) },
                entryProvider = { key ->
                    NavEntry(key) {
                        when (key) {
                            SprintRoute.Welcome -> {
                                val isConfigRequired = authState is AuthState.ConfigurationRequired
                                val err = (authState as? AuthState.RecoverableError)?.error?.message
                                WelcomeScreen(
                                    onNavigateToRegister = { navigate(SprintRoute.Register) },
                                    onNavigateToLogin = { navigate(SprintRoute.Login) },
                                    onGoogleSignIn = onGoogleSignIn,
                                    onContinueAsGuest = { authViewModel.continueAsGuest() },
                                    isConfigurationRequired = isConfigRequired,
                                    errorMessage = err,
                                    onDismissError = { authViewModel.clearError() }
                                )
                            }
                            SprintRoute.Register -> {
                                val isLoading = authState is AuthState.Authenticating
                                val err = (authState as? AuthState.RecoverableError)?.error?.message
                                RegisterScreen(
                                    onRegister = { email, password -> authViewModel.register(email, password) },
                                    onNavigateToLogin = {
                                        stack = stack.filterNot { it == SprintRoute.Register.name } + SprintRoute.Login.name
                                    },
                                    onBack = { if (stack.size > 1) stack = stack.dropLast(1) else stack = listOf(SprintRoute.Welcome.name) },
                                    isLoading = isLoading,
                                    errorMessage = err,
                                    onDismissError = { authViewModel.clearError() }
                                )
                            }
                            SprintRoute.Login -> {
                                val isLoading = authState is AuthState.Authenticating
                                val err = (authState as? AuthState.RecoverableError)?.error?.message
                                LoginScreen(
                                    onLogin = { email, password -> authViewModel.login(email, password) },
                                    onNavigateToRegister = {
                                        stack = stack.filterNot { it == SprintRoute.Login.name } + SprintRoute.Register.name
                                    },
                                    onNavigateToForgotPassword = { navigate(SprintRoute.ForgotPassword) },
                                    onBack = { if (stack.size > 1) stack = stack.dropLast(1) else stack = listOf(SprintRoute.Welcome.name) },
                                    isLoading = isLoading,
                                    errorMessage = err,
                                    onDismissError = { authViewModel.clearError() }
                                )
                            }
                            SprintRoute.CheckEmail -> {
                                val email = (authState as? AuthState.VerificationRequired)?.email ?: ""
                                CheckEmailScreen(
                                    email = email,
                                    onResendEmail = {
                                        if (email.isNotBlank()) {
                                            authViewModel.resendConfirmationEmail(email)
                                        }
                                    },
                                    onBackToLogin = {
                                        authViewModel.clearError()
                                        stack = listOf(SprintRoute.Login.name)
                                    }
                                )
                            }
                            SprintRoute.ForgotPassword -> {
                                val isLoading = authState is AuthState.Authenticating
                                val err = (authState as? AuthState.RecoverableError)?.error?.message
                                ForgotPasswordScreen(
                                    onRequestReset = { email -> authViewModel.sendPasswordReset(email) },
                                    onBackToLogin = { if (stack.size > 1) stack = stack.dropLast(1) else stack = listOf(SprintRoute.Login.name) },
                                    isLoading = isLoading,
                                    successNotice = uiNotice,
                                    errorMessage = err,
                                    onDismissError = { authViewModel.clearError() }
                                )
                            }
                            SprintRoute.ResetPassword -> {
                                val token = (authState as? AuthState.PasswordRecovery)?.accessToken ?: ""
                                val isLoading = authState is AuthState.Authenticating
                                val err = (authState as? AuthState.RecoverableError)?.error?.message
                                ResetPasswordScreen(
                                    onResetPassword = { newPassword ->
                                        authViewModel.resetPassword(newPassword, token) { success ->
                                            if (success) {
                                                stack = listOf(SprintRoute.Login.name)
                                            }
                                        }
                                    },
                                    onCancel = {
                                        authViewModel.signOut()
                                        stack = listOf(SprintRoute.Login.name)
                                    },
                                    isLoading = isLoading,
                                    errorMessage = err,
                                    onDismissError = { authViewModel.clearError() }
                                )
                            }
                            SprintRoute.OnboardingBoundary -> {
                                val currentRequired = authState as? AuthState.OnboardingRequired
                                val session = currentRequired?.session
                                val profile = currentRequired?.profile
                                    ?: UserProfile(id = "", displayName = "Athlete")
                                if (session != null) {
                                    val onboardingVm = remember(session.userId) {
                                        OnboardingViewModel(
                                            session = session,
                                            initialProfile = profile,
                                            profileRepository = accountScope?.profile,
                                            authViewModel = authViewModel
                                        )
                                    }
                                    OnboardingFlowScreen(
                                        viewModel = onboardingVm,
                                        onComplete = {
                                            stack = listOf(SprintRoute.Home.name)
                                        }
                                    )
                                } else {
                                    OnboardingBoundaryScreen(
                                        profile = profile,
                                        onCompleteOnboarding = { updatedProfile ->
                                            authViewModel.completeOnboarding(updatedProfile)
                                        },
                                        onSignOut = {
                                            authViewModel.signOut()
                                        }
                                    )
                                }
                            }
                            SprintRoute.Profile -> {
                                val currentSession = (authState as? AuthState.Ready)?.session
                                    ?: (authState as? AuthState.OnboardingRequired)?.session
                                val currentProfile = (authState as? AuthState.Ready)?.profile
                                    ?: (authState as? AuthState.OnboardingRequired)?.profile

                                var isSyncEnabled by remember(currentSession?.userId) {
                                    mutableStateOf(accountScope?.profile?.isSyncEnabled() ?: false)
                                }
                                var syncStatus by remember { mutableStateOf(SyncStatus.IDLE) }
                                var lastSyncEpoch by remember { mutableStateOf<Long?>(null) }
                                var pendingCount by remember { mutableIntStateOf(0) }
                                var quarantinedCount by remember { mutableIntStateOf(0) }
                                var activeConflicts by remember { mutableStateOf<List<com.sprint.health.data.sync.SyncConflictInfo>>(emptyList()) }
                                var legacyDataSummary by remember { mutableStateOf<LegacyDataSummary?>(null) }
                                var isLegacyAdopted by remember(currentSession?.userId) {
                                    mutableStateOf(accountScope?.profile?.isLegacyDataAdopted() ?: true)
                                }

                                LaunchedEffect(currentSession?.userId) {
                                    containAccountOperation {
                                    if (currentSession != null) {
                                        val activeDb = accountScope?.database ?: return@LaunchedEffect
                                        val profileRepo = accountScope?.profile
                                        if (profileRepo != null) {
                                            val adoptionMgr = LegacyDataAdoptionManager(
                                                legacyDatabase = accountCoordinator.legacyDatabase(),
                                                targetDatabase = activeDb,
                                                profileRepository = profileRepo,
                                                lease = accountScope?.lease
                                            )
                                            legacyDataSummary = adoptionMgr.checkAvailableLegacyData()
                                        }
                                        lastSyncEpoch = accountScope?.sync?.getLastSyncTimestampEpochMs()
                                        pendingCount = accountScope?.sync?.getPendingCount() ?: 0
                                                quarantinedCount = accountScope?.sync?.getQuarantinedCount() ?: 0
                                        activeConflicts = accountScope?.sync?.getConflicts(currentSession.userId) ?: emptyList()
                                    }
                                    }
                                }

                                ProfileScreen(
                                    session = currentSession,
                                    profile = currentProfile,
                                    isGuest = isGuestMode,
                                    onBack = { if (stack.size > 1) stack = stack.dropLast(1) },
                                    onNavigateToDataSources = { navigate(SprintRoute.DataSources) },
                                    onSignOut = {
                                        authViewModel.signOut()
                                        stack = listOf(SprintRoute.Welcome.name)
                                    },
                                    onSignIn = {
                                        authViewModel.exitGuestMode()
                                        stack = listOf(SprintRoute.Welcome.name)
                                    },
                                    onUpdateProfile = { baseline, updated ->
                                        authViewModel.updateProfile(updated, baseline)
                                    },
                                    isSyncEnabled = isSyncEnabled,
                                    syncStatus = syncStatus,
                                    lastSyncTimestampEpochMs = lastSyncEpoch,
                                    pendingMutationsCount = pendingCount,
                                    conflicts = activeConflicts,
                                    onResolveConflict = { conflict, resolution ->
                                        if (currentSession != null) {
                                            (accountScope?.lease?.scope ?: coroutineScope).launch {
                                                runSyncOperation({ syncStatus = it }) {
                                                accountScope?.sync?.resolveConflict(
                                                    currentSession.userId,
                                                    conflict.entityType,
                                                    conflict.entityId,
                                                    resolution,
                                                    currentSession.accessToken
                                                )
                                                activeConflicts = accountScope?.sync?.getConflicts(currentSession.userId) ?: emptyList()
                                                val res = accountScope?.sync?.syncAll(currentSession.userId, currentSession.accessToken)
                                                accountScope?.lease?.requireActive()
                                                activeConflicts = accountScope?.sync?.getConflicts(currentSession.userId) ?: emptyList()
                                                lastSyncEpoch = accountScope?.sync?.getLastSyncTimestampEpochMs()
                                                pendingCount = accountScope?.sync?.getPendingCount() ?: 0
                                                quarantinedCount = accountScope?.sync?.getQuarantinedCount() ?: 0
                                                if (accountScope?.sync?.hasActivePendingMutations() == true) {
                                                    accountCoordinator.scheduleFitnessSync(currentSession.userId)
                                                }
                                                if (res is SyncResult.Success && res.pendingCount == 0 && res.quarantinedCount == 0 && activeConflicts.isEmpty()) SyncStatus.SUCCESS else SyncStatus.ERROR
                                                }
                                            }
                                        }
                                    },
                                    onToggleSync = toggleSync@{ enabled ->
                                        val account = accountScope ?: return@toggleSync
                                        if (accountCoordinator.currentScope() !== account) return@toggleSync
                                        if (runCatching { account.profile.setSyncEnabled(enabled) }.isFailure) return@toggleSync
                                        isSyncEnabled = enabled
                                        if (enabled && currentSession != null) {
                                            (accountScope?.lease?.scope ?: coroutineScope).launch {
                                                runSyncOperation({ syncStatus = it }) {
                                                accountScope?.sync?.enqueueAllAccountData(currentSession.userId)
                                                val res = accountScope?.sync?.syncAll(currentSession.userId, currentSession.accessToken)
                                                accountScope?.lease?.requireActive()
                                                activeConflicts = accountScope?.sync?.getConflicts(currentSession.userId) ?: emptyList()
                                                lastSyncEpoch = accountScope?.sync?.getLastSyncTimestampEpochMs()
                                                pendingCount = accountScope?.sync?.getPendingCount() ?: 0
                                                quarantinedCount = accountScope?.sync?.getQuarantinedCount() ?: 0
                                                if (accountScope?.sync?.hasActivePendingMutations() == true) {
                                                    accountCoordinator.scheduleFitnessSync(currentSession.userId)
                                                }
                                                if (res is SyncResult.Success && res.pendingCount == 0 && res.quarantinedCount == 0 && activeConflicts.isEmpty()) SyncStatus.SUCCESS else SyncStatus.ERROR
                                                }
                                            }
                                        }
                                    },
                                    onSyncNow = {
                                        if (currentSession != null) {
                                            (accountScope?.lease?.scope ?: coroutineScope).launch {
                                                runSyncOperation({ syncStatus = it }) {
                                                val res = accountScope?.sync?.syncAll(currentSession.userId, currentSession.accessToken)
                                                accountScope?.lease?.requireActive()
                                                activeConflicts = accountScope?.sync?.getConflicts(currentSession.userId) ?: emptyList()
                                                lastSyncEpoch = accountScope?.sync?.getLastSyncTimestampEpochMs()
                                                pendingCount = accountScope?.sync?.getPendingCount() ?: 0
                                                quarantinedCount = accountScope?.sync?.getQuarantinedCount() ?: 0
                                                if (accountScope?.sync?.hasActivePendingMutations() == true) {
                                                    accountCoordinator.scheduleFitnessSync(currentSession.userId)
                                                }
                                                if (res is SyncResult.Success && res.pendingCount == 0 && res.quarantinedCount == 0 && activeConflicts.isEmpty()) SyncStatus.SUCCESS else SyncStatus.ERROR
                                                }
                                            }
                                        }
                                    },
                                    quarantinedMutationsCount = quarantinedCount,
                                    onRetryQuarantined = {
                                        if (currentSession != null) {
                                            (accountScope?.lease?.scope ?: coroutineScope).launch {
                                                runSyncOperation({ syncStatus = it }) {
                                                    // Explicit user recovery: held items get a fresh, bounded retry budget.
                                                    accountScope?.sync?.retryQuarantined(currentSession.userId)
                                                    val res = accountScope?.sync?.syncAll(currentSession.userId, currentSession.accessToken)
                                                    accountScope?.lease?.requireActive()
                                                    activeConflicts = accountScope?.sync?.getConflicts(currentSession.userId) ?: emptyList()
                                                    lastSyncEpoch = accountScope?.sync?.getLastSyncTimestampEpochMs()
                                                    pendingCount = accountScope?.sync?.getPendingCount() ?: 0
                                                    quarantinedCount = accountScope?.sync?.getQuarantinedCount() ?: 0
                                                    if (res is SyncResult.Success && res.pendingCount == 0 && res.quarantinedCount == 0 && activeConflicts.isEmpty()) SyncStatus.SUCCESS else SyncStatus.ERROR
                                                }
                                            }
                                        }
                                    },
                                    legacyDataSummary = legacyDataSummary,
                                    isLegacyAdopted = isLegacyAdopted,
                                    onAdoptLegacyData = {
                                        if (currentSession != null) {
                                            val activeDb = accountScope?.database
                                            val profileRepo = accountScope?.profile
                                            if (profileRepo != null && activeDb != null) {
                                                (accountScope?.lease?.scope ?: coroutineScope).launch {
                                                    containAccountOperation(onFailure = {
                                                        Toast.makeText(context, "Could not adopt records. Please retry.", Toast.LENGTH_SHORT).show()
                                                    }) {
                                                    val adoptionMgr = LegacyDataAdoptionManager(
                                                        legacyDatabase = accountCoordinator.legacyDatabase(),
                                                        targetDatabase = activeDb,
                                                        profileRepository = profileRepo,
                                                lease = accountScope?.lease
                                                    )
                                                    val res = adoptionMgr.adoptLegacyData(currentSession.userId)
                                                    accountScope?.lease?.requireActive()
                                                    if (res.isSuccess) {
                                                        isLegacyAdopted = true
                                                        legacyDataSummary = null
                                                        Toast.makeText(context, res.getOrNull()?.message ?: "Adopted records", Toast.LENGTH_SHORT).show()
                                                        if (isSyncEnabled) {
                                                            accountScope?.sync?.syncAll(currentSession.userId, currentSession.accessToken)
                                                            if (accountScope?.sync?.hasActivePendingMutations() == true) {
                                                                accountCoordinator.scheduleFitnessSync(currentSession.userId)
                                                            }
                                                        }
                                                    } else {
                                                        Toast.makeText(context, "Could not adopt records. Please retry.", Toast.LENGTH_SHORT).show()
                                                    }
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onExportData = {
                                        val activeDb = accountScope?.database
                                        val profileRepo = accountScope?.profile
                                        if (profileRepo != null && activeDb != null) {
                                            (accountScope?.lease?.scope ?: coroutineScope).launch {
                                                containAccountOperation(onFailure = {
                                                    Toast.makeText(context, "Export failed. Please retry.", Toast.LENGTH_SHORT).show()
                                                }) {
                                                val exportMgr = DataExportManager(
                                                    context = context,
                                                    database = activeDb,
                                                    profileRepository = profileRepo,
                                                lease = accountScope?.lease
                                                )
                                                val file = exportMgr.exportToFile()
                                                accountScope?.lease?.requireActive()
                                                val uri = runCatching {
                                                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                                }.getOrNull()
                                                if (uri != null) {
                                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "application/json"
                                                        putExtra(Intent.EXTRA_STREAM, uri)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    val chooser = Intent.createChooser(shareIntent, "Export Athletic Data").apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                    runCatching {
                                                        context.startActivity(chooser)
                                                    }.onFailure {
                                                        Toast.makeText(context, "Exported: ${file.name}", Toast.LENGTH_LONG).show()
                                                    }
                                                } else {
                                                    Toast.makeText(context, "Exported: ${file.name}", Toast.LENGTH_LONG).show()
                                                }
                                                }
                                            }
                                        }
                                    },
                                    onDeleteAccount = {
                                        if (currentSession != null) {
                                            coroutineScope.launch {
                                                val delMgr = AccountDeletionManager(
                                                    authRepository = authRepository,
                                                    syncService = syncService
                                                )
                                                val deletion = delMgr.deleteAccount(currentSession.userId, currentSession.accessToken)
                                                if (deletion.isFailure) {
                                                    Toast.makeText(context, "Deletion is not complete. Retry or reopen Sprint to resume.", Toast.LENGTH_SHORT).show()
                                                    return@launch
                                                }
                                                Toast.makeText(context, "Account deleted", Toast.LENGTH_SHORT).show()
                                                stack = listOf(SprintRoute.Welcome.name)
                                            }
                                        }
                                    }
                                )
                            }
                            SprintRoute.Home -> {
                                val readyProfile = (authState as? AuthState.Ready)?.profile
                                TodayScreen(
                                    state = checkNotNull(state),
                                    isDevelopment = isDevelopment,
                                    onDate = viewModel::selectDate,
                                    onPreviousWeek = { viewModel.moveWeek(-1) },
                                    onNextWeek = { viewModel.moveWeek(1) },
                                    onToday = viewModel::returnToToday,
                                    onNavigate = { name -> navigate(sprintRouteOf(name)) },
                                    onSaveGoal = viewModel::setGoal,
                                    onAddHydration = {
                                        viewModel.addHydration()?.let { id ->
                                            scope.launch {
                                                val message = if (isDevelopment) "Development entry added · session only" else "Added 250 mL water"
                                                if (snackbar.showSnackbar(message, "Undo") == SnackbarResult.ActionPerformed)
                                                    viewModel.undoHydration(id)
                                            }
                                        }
                                    },
                                    displayName = readyProfile?.displayName,
                                    scrollState = todayScroll,
                                    healthStatus = renderHealthStatus?.let { render -> { render(checkNotNull(state).today, emptyList()) } }
                                )
                            }
                            SprintRoute.Health -> HealthScreen(
                                onNavigate = { destination -> navigate(sprintRouteOf(destination)) },
                                onProfileClick = { navigate(SprintRoute.Profile) },
                                isDevelopment = isDevelopment,
                                state = checkNotNull(state)
                            )
                            SprintRoute.Steps -> StepsScreen(
                                viewModel = stepsViewModel,
                                isDevelopment = isDevelopment,
                                healthStatus = renderHealthStatus,
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                            )
                            SprintRoute.DistanceDetail -> DistanceDetailScreen(
                                state = checkNotNull(state),
                                isDevelopment = isDevelopment,
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                            )
                            SprintRoute.ActiveEnergyDetail -> ActiveEnergyDetailScreen(
                                state = checkNotNull(state),
                                isDevelopment = isDevelopment,
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                            )
                            SprintRoute.ActiveTimeDetail -> ActiveTimeDetailScreen(
                                state = checkNotNull(state),
                                isDevelopment = isDevelopment,
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                            )
                            SprintRoute.ActiveDaysDetail -> ActiveDaysDetailScreen(
                                state = checkNotNull(state),
                                healthStatus = renderHealthStatus?.let { render -> { render(checkNotNull(state).today, checkNotNull(state).weekSteps.keys) } },
                                isDevelopment = isDevelopment,
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                            )
                            SprintRoute.Sleep, SprintRoute.SleepDetail -> SleepDetailScreen(
                                state = checkNotNull(state),
                                isDevelopment = isDevelopment,
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                            )
                            SprintRoute.HydrationDetail -> if (isDevelopment) {
                                HydrationDetailScreen(
                                    state = checkNotNull(state),
                                    isDevelopment = isDevelopment,
                                    onAddHydration = {
                                        viewModel.addHydration()?.let { id ->
                                            scope.launch {
                                                if (snackbar.showSnackbar("Development entry added · session only", "Undo") == SnackbarResult.ActionPerformed)
                                                    viewModel.undoHydration(id)
                                            }
                                        }
                                    },
                                    onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                                )
                            } else {
                                HydrationDetailScreen(
                                    viewModel = hydrationViewModel,
                                    onShowSnackbar = { message, action ->
                                        snackbar.showSnackbar(message, action) == SnackbarResult.ActionPerformed
                                    },
                                    onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                                )
                            }
                            SprintRoute.WeightDetail -> WeightDetailScreen(
                                viewModel = weightViewModel,
                                onShowSnackbar = { message, action ->
                                    snackbar.showSnackbar(message, action) == SnackbarResult.ActionPerformed
                                },
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                            )
                            SprintRoute.Training -> TrainingScreen(
                                viewModel = trainingViewModel,
                                onNavigateToExercise = { id ->
                                    selectedExerciseId = id
                                    navigate(SprintRoute.ExerciseDetail)
                                },
                                onNavigateToRoutine = { id ->
                                    selectedRoutineId = id
                                    navigate(SprintRoute.RoutineDetail)
                                },
                                onStartWorkout = { routine ->
                                    trainingViewModel.startWorkout(routine)
                                    navigate(SprintRoute.WorkoutSession)
                                },
                                onProfileClick = { navigate(SprintRoute.Profile) },
                                onNavigateToHistory = { navigate(SprintRoute.WorkoutHistory) },
                                onCreateRoutine = {
                                    customRoutineViewModel.resetDraft()
                                    navigate(SprintRoute.CreateRoutine)
                                },
                                onEditCustomRoutine = { customRoutine ->
                                    customRoutineViewModel.loadRoutineForEditing(customRoutine)
                                    navigate(SprintRoute.CreateRoutine)
                                },
                                onStartEmptyWorkout = { navigate(SprintRoute.WorkoutSession) }
                            )
                            SprintRoute.ExerciseDetail -> ExerciseDetailsScreen(
                                exerciseId = selectedExerciseId ?: "barbell_bench_press",
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) },
                                onStartExercise = { exercise ->
                                    trainingViewModel.startExerciseWorkout(exercise)
                                    navigate(SprintRoute.WorkoutSession)
                                },
                                progressionViewModel = exerciseProgressionViewModel
                            )
                            SprintRoute.RoutineDetail -> WorkoutRoutineDetailsScreen(
                                routineId = selectedRoutineId ?: "push_day",
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) },
                                onStartWorkout = { routine ->
                                    trainingViewModel.startWorkout(routine)
                                    navigate(SprintRoute.WorkoutSession)
                                },
                                onSelectExercise = { id ->
                                    selectedExerciseId = id
                                    navigate(SprintRoute.ExerciseDetail)
                                }
                            )
                            SprintRoute.WorkoutSession -> WorkoutSessionScreen(
                                viewModel = trainingViewModel,
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                            )
                            SprintRoute.WorkoutHistory -> WorkoutHistoryScreen(
                                viewModel = workoutHistoryViewModel,
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) },
                                onSelectWorkout = { id ->
                                    selectedWorkoutId = id
                                    navigate(SprintRoute.WorkoutDetail)
                                }
                            )
                            SprintRoute.WorkoutDetail -> WorkoutDetailScreen(
                                workoutId = selectedWorkoutId ?: "",
                                viewModel = workoutHistoryViewModel,
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) }
                            )
                            SprintRoute.CreateRoutine -> CreateRoutineScreen(
                                viewModel = customRoutineViewModel,
                                onBack = { if (stack.size > 1) stack = stack.dropLast(1) },
                                onRoutineSaved = {
                                    if (stack.size > 1) stack = stack.dropLast(1)
                                }
                            )
                            SprintRoute.Trends -> TrendsScreen(
                                viewModel = trendsViewModel,
                                isDevelopment = isDevelopment,
                                healthStatus = renderHealthStatus,
                                onProfileClick = { navigate(SprintRoute.Profile) }
                            )
                            SprintRoute.DataSources -> if (dataSources != null) dataSources {
                                if (stack.size > 1) stack = stack.dropLast(1)
                            } else DestinationShell(SprintRoute.DataSources, { if (stack.size > 1) stack = stack.dropLast(1) })
                            else -> DestinationShell(key as SprintRoute, { if (stack.size > 1) stack = stack.dropLast(1) })
                        }
                    }
                }
            )
            }
            }
            // Floating Liquid Glass Navigation Capsule (shown unless in auth screen, full-screen workout session or routine creation)
            if (floatingNavigationVisible) {
                val activeDestination = when (activePrimary) {
                    SprintRoute.Home -> SprintDestination.Home
                    SprintRoute.Health -> SprintDestination.Health
                    SprintRoute.Training -> SprintDestination.Training
                    SprintRoute.Trends -> SprintDestination.Trends
                    else -> SprintDestination.Home
                }

                SprintFluidNavigationBar(
                    selected = activeDestination,
                    onSelect = { destination ->
                        navigate(when (destination) {
                            SprintDestination.Home -> SprintRoute.Home
                            SprintDestination.Health -> SprintRoute.Health
                            SprintDestination.Training -> SprintRoute.Training
                            SprintDestination.Trends -> SprintRoute.Trends
                        })
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                        .padding(bottom = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun DestinationShell(route: SprintRoute, onBack: () -> Unit, onDataSources: (() -> Unit)? = null) {
    Column(
        Modifier
            .fillMaxSize()
            .background(SprintTheme.colors.background)
            .padding(SprintTheme.spacing.screenHorizontalCompact)
            .padding(bottom = com.sprint.health.ui.components.rememberBottomBarClearance()),
        verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space16)
    ) {
        Text(
            route.name,
            Modifier.semantics { heading() },
            style = SprintTheme.typography.screenTitle,
            color = SprintTheme.colors.textPrimary
        )
        Text(
            "This section is not connected to health data yet.",
            style = SprintTheme.typography.body,
            color = SprintTheme.colors.textSecondary
        )
        if (onDataSources != null) SprintSecondaryButton("Data sources", onDataSources)
        if (route.ordinal > SprintRoute.Trends.ordinal) SprintTextAction("Back", onBack)
    }
}
