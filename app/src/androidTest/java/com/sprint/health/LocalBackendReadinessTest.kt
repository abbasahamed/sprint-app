package com.sprint.health

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sprint.health.data.auth.RealSupabaseAuthService
import com.sprint.health.data.sync.RealSupabaseSyncService
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Real native services, no auth bypass. Full UI workflow belongs to Package 4A.2C. */
@RunWith(AndroidJUnit4::class)
class LocalBackendReadinessTest {
    private fun read(path: String): JSONObject {
        val connection = URL("http://10.0.2.2:54324$path").openConnection() as HttpURLConnection
        connection.connectTimeout = 10000; connection.readTimeout = 10000
        return try { check(connection.responseCode == 200); JSONObject(connection.inputStream.bufferedReader().use { it.readText() }) }
        finally { connection.disconnect() }
    }
    @Test fun intentionalConfigurationAndNativeAuthReadiness() = runBlocking {
        val config = BackendConfiguration.load()
        if (!BuildConfig.SPRINT_LOCAL_BACKEND) {
            assertFalse(config.url.contains("10.0.2.2"))
            return@runBlocking
        }
        assertEquals("http://10.0.2.2:54321",config.url)
        val auth = RealSupabaseAuthService(config)
        val email = "android-ready-${UUID.randomUUID()}@sprint.local"
        val password = UUID.randomUUID().toString() + "aA!9"
        val registration = auth.register(email,password).getOrThrow()
        assertTrue(registration.isVerificationRequired)
        var confirmation: String? = null
        val deadline = System.nanoTime() + 15_000_000_000L
        while (confirmation == null && System.nanoTime() < deadline) {
            val messages = read("/api/v1/messages").getJSONArray("messages")
            for (i in 0 until messages.length()) {
                val message = messages.getJSONObject(i)
                val recipients = message.getJSONArray("To")
                if ((0 until recipients.length()).any { recipients.getJSONObject(it).getString("Address") == email }) {
                    val body = read("/api/v1/message/"+message.getString("ID"))
                    val html = body.optString("HTML")+body.optString("Text")
                    confirmation = Regex("https?://[^\\s<>\"']+/auth/v1/verify[^\\s<>\"']*").find(html)?.value?.replace("&amp;","&")
                }
            }
            if (confirmation == null) kotlinx.coroutines.delay(100)
        }
        val original = URL(checkNotNull(confirmation) { "Local confirmation email missing" })
        check(original.host in listOf("127.0.0.1","localhost"))
        val verify = URL("http://10.0.2.2:54321"+original.file).openConnection() as HttpURLConnection
        verify.instanceFollowRedirects = false
        try { assertTrue(verify.responseCode in listOf(302,303)) } finally { verify.disconnect() }
        val session = auth.login(email,password).getOrThrow()
        try {
            assertEquals(email, session.email)
            assertEquals(session.userId,auth.fetchProfile(session.userId,session.accessToken).getOrThrow()?.id)
            val sync = RealSupabaseSyncService(config)
            val records = (0..1000).map { JSONObject().put("id",UUID.randomUUID().toString()).put("user_id",session.userId)
                .put("target_steps",12000).put("effective_date","2026-11-15").put("updated_at","2030-01-01T00:00:00Z") }
            sync.upsertRecords("user_step_goals",records,session.accessToken).getOrThrow()
            val pulled = sync.pullRecords("user_step_goals",session.userId,"2099-01-01T00:00:00Z",session.accessToken).getOrThrow()
            assertEquals(1001,pulled.length())
            assertEquals(1001,(0 until pulled.length()).map { pulled.getJSONObject(it).getString("id") }.toSet().size)
            val weights=(0..1).map { index -> JSONObject().put("id",if(index==0) "initial_onboarding_weight_${session.userId}" else UUID.randomUUID().toString()).put("user_id",session.userId)
                .put("weight_grams",72000+index).put("local_date","2026-11-15").put("timestamp_epoch_ms",0)
                .also { if(index==0) it.put("note","Synthetic") } }
            sync.upsertRecords("user_body_weight_entries",weights,session.accessToken).getOrThrow()
            assertEquals(2,sync.pullRecords("user_body_weight_entries",session.userId,null,session.accessToken).getOrThrow().length())
            weights[0].remove("note")
            sync.upsertRecords("user_body_weight_entries",listOf(weights[0]),session.accessToken).getOrThrow()
            val updated=sync.pullRecords("user_body_weight_entries",session.userId,null,session.accessToken).getOrThrow()
            assertTrue((0 until updated.length()).map { updated.getJSONObject(it) }.single { it.getString("id")==weights[0].getString("id") }.isNull("note"))
        } finally {
            RealSupabaseSyncService(config).deleteUserAccount(session.accessToken).getOrThrow()
        }
    }
    @Test fun localSelectionDoesNotReadDefaultSessionPreferences() {
        val context=androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val observed=mutableListOf<String>()
        val isolatedName="session_namespace_test_${UUID.randomUUID()}"
        val expectedPrefix = if (BuildConfig.SPRINT_LOCAL_BACKEND) {
            "sprint_local_debug_auth_secure"
        } else {
            "sprint_auth_secure"
        }
        val expectedNames = setOf(expectedPrefix, "${expectedPrefix}_flows")
        val wrapped=object : android.content.ContextWrapper(context) {
            override fun getSharedPreferences(name: String,mode: Int): android.content.SharedPreferences {
                observed+=name
                assertTrue("Session and PKCE stores must stay inside the selected namespace", name in expectedNames)
                return super.getSharedPreferences("${isolatedName}_$name",mode)
            }
        }
        val store=BackendConfiguration.sessionStore(wrapped)
        assertEquals(2, observed.size)
        assertEquals(expectedNames, observed.toSet())
        val alias=store.javaClass.getDeclaredField("keyAlias").apply { isAccessible=true }.get(store)
        val expectedAlias = if (BuildConfig.SPRINT_LOCAL_BACKEND) "SprintLocalDebugAuthKeyAlias" else "SprintAuthKeyAlias"
        assertEquals(expectedAlias, alias)
    }

}
