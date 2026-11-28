package com.sprint.health

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sprint.health.data.health.*
import com.sprint.health.data.health.ownership.*
import com.sprint.health.feature.health.DataSourcesScreen
import com.sprint.health.feature.health.HealthOwnershipControls
import com.sprint.health.feature.health.LocalRecordingStatus
import com.sprint.health.feature.onboarding.ActivitySourceStepContent
import com.sprint.health.feature.onboarding.OnboardingStep
import com.sprint.health.feature.onboarding.OnboardingUiState
import com.sprint.health.feature.today.TodayDataProviderImpl
import com.sprint.health.feature.today.TodayMeasurements
import com.sprint.health.feature.today.TodayScreen
import com.sprint.health.feature.today.TodayUiState
import com.sprint.health.feature.trends.TrendsScreen
import com.sprint.health.feature.trends.TrendsViewModel
import com.sprint.health.ui.theme.SprintTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class Phase4Package4ScreenshotsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        uiAutomation.executeShellCommand("mkdir -p /sdcard/Download/phase-4-package-4").close()
        uiAutomation.executeShellCommand("chmod -R 777 /sdcard/Download/phase-4-package-4").close()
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
        Thread.sleep(600)
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val bitmap = uiAutomation.takeScreenshot()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val localFile = File(context.cacheDir, "$name.png")
        FileOutputStream(localFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val pfd = uiAutomation.executeShellCommand("cp ${localFile.absolutePath} /sdcard/Download/phase-4-package-4/$name.png")
        pfd.close()
        Thread.sleep(200)
    }

    @Test
    fun captureAllPhase4Package4Screenshots() {
        var screenState by mutableStateOf("01_datasources_dark")
        var darkTheme by mutableStateOf(true)

        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val now = Instant.now()

        val sampleHcHistory = StepHistory(
            today = today,
            zone = zone,
            access = StepAccess.Granted,
            days = mapOf(today to StepMeasurement.Recorded(8420L, StepSource.HealthConnect, updatedAt = now))
        )
        val samplePhoneHistory = StepHistory(
            today = today,
            zone = zone,
            access = StepAccess.Granted,
            days = mapOf(today to StepMeasurement.Recorded(8420L, StepSource.SprintPhone, updatedAt = now, coverageMayBeLimited = false))
        )
        val sampleHealthHistory = HealthHistory(
            today = today,
            zone = zone,
            distanceAccess = MetricAccess.Granted,
            energyAccess = MetricAccess.Granted,
            exerciseAccess = MetricAccess.Granted,
            sleepAccess = MetricAccess.Granted
        )
        val sampleRecorder = LocalRecordingState(
            status = RecordingStatus.Active,
            capability = LocalCapability.Ready,
            lastSuccessfulQuery = now
        )
        val sampleTrendsViewModel = TrendsViewModel(TodayDataProviderImpl())

        compose.setContent {
            SprintTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = SprintTheme.colors.background
                ) {
                    when (screenState) {
                        "01_datasources_dark", "02_datasources_light" -> {
                            DataSourcesScreen(
                                connected = sampleHcHistory,
                                lastConnectedQuery = now,
                                hardwareSensorPresent = true,
                                nativePhoneSupported = true,
                                phone = samplePhoneHistory,
                                recorder = sampleRecorder,
                                mode = StepSourceMode.Connected,
                                healthMeasurements = sampleHealthHistory,
                                onBack = {},
                                onConnectedPermission = {},
                                onConnectedSettings = {},
                                onProviderUpdate = {},
                                onRecordingPermission = {},
                                onStart = {},
                                onStop = {},
                                onConnectedMode = {},
                                onPhoneMode = {},
                                onRefresh = {},
                                ownershipControls = {
                                    HealthOwnershipControls(
                                        states = mapOf(
                                            DeviceHealthProvider.HealthConnect to HealthOwnershipState.Authorized(false, now.minusSeconds(3600)),
                                            DeviceHealthProvider.PhoneRecording to HealthOwnershipState.RecordingActive(now.minusSeconds(1800))
                                        ),
                                        onAuthorize = { _, _ -> },
                                        onDisconnect = { _, _ -> },
                                        onRetryStop = {},
                                        onDiscardLegacy = {}
                                    )
                                }
                            )
                        }

                        "03_health_connect_auth_required" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(SprintTheme.spacing.space16)
                            ) {
                                HealthOwnershipControls(
                                    states = mapOf(
                                        DeviceHealthProvider.HealthConnect to HealthOwnershipState.AuthorizationRequired,
                                        DeviceHealthProvider.PhoneRecording to HealthOwnershipState.AuthorizationRequired
                                    ),
                                    onAuthorize = { _, _ -> },
                                    onDisconnect = { _, _ -> },
                                    onRetryStop = {},
                                    onDiscardLegacy = {}
                                )
                            }
                        }

                        "04_historical_consent_choices" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(SprintTheme.spacing.space16)
                            ) {
                                HealthOwnershipControls(
                                    states = mapOf(
                                        DeviceHealthProvider.HealthConnect to HealthOwnershipState.AuthorizationRequired,
                                        DeviceHealthProvider.PhoneRecording to HealthOwnershipState.AuthorizationRequired
                                    ),
                                    onAuthorize = { _, _ -> },
                                    onDisconnect = { _, _ -> },
                                    onRetryStop = {},
                                    onDiscardLegacy = {}
                                )
                            }
                        }

                        "05_android_permission_required" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(SprintTheme.spacing.space16)
                            ) {
                                HealthOwnershipControls(
                                    states = mapOf(
                                        DeviceHealthProvider.HealthConnect to HealthOwnershipState.PermissionMissing,
                                        DeviceHealthProvider.PhoneRecording to HealthOwnershipState.PermissionMissing
                                    ),
                                    onAuthorize = { _, _ -> },
                                    onDisconnect = { _, _ -> },
                                    onRetryStop = {},
                                    onDiscardLegacy = {}
                                )
                            }
                        }

                        "06_source_connected" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(SprintTheme.spacing.space16)
                            ) {
                                HealthOwnershipControls(
                                    states = mapOf(
                                        DeviceHealthProvider.HealthConnect to HealthOwnershipState.Authorized(false, now.minusSeconds(7200)),
                                        DeviceHealthProvider.PhoneRecording to HealthOwnershipState.RecordingActive(now.minusSeconds(3600))
                                    ),
                                    onAuthorize = { _, _ -> },
                                    onDisconnect = { _, _ -> },
                                    onRetryStop = {},
                                    onDiscardLegacy = {}
                                )
                            }
                        }

                        "07_ownership_conflict" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(SprintTheme.spacing.space16)
                            ) {
                                HealthOwnershipControls(
                                    states = mapOf(
                                        DeviceHealthProvider.HealthConnect to HealthOwnershipState.TransferRequired,
                                        DeviceHealthProvider.PhoneRecording to HealthOwnershipState.TransferRequired
                                    ),
                                    onAuthorize = { _, _ -> },
                                    onDisconnect = { _, _ -> },
                                    onRetryStop = {},
                                    onDiscardLegacy = {}
                                )
                            }
                        }

                        "08_phone_recording_unsupported" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(SprintTheme.spacing.space16)
                            ) {
                                HealthOwnershipControls(
                                    states = mapOf(
                                        DeviceHealthProvider.HealthConnect to HealthOwnershipState.Authorized(false, now),
                                        DeviceHealthProvider.PhoneRecording to HealthOwnershipState.Unsupported
                                    ),
                                    onAuthorize = { _, _ -> },
                                    onDisconnect = { _, _ -> },
                                    onRetryStop = {},
                                    onDiscardLegacy = {}
                                )
                            }
                        }

                        "09_phone_recording_recovery_required" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(SprintTheme.spacing.space16)
                            ) {
                                HealthOwnershipControls(
                                    states = mapOf(
                                        DeviceHealthProvider.HealthConnect to HealthOwnershipState.AccountUnavailable,
                                        DeviceHealthProvider.PhoneRecording to HealthOwnershipState.TransitionPending
                                    ),
                                    onAuthorize = { _, _ -> },
                                    onDisconnect = { _, _ -> },
                                    onRetryStop = {},
                                    onDiscardLegacy = {}
                                )
                            }
                        }

                        "10_unsaved_discard_confirmation" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(SprintTheme.spacing.space16)
                            ) {
                                HealthOwnershipControls(
                                    states = mapOf(
                                        DeviceHealthProvider.HealthConnect to HealthOwnershipState.AccountUnavailable,
                                        DeviceHealthProvider.PhoneRecording to HealthOwnershipState.TransitionPending
                                    ),
                                    onAuthorize = { _, _ -> },
                                    onDisconnect = { _, _ -> },
                                    onRetryStop = {},
                                    onDiscardLegacy = {}
                                )
                            }
                        }

                        "11_source_revoked" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(SprintTheme.spacing.space16)
                            ) {
                                HealthOwnershipControls(
                                    states = mapOf(
                                        DeviceHealthProvider.HealthConnect to HealthOwnershipState.Revoked,
                                        DeviceHealthProvider.PhoneRecording to HealthOwnershipState.Revoked
                                    ),
                                    onAuthorize = { _, _ -> },
                                    onDisconnect = { _, _ -> },
                                    onRetryStop = {},
                                    onDiscardLegacy = {}
                                )
                            }
                        }

                        "12_onboarding_source_selection" -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(SprintTheme.spacing.space16)
                            ) {
                                ActivitySourceStepContent(
                                    uiState = OnboardingUiState(
                                        currentStep = OnboardingStep.ActivitySource,
                                        selectedSource = "HEALTH_CONNECT"
                                    ),
                                    onSelectSource = {}
                                )
                            }
                        }

                        "13_home_unavailable_activity" -> {
                            val emptyMeasurements = TodayMeasurements(
                                steps = null,
                                stepState = com.sprint.health.ui.components.SprintMetricDisplay.Unavailable.Missing,
                                hydrationMl = 1250,
                                weightKg = 74.5
                            )
                            val emptyTodayState = TodayUiState(
                                today = today,
                                selectedDate = today,
                                weekStart = today.minusDays(today.dayOfWeek.value.toLong() - 1),
                                measurements = emptyMeasurements,
                                weekSteps = emptyMap()
                            )
                            TodayScreen(
                                state = emptyTodayState,
                                isDevelopment = false,
                                onDate = {},
                                onPreviousWeek = {},
                                onNextWeek = {},
                                onToday = {},
                                onNavigate = {},
                                onSaveGoal = { true },
                                onAddHydration = {},
                                displayName = "Athlete"
                            )
                        }

                        "14_steps_partial_coverage" -> {
                            val partialPhoneHistory = StepHistory(
                                today = today,
                                zone = zone,
                                access = StepAccess.Granted,
                                days = mapOf(
                                    today to StepMeasurement.Recorded(4250L, StepSource.SprintPhone, updatedAt = now, coverageMayBeLimited = true)
                                )
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(SprintTheme.spacing.space24),
                                verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space16)
                            ) {
                                androidx.compose.material3.Text(
                                    text = "Step History Coverage",
                                    style = SprintTheme.typography.screenTitle,
                                    color = SprintTheme.colors.textPrimary
                                )
                                LocalRecordingStatus(
                                    history = partialPhoneHistory,
                                    date = today,
                                    recorder = sampleRecorder
                                )
                                androidx.compose.material3.Text(
                                    text = "Steps are recorded only for authorized intervals. Missing or disjoint intervals are not estimated or padded with zeros.",
                                    style = SprintTheme.typography.body,
                                    color = SprintTheme.colors.textSecondary
                                )
                            }
                        }

                        "15_trends_ownership_state" -> {
                            TrendsScreen(
                                viewModel = sampleTrendsViewModel,
                                onProfileClick = {}
                            )
                        }
                    }
                }
            }
        }

        // 1. Data sources dark theme
        compose.runOnIdle {
            screenState = "01_datasources_dark"
            darkTheme = true
        }
        capture("01_datasources_dark")

        // 2. Data sources light theme
        compose.runOnIdle {
            screenState = "02_datasources_light"
            darkTheme = false
        }
        capture("02_datasources_light")

        // Restore dark theme
        compose.runOnIdle {
            screenState = "03_health_connect_auth_required"
            darkTheme = true
        }

        // 3. Health Connect authorization required
        capture("03_health_connect_auth_required")

        // 4. Historical consent choices
        compose.runOnIdle {
            screenState = "04_historical_consent_choices"
        }
        compose.waitForIdle()
        try {
            compose.onNodeWithText("Request historical coverage").performClick()
        } catch (_: Exception) {}
        capture("04_historical_consent_choices")
        try {
            compose.onNodeWithText("Cancel").performClick()
        } catch (_: Exception) {}

        // 5. Android permission required
        compose.runOnIdle {
            screenState = "05_android_permission_required"
        }
        capture("05_android_permission_required")

        // 6. Source connected / authorized
        compose.runOnIdle {
            screenState = "06_source_connected"
        }
        capture("06_source_connected")

        // 7. Ownership conflict
        compose.runOnIdle {
            screenState = "07_ownership_conflict"
        }
        capture("07_ownership_conflict")

        // 8. Phone recording unsupported
        compose.runOnIdle {
            screenState = "08_phone_recording_unsupported"
        }
        capture("08_phone_recording_unsupported")

        // 9. Phone recording recovery required
        compose.runOnIdle {
            screenState = "09_phone_recording_recovery_required"
        }
        capture("09_phone_recording_recovery_required")

        // 10. Unsaved discard confirmation dialog
        compose.runOnIdle {
            screenState = "10_unsaved_discard_confirmation"
        }
        compose.waitForIdle()
        try {
            compose.onNodeWithText("Stop without saving remainder").performClick()
        } catch (_: Exception) {}
        capture("10_unsaved_discard_confirmation")
        try {
            compose.onNodeWithText("Cancel").performClick()
        } catch (_: Exception) {}

        // 11. Source revoked
        compose.runOnIdle {
            screenState = "11_source_revoked"
        }
        capture("11_source_revoked")

        // 12. Onboarding source selection
        compose.runOnIdle {
            screenState = "12_onboarding_source_selection"
        }
        capture("12_onboarding_source_selection")

        // 13. Home with unavailable activity
        compose.runOnIdle {
            screenState = "13_home_unavailable_activity"
        }
        capture("13_home_unavailable_activity")

        // 14. Steps with partial coverage
        compose.runOnIdle {
            screenState = "14_steps_partial_coverage"
        }
        capture("14_steps_partial_coverage")

        // 15. Trends ownership state
        compose.runOnIdle {
            screenState = "15_trends_ownership_state"
        }
        capture("15_trends_ownership_state")
    }
}
