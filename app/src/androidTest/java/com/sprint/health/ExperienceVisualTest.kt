package com.sprint.health

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.sprint.health.data.health.ownership.*
import com.sprint.health.feature.auth.*
import com.sprint.health.feature.health.HealthOwnershipControls
import com.sprint.health.ui.theme.SprintTheme
import java.io.File
import org.junit.Rule
import org.junit.Test

/** Real Compose surfaces, synthetic states; not physical-provider or Auth end-to-end evidence. */
class ExperienceVisualTest {
    @get:Rule val compose=createComposeRule()
    private fun capture(name:String) {
        compose.waitForIdle()
        val context=ApplicationProvider.getApplicationContext<Context>()
        val dir=File(context.getExternalFilesDir(null),"phase-5b/gallery").apply { mkdirs() }
        android.os.SystemClock.sleep(300) // Platform dialog windows animate independently of the Compose test clock.
        val bitmap=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(dir,"$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
    }
    @Test fun authenticationAndOwnershipInBothAppearancesAndLargeFonts() {
        var dark by mutableStateOf(true)
        var route by mutableStateOf("welcome")
        var scale by mutableFloatStateOf(1f)
        compose.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,scale)) {
                SprintTheme(darkTheme=dark) { Surface(Modifier.fillMaxSize()) {
                    when(route) {
                        "welcome" -> WelcomeScreen({},{},{},{})
                        "login" -> LoginScreen({_,_->},{},{},{})
                        "register" -> RegisterScreen({_,_->},{},{})
                        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                            HealthOwnershipControls(
                                mapOf(DeviceHealthProvider.HealthConnect to if(route=="conflict") HealthOwnershipState.TransferRequired else HealthOwnershipState.AuthorizationRequired,
                                    DeviceHealthProvider.PhoneRecording to HealthOwnershipState.TransitionPending),
                                onAuthorize={_,_->},onDisconnect={_,_->},onRetryStop={},onDiscardLegacy={}
                            )
                        }
                    }
                } }
            }
        }
        for (appearance in listOf("dark","light")) {
            compose.runOnIdle { dark=appearance=="dark";scale=1f }
            for(screen in listOf("welcome","login","register","consent","conflict")) {
                compose.runOnIdle { route=screen };capture("$appearance-$screen")
            }
            compose.runOnIdle { route="consent" }
            compose.onAllNodesWithText("Authorize new activity")[0].performScrollTo().performClick()
            capture("$appearance-consent-confirmation")
            compose.onNodeWithText("Cancel").performClick()
            compose.onNodeWithText("Stop without saving remainder").performScrollTo().performClick()
            capture("$appearance-recording-discard-confirmation")
            compose.onNodeWithText("Cancel").performClick()
            compose.runOnIdle { scale=2f;route="login" };capture("$appearance-login-font-2")
            compose.runOnIdle { route="conflict" };capture("$appearance-conflict-font-2")
        }
    }
}
