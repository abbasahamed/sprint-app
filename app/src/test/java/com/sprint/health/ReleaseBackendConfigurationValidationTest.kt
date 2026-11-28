package com.sprint.health

import com.sprint.health.data.auth.HostedBackendValidator
import com.sprint.health.data.auth.SupabaseConfig
import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

class ReleaseBackendConfigurationValidationTest {
    private val productionOrigin = "https://production.example.invalid"
    private val stagingOrigin = "https://staging.example.invalid"

    private fun validate(mode: String, origin: String, key: String, approval: String = when (mode) {
        "production" -> productionOrigin
        "staging" -> stagingOrigin
        else -> ""
    }) = HostedBackendValidator.validate(mode, approval, origin, key)

    @Test fun missingOrInvalidDownstreamApprovalCannotEnableHostedMode() {
        val key = publishable()
        assertThrows(IllegalArgumentException::class.java) { validate("staging", stagingOrigin, key, "") }
        for (invalid in listOf("http://staging.example.invalid", stagingOrigin + "/", stagingOrigin + ":443",
            stagingOrigin + "?key=synthetic", "https://name@staging.example.invalid", stagingOrigin + "#callback")) {
            assertThrows(IllegalArgumentException::class.java) { validate("staging", invalid, key, invalid) }
        }
    }

    private fun jwt(payload: String, header: String = """{"alg":"HS256","typ":"JWT"}"""): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return listOf(header.toByteArray(), payload.toByteArray(), ByteArray(32))
            .joinToString(".") { encoder.encodeToString(it) }
    }

    @Test fun unconfiguredRuntimeAcceptsOnlyEmptyInputs() {
        assertEquals(SupabaseConfig.Unconfigured, validate("unconfigured", "", ""))
        assertRejected("unconfigured", productionOrigin, "")
        assertRejected("production", "", "")
    }

    @Test fun hostedOriginsBelongToTheirModes() {
        val key = publishable()
        assertTrue(validate("production", productionOrigin, key).isConfigured)
        assertTrue(validate("staging", stagingOrigin, key).isConfigured)
        assertRejected("production", stagingOrigin, key)
        for (origin in listOf(productionOrigin, stagingOrigin + ".invalid",
            stagingOrigin + "/resource", "http://127.0.0.1", "https://example.invalid")) {
            assertRejected("staging", origin, key)
        }
        assertRejected("staging", stagingOrigin, "")
    }

    @Test fun roleMustBeUniqueTopLevelString() {
        val origin = stagingOrigin
        for (claims in listOf("""{"role":"service_role"}""", """{"nested":{"role":"anon"}}""",
            """{"role":"anon","role":"anon"}""", """{"role":42}""", """{"role":"anon"} {}""",
            """{role:"anon"}""", """{"role":"anon","other":}""")) {
            assertRejected("staging", origin, jwt(claims))
        }
        assertRejected("staging", origin, jwt("""{"role":"anon"}""", """{"alg":"none"}"""))
        assertTrue(validate("staging", origin, jwt("""{ "role" : "anon" }""")).isConfigured)
    }

    @Test fun unsupportedAndPrivilegedKeyFormatsAreRejected() {
        for (value in listOf("sb_secret_" + "synthetic_noncredential", "sbp_" + "synthetic_noncredential",
            "pk_synthetic_noncredential", "sb_publishable_ short", "arbitrary_long_synthetic_value")) {
            assertRejected("production", productionOrigin, value)
        }
    }

    @Test fun offlineDebugHasNoBackendFields() {
        if (BuildConfig.SPRINT_ENVIRONMENT == "offline") {
            assertFalse(BuildConfig.SPRINT_LOCAL_BACKEND)
            assertFalse(BuildConfig.SPRINT_HOSTED_DEBUG)
            assertTrue(BuildConfig.SPRINT_LOCAL_ANON_KEY.isEmpty())
            assertTrue(BuildConfig.SPRINT_APPROVED_BACKEND_ORIGIN.isEmpty())
            assertTrue(BuildConfig.SPRINT_PROD_URL.isEmpty())
            assertTrue(BuildConfig.SPRINT_PROD_ANON_KEY.isEmpty())
            assertFalse(BackendConfiguration.load().isConfigured)
        }
    }

    @Test fun defaultServiceConstructorsStayUnconfigured() {
        assertFalse(com.sprint.health.data.auth.RealSupabaseAuthService().isConfigured)
        assertFalse(com.sprint.health.data.sync.RealSupabaseSyncService().isConfigured)
    }

    @Test fun validatorDiagnosticsOmitInputValues() {
        val origin = "https://unapproved-backend.invalid"
        val key = "malformed_synthetic_input"
        val error = assertThrows(IllegalArgumentException::class.java) {
            validate("production", origin, key)
        }
        assertFalse(error.message.orEmpty().contains(origin))
        assertFalse(error.message.orEmpty().contains(key))
    }

    private fun publishable() = "sb_publishable_" + "synthetic_client_fixture"
    private fun assertRejected(mode: String, origin: String, key: String) {
        assertThrows(IllegalArgumentException::class.java) { validate(mode, origin, key) }
    }
}
