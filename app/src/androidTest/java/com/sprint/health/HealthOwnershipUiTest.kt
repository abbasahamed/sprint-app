package com.sprint.health

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.sprint.health.data.health.ownership.*
import com.sprint.health.feature.health.HealthOwnershipControls
import com.sprint.health.ui.theme.SprintTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import java.io.File

class HealthOwnershipUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun requiredAuthorizationIsSeparateAndConfirmationIsExplicit() {
        var requests = 0
        compose.setContent {
            SprintTheme {
                Surface {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        HealthOwnershipControls(
                            DeviceHealthProvider.entries.associateWith { HealthOwnershipState.AuthorizationRequired },
                            onAuthorize = { p, h ->
                                assertEquals(DeviceHealthProvider.HealthConnect, p)
                                assertFalse(h)
                                requests++
                            },
                            onDisconnect = { _, _ -> },
                            onRetryStop = {},
                            onDiscardLegacy = {}
                        )
                    }
                }
            }
        }
        compose.onAllNodesWithText("Authorize new activity")[0].performClick()
        assertEquals(0, requests)
        compose.onNodeWithText("Confirm").performClick()
        compose.runOnIdle { assertEquals(1, requests) }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.filesDir, "ownership-controls.png")
        file.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun conflictDisclosesNoIdentityAndOffersNoAutomaticTransfer() {
        compose.setContent {
            SprintTheme {
                HealthOwnershipControls(
                    DeviceHealthProvider.entries.associateWith { HealthOwnershipState.TransferRequired },
                    onAuthorize = { _, _ -> fail() },
                    onDisconnect = { _, _ -> fail() },
                    onRetryStop = { fail() },
                    onDiscardLegacy = { fail() }
                )
            }
        }
        compose.onNodeWithText("Authorize new activity").assertDoesNotExist()
        compose.onAllNodesWithText("This health source is connected to another Sprint account on this device.", substring = true).assertCountEquals(2)
    }

    @Test
    fun historicalCoverageRequestRequiresExplicitConfirmation() {
        var historicalCalls = 0
        compose.setContent {
            SprintTheme {
                Surface {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        HealthOwnershipControls(
                            states = mapOf(
                                DeviceHealthProvider.HealthConnect to HealthOwnershipState.AuthorizationRequired,
                                DeviceHealthProvider.PhoneRecording to HealthOwnershipState.AuthorizationRequired
                            ),
                            onAuthorize = { p, historical ->
                                assertEquals(DeviceHealthProvider.HealthConnect, p)
                                assertTrue(historical)
                                historicalCalls++
                            },
                            onDisconnect = { _, _ -> },
                            onRetryStop = {},
                            onDiscardLegacy = {}
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Request historical coverage").performClick()
        assertEquals(0, historicalCalls)
        compose.onNodeWithText("Confirm").performClick()
        compose.runOnIdle { assertEquals(1, historicalCalls) }
    }

    @Test
    fun transitionPendingProvidesRetryAndDestructiveDiscardConfirmation() {
        var retryStopCalls = 0
        var discardRemainderCalls = 0
        compose.setContent {
            SprintTheme {
                Surface {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        HealthOwnershipControls(
                            states = mapOf(
                                DeviceHealthProvider.HealthConnect to HealthOwnershipState.AccountUnavailable,
                                DeviceHealthProvider.PhoneRecording to HealthOwnershipState.TransitionPending
                            ),
                            onAuthorize = { _, _ -> },
                            onDisconnect = { _, _ -> },
                            onRetryStop = { discard ->
                                if (discard) discardRemainderCalls++ else retryStopCalls++
                            },
                            onDiscardLegacy = {}
                        )
                    }
                }
            }
        }
        // Direct retry click
        compose.onNodeWithText("Retry saving and stopping").performClick()
        assertEquals(1, retryStopCalls)

        // Destructive discard click shows dialog
        compose.onNodeWithText("Stop without saving remainder").performClick()
        assertEquals(0, discardRemainderCalls)
        compose.onNodeWithText("Discard & stop").performClick()
        compose.runOnIdle { assertEquals(1, discardRemainderCalls) }
    }

    @Test
    fun revocationAndReleaseBindingRequiresConfirmation() {
        var releaseCalls = 0
        compose.setContent {
            SprintTheme {
                Surface {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        HealthOwnershipControls(
                            states = mapOf(
                                DeviceHealthProvider.HealthConnect to HealthOwnershipState.Revoked,
                                DeviceHealthProvider.PhoneRecording to HealthOwnershipState.Revoked
                            ),
                            onAuthorize = { _, _ -> },
                            onDisconnect = { p, release ->
                                if (release) releaseCalls++
                            },
                            onRetryStop = {},
                            onDiscardLegacy = {}
                        )
                    }
                }
            }
        }
        compose.onAllNodesWithText("Release ownership binding")[0].performClick()
        assertEquals(0, releaseCalls)
        compose.onNodeWithText("Confirm").performClick()
        compose.runOnIdle { assertEquals(1, releaseCalls) }
    }

    @Test
    fun migrationRequiredOffersDisclosedLegacyResolution() {
        var legacyCalls = 0
        compose.setContent {
            SprintTheme {
                Surface {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        HealthOwnershipControls(
                            states = mapOf(
                                DeviceHealthProvider.HealthConnect to HealthOwnershipState.AccountUnavailable,
                                DeviceHealthProvider.PhoneRecording to HealthOwnershipState.MigrationRequired
                            ),
                            onAuthorize = { _, _ -> },
                            onDisconnect = { _, _ -> },
                            onRetryStop = {},
                            onDiscardLegacy = { legacyCalls++ }
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Resolve old subscription").performClick()
        assertEquals(0, legacyCalls)
        compose.onNodeWithText("Confirm").performClick()
        compose.runOnIdle { assertEquals(1, legacyCalls) }
    }
}
