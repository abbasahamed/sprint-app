package com.sprint.health

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.sprint.health.feature.onboarding.*
import com.sprint.health.ui.theme.SprintTheme
import java.io.File
import org.junit.Rule
import org.junit.Test

/** Renders blank onboarding state; no profile, account or database writes. */
class OnboardingFidelityTest {
    @get:Rule val compose = createComposeRule()
    @Test fun captureBlankOnboardingStepsInBothThemes() {
        var step by mutableIntStateOf(0)
        var dark by mutableStateOf(true)
        val state = OnboardingUiState()
        compose.setContent {
            SprintTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
                        when (step) {
                            0 -> PersonalDetailsStepContent(state, {}, { _, _, _ -> })
                            1 -> BodyMeasurementsStepContent(state, {}, { _, _, _ -> }, { _, _ -> })
                            2 -> FitnessGoalsStepContent(state, {})
                            3 -> TargetsStepContent(state, {}, {}, {})
                            4 -> ActivitySourceStepContent(state, {})
                            else -> ReviewStepContent(state, {})
                        }
                    }
                }
            }
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val label = InstrumentationRegistry.getArguments().getString("captureLabel", "normal")
        val names = listOf("personal", "body", "goals", "targets", "source", "review")
        for (appearance in listOf("dark", "light")) {
            for (index in names.indices) {
                compose.runOnIdle { dark = appearance == "dark"; step = index }
                compose.waitForIdle()
                val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "phase-210-fidelity/onboarding-$label").apply { mkdirs() }
                File(dir, "$appearance-${names[index]}.png").outputStream().use {
                    instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        }
    }
}
