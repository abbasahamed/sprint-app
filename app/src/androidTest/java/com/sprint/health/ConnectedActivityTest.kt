package com.sprint.health

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import com.sprint.health.data.health.HealthAvailability
import com.sprint.health.data.health.StepAggregate
import com.sprint.health.data.health.StepGateway
import com.sprint.health.data.health.StepWindow
import com.sprint.health.data.health.ownership.*
import org.junit.Before
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The real app routes and permission transitions with fake provider I/O. */
class ConnectedActivityTest {
    @get:Rule val compose = createEmptyComposeRule()

    private class Gateway : StepGateway {
        var granted = false
        var count: Long? = null
        override fun availability() = HealthAvailability.Available
        override fun phoneRecordingSupported() = false
        override suspend fun hasReadPermission() = granted
        override suspend fun aggregate(window: StepWindow): StepAggregate? {
            val day = window.start.atZone(ZoneId.systemDefault()).toLocalDate()
            return count?.let { StepAggregate(if (day == LocalDate.now()) it else 900L) }
        }
    }

    @Before fun ownership() {
        ConnectedTestActivity.ownershipForTest=HealthOwnershipRegistry(object:OwnershipStorage {
            private var data=emptyMap<DeviceHealthProvider,ProviderBinding>()
            override fun load()=data
            override fun save(bindings:Map<DeviceHealthProvider,ProviderBinding>){data=bindings}
        })
    }
    @After fun clearFake() {
        ConnectedTestActivity.ownershipForTest = null
        ConnectedTestActivity.gatewayForTest = null
        ConnectedTestActivity.requestForTest = null
    }

    @Test fun connectRationaleAndDenial() {
        val gateway = Gateway()
        ConnectedTestActivity.gatewayForTest = gateway
        ConnectedTestActivity.requestForTest = { false }
        ActivityScenario.launch(ConnectedTestActivity::class.java).use {
            compose.onNodeWithText("Demo").assertDoesNotExist()
            compose.onNodeWithText("Connect Health Connect").performScrollTo().performClick()
            compose.onNodeWithText("Continue").performClick()
            compose.onNodeWithText("Use from now").performClick()
            compose.onNodeWithText("Open Health Connect settings").assertExists()
            compose.onNodeWithContentDescription("8,432 steps.", substring = true).assertDoesNotExist()
        }
    }

    @Test fun sharedReadingsAndRevocationAcrossHealthScreens() {
        // This test explicitly authorizes its synthetic historical fixture.
        // Granted Android permission alone is covered as a negative regression.
        val gateway = Gateway()
        ConnectedTestActivity.gatewayForTest = gateway
        ConnectedTestActivity.requestForTest = {
            gateway.granted = true
            true
        }
        ActivityScenario.launch(ConnectedTestActivity::class.java).use { scenario ->
            scenario.onActivity { ConnectedTestActivity.ownershipForTest!!.authorizeRecentHistory(DeviceHealthOwnership.owner(null)) }
            compose.onNodeWithText("Connect Health Connect").performScrollTo().performClick()
            compose.onNodeWithText("Continue").performClick()
            compose.onNodeWithText("No step records yet. Connect a recording source in Health Connect.").assertExists()

            scenario.onActivity { gateway.count = 10_500L }
            compose.onNodeWithText("Refresh steps").performScrollTo().performClick()
            compose.onNodeWithContentDescription("10,500 steps.", substring = true).assertExists()
            compose.onNodeWithContentDescription("Health").performClick()
            compose.onNodeWithText("10,500", useUnmergedTree = true).assertExists()
            compose.onNodeWithText("Steps").performScrollTo().performClick()
            compose.onNodeWithText("Activity & Movement").assertExists()
            compose.onNodeWithText("Week").performClick()
            compose.onNodeWithContentDescription("Previous week").performClick()
            compose.onNodeWithText("6,300", useUnmergedTree = true).assertExists()
            compose.onNodeWithContentDescription("Today").performClick()
            compose.onNodeWithContentDescription("10,500 steps.", substring = true).assertExists()
            compose.onNodeWithContentDescription("Trends").performClick()
            compose.onNodeWithText("Best day", useUnmergedTree = true).assertExists()
            compose.onNodeWithContentDescription("Today").performClick()
            compose.onRoot().performTouchInput { swipeUp() }
            compose.onNodeWithText("Active days").performClick()
            compose.onNodeWithText("Weekly active days").assertExists()

            scenario.moveToState(Lifecycle.State.CREATED)
            gateway.granted = false
            scenario.moveToState(Lifecycle.State.RESUMED)
            compose.onNodeWithText("Open Health Connect settings").assertExists()
            compose.onNodeWithContentDescription("Today").performClick()
            compose.onNodeWithContentDescription("10,500 steps.", substring = true).assertDoesNotExist()
        }
    }
}
