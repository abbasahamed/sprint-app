package com.sprint.health

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sprint.health.data.health.ownership.DeviceHealthProvider
import com.sprint.health.data.health.ownership.HealthOwnershipState
import com.sprint.health.feature.health.HealthOwnershipControls
import com.sprint.health.feature.health.HealthScreen
import com.sprint.health.feature.health.StepSourceAttribution
import com.sprint.health.feature.today.TodayMeasurements
import com.sprint.health.feature.today.TodayUiState
import com.sprint.health.ui.components.SprintMetricDisplay
import com.sprint.health.ui.theme.SprintTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Evidence capture for the final UI/UX refinement using synthetic state only. Images are written to
 * the device's Download folder and pulled outside Git; nothing here asserts visual pixels.
 */
@RunWith(AndroidJUnit4::class)
class FinalUiRefinementScreenshotsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(500)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        // The shell captures straight to shared storage; drain each command so it completes.
        fun run(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }
        run("mkdir -p /sdcard/Download/final-ui-ux")
        run("screencap -p /sdcard/Download/final-ui-ux/$name.png")
    }

    @Test
    fun captureAttributionAndPermissionRecovery() {
        var dark by mutableStateOf(true)
        var scene by mutableStateOf("health-phone")
        val day = LocalDate.of(2026, 11, 28)
        val phoneState = TodayUiState(
            today = day, weekStart = day.minusDays(6), weekSteps = mapOf(day to 562L),
            measurements = TodayMeasurements(
                steps = 562, stepState = SprintMetricDisplay.Reading(""), goal = 10_000,
                stepSource = StepSourceAttribution.SprintPhone, stepCoverageMayBeLimited = true
            )
        )
        compose.setContent {
            SprintTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = SprintTheme.colors.background) {
                    when (scene) {
                        "health-phone" -> HealthScreen(onNavigate = {}, onProfileClick = {}, state = phoneState)
                        else -> Column(
                            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                                .padding(SprintTheme.spacing.screenHorizontalCompact)
                        ) {
                            HealthOwnershipControls(
                                states = mapOf(DeviceHealthProvider.PhoneRecording to HealthOwnershipState.PermissionMissing),
                                onAuthorize = { _, _ -> }, onDisconnect = { _, _ -> }, onRetryStop = {}, onDiscardLegacy = {},
                                onRequestPermission = {}
                            )
                        }
                    }
                }
            }
        }
        listOf(true to "dark", false to "light").forEach { (isDark, name) ->
            dark = isDark
            scene = "health-phone"; capture("health_phone_source_$name")
            scene = "ownership"; capture("ownership_permission_missing_$name")
        }
    }
}
