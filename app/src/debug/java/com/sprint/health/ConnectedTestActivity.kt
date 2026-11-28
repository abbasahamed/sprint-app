package com.sprint.health

import com.sprint.health.data.health.StepGateway

/** Non-exported debug activity used by instrumentation to substitute platform I/O. */
class ConnectedTestActivity : MainActivity() {
    override fun usesTestAccountCoordinator() = true
    override fun createAccountCoordinator()=com.sprint.health.data.account.AccountScopeCoordinator(applicationContext,syncService,providedHealthOwnership=ownershipForTest)
    override fun stepGateway(): StepGateway = checkNotNull(gatewayForTest)

    override fun launchStepPermissionRequest() {
        onStepPermissionResult(checkNotNull(requestForTest).invoke())
    }

    override fun isDemoOrTestMode(): Boolean = true

    companion object {
        var ownershipForTest: com.sprint.health.data.health.ownership.HealthOwnershipRegistry? = null
        var gatewayForTest: StepGateway? = null
        var requestForTest: (() -> Boolean)? = null
    }
}
