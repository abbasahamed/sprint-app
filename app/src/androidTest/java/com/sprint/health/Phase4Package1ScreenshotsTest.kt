package com.sprint.health

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sprint.health.data.auth.AuthSession
import com.sprint.health.data.auth.UserProfile
import com.sprint.health.feature.auth.*
import com.sprint.health.feature.profile.ProfileScreen
import com.sprint.health.ui.theme.SprintTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class Phase4Package1ScreenshotsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        uiAutomation.executeShellCommand("mkdir -p /sdcard/Download/phase-4-package-1").close()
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
        val dir = File(context.getExternalFilesDir(null), "phase-4-package-1").apply { mkdirs() }
        val localFile = File(dir, "$name.png")
        FileOutputStream(localFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        try {
            val downloadDir = File("/sdcard/Download/phase-4-package-1").apply { mkdirs() }
            val downloadFile = File(downloadDir, "$name.png")
            FileOutputStream(downloadFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (_: Exception) {}
        Thread.sleep(300)
    }

    @Test
    fun captureAllPhase4Package1Screenshots() {
        var screenState by mutableStateOf("01-welcome")

        compose.setContent {
            SprintTheme {
                when (screenState) {
                    "01-welcome" -> WelcomeScreen(
                        onNavigateToRegister = {},
                        onNavigateToLogin = {},
                        onGoogleSignIn = {},
                        onContinueAsGuest = {},
                        isConfigurationRequired = false
                    )
                    "02-register" -> RegisterScreen(
                        onRegister = { _, _ -> },
                        onNavigateToLogin = {},
                        onBack = {},
                        isLoading = false
                    )
                    "03-login" -> LoginScreen(
                        onLogin = { _, _ -> },
                        onNavigateToRegister = {},
                        onNavigateToForgotPassword = {},
                        onBack = {},
                        isLoading = false
                    )
                    "04-check-email" -> CheckEmailScreen(
                        email = "athlete@sprint-health.org",
                        onResendEmail = {},
                        onBackToLogin = {}
                    )
                    "05-forgot-password" -> ForgotPasswordScreen(
                        onRequestReset = {},
                        onBackToLogin = {},
                        isLoading = false
                    )
                    "06-reset-password" -> ResetPasswordScreen(
                        onResetPassword = {},
                        onCancel = {},
                        isLoading = false
                    )
                    "07-config-required" -> WelcomeScreen(
                        onNavigateToRegister = {},
                        onNavigateToLogin = {},
                        onGoogleSignIn = {},
                        onContinueAsGuest = {},
                        isConfigurationRequired = true
                    )
                    "08-onboarding" -> OnboardingBoundaryScreen(
                        profile = UserProfile(
                            id = "00000000-0000-0000-0000-000000000001",
                            displayName = "Alex Rivera",
                            preferredUnits = "METRIC",
                            onboardingCompleted = false
                        ),
                        onCompleteOnboarding = {},
                        onSignOut = {}
                    )
                    "09-profile" -> ProfileScreen(
                        session = AuthSession(
                            userId = "00000000-0000-0000-0000-000000000001",
                            email = "alex.rivera@sprint-health.org",
                            accessToken = "mock_access_token_123",
                            refreshToken = "mock_refresh_token_123",
                            expiresAtEpochSeconds = (System.currentTimeMillis() / 1000) + 3600
                        ),
                        profile = UserProfile(
                            id = "00000000-0000-0000-0000-000000000001",
                            displayName = "Alex Rivera",
                            preferredUnits = "METRIC",
                            onboardingCompleted = true
                        ),
                        isGuest = false,
                        onBack = {},
                        onNavigateToDataSources = {},
                        onSignOut = {},
                        onSignIn = {}
                    )
                    "10-porcelain" -> WelcomeScreen(
                        onNavigateToRegister = {},
                        onNavigateToLogin = {},
                        onGoogleSignIn = {},
                        onContinueAsGuest = {},
                        isConfigurationRequired = false
                    )
                }
            }
        }

        // 01 - Welcome Screen
        screenState = "01-welcome"
        capture("01-welcome-screen")

        // 02 - Email Registration Screen
        screenState = "02-register"
        capture("02-email-registration")

        // 03 - Email Login Screen
        screenState = "03-login"
        capture("03-email-login")

        // 04 - Check Email Verification Screen
        screenState = "04-check-email"
        capture("04-check-email-verification")

        // 05 - Forgot Password Screen
        screenState = "05-forgot-password"
        capture("05-forgot-password")

        // 06 - Reset Password Screen
        screenState = "06-reset-password"
        capture("06-reset-password")

        // 07 - Configuration Required Screen
        screenState = "07-config-required"
        capture("07-configuration-required")

        // 08 - Onboarding Boundary Screen
        screenState = "08-onboarding"
        capture("08-onboarding-boundary")

        // 09 - Profile & Account Section
        screenState = "09-profile"
        capture("09-profile-account-section")

        // 10 - Porcelain Light Theme
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night no")
            .close()
        Thread.sleep(600)
        screenState = "10-porcelain"
        capture("10-porcelain-light-theme")
    }
}
