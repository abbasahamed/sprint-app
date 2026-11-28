package com.sprint.health

import com.sprint.health.data.auth.*
import org.junit.Assert.*
import org.junit.Test

class AuthDeepLinkParserTest {
    private val id = "a".repeat(43)
    private val valid = "sprint://auth/callback?flow_id=$id&code=synthetic"
    @Test fun exactPkceCallback() { assertEquals(AuthCallback.PkceCode("synthetic", id), AuthDeepLinkParser.parse(valid)) }
    @Test fun noUri() { assertEquals(AuthCallback.NotAuthUri, AuthDeepLinkParser.parse(null)) }
    @Test fun implicitTokensRejected() { reject("sprint://auth/callback#access_token=synthetic&type=signup") }
    @Test fun missingFlowRejected() { reject("sprint://auth/callback?code=synthetic") }
    @Test fun unknownTypeRejected() { reject("$valid&type=anything") }
    @Test fun missingCodeRejected() { reject("sprint://auth/callback?flow_id=$id") }
    @Test fun duplicateParametersRejected() { reject("$valid&code=other") }
    @Test fun encodedDuplicatesRejected() { reject("$valid&%63ode=other") }
    @Test fun malformedEncodingRejected() { reject("$valid%ZZ") }
    @Test fun fragmentMixRejected() { reject("$valid#code=other") }
    @Test fun userInfoRejected() { reject(valid.replace("//auth", "//attacker@auth")) }
    @Test fun portRejected() { reject(valid.replace("auth/", "auth:443/")) }
    @Test fun wrongPathRejected() { reject(valid.replace("/callback", "/callback/extra")) }
    @Test fun unrelatedAndUnverifiedHttpsRejected() {
        reject("https://evil.supabase.co.attacker/auth/callback?code=synthetic")
        reject("https://sprint.health/auth/callback?code=synthetic")
        reject("sprint://workout/123")
    }
    @Test fun oversizedAndBlankCodeRejected() { reject(valid.replace("synthetic", " ")); reject(valid + "a".repeat(5000)) }
    private fun reject(uri: String) { assertFalse(AuthDeepLinkParser.parse(uri) is AuthCallback.PkceCode) }
}
