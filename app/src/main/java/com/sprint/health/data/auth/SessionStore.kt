package com.sprint.health.data.auth

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class SessionStorageOperation { READ, SAVE, CLEAR }

class SessionStorageException(val operation: SessionStorageOperation) :
    Exception("Secure session storage unavailable")

interface SessionStore {
    val authFlows: PendingAuthStore get() = error("Durable authentication flow storage unavailable")
    fun saveSession(session: AuthSession)
    fun getSession(): AuthSession?
    fun clearSession()
    fun clearSessionMatching(matches: (AuthSession) -> Boolean) {
        if (getSession()?.let(matches) == true) clearSession()
    }
}

class InMemorySessionStore : SessionStore {
    override val authFlows = MemoryPendingAuthStore()
    private var cached: AuthSession? = null
    override fun saveSession(session: AuthSession) { cached = session }
    override fun getSession(): AuthSession? = cached
    override fun clearSession() { cached = null }
}

class EncryptedSessionStore internal constructor(
    private val prefs: SharedPreferences,
    private val flowPrefs: SharedPreferences,
    private val keyAlias: String
) : SessionStore {
    constructor(
        context: Context,
        keyAlias: String = "SprintAuthKeyAlias",
        prefName: String = "sprint_auth_secure"
    ) : this(
        context.getSharedPreferences(prefName, Context.MODE_PRIVATE),
        context.getSharedPreferences("${prefName}_flows", Context.MODE_PRIVATE),
        keyAlias
    )

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    // Separate encrypted storage: clearing a normal session must not destroy a pending verifier.
    override val authFlows: PendingAuthStore = object : PendingAuthStore {
        override fun read(): PendingAuthFlow? = synchronized(flowPrefs) {
            val value = flowPrefs.getString("pending", null) ?: return@synchronized null
            storage(SessionStorageOperation.READ) {
                val parts = value.split(":", limit = 2)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
                PendingAuthFlow.decode(String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8))
            }
        }
        @android.annotation.SuppressLint("UseKtx") // Must inspect synchronous commit's boolean result.
        override fun save(flow: PendingAuthFlow?) = synchronized(flowPrefs) {
            storage(if (flow == null) SessionStorageOperation.CLEAR else SessionStorageOperation.SAVE) {
                val editor = flowPrefs.edit()
                if (flow == null) editor.remove("pending") else {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.ENCRYPT_MODE, getSecretKey(create = true))
                    val bytes = cipher.doFinal(flow.encode().toByteArray(Charsets.UTF_8))
                    editor.putString("pending", Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(bytes, Base64.NO_WRAP))
                }
                check(editor.commit()) { "Unable to persist authentication flow" }
            }
        }
        override fun clearMatching(matches: (PendingAuthFlow) -> Boolean) = synchronized(flowPrefs) {
            super.clearMatching(matches)
        }
        override fun claim(id: String, now: Long): PendingAuthFlow? = synchronized(flowPrefs) {
            val flow = read() ?: return@synchronized null
            if (flow.id != id) return@synchronized null
            save(null)
            flow.takeIf { it.isValid(now) }
        }
    }

    private fun ensureKeyExists(keyStore: KeyStore) {
        if (!keyStore.containsAlias(keyAlias)) {
            // A missing key with existing ciphertext cannot be safely replaced.
            check(!prefs.contains(KEY_PAYLOAD) && !flowPrefs.contains("pending"))
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        }
    }

    private fun getSecretKey(create: Boolean = false): SecretKey = synchronized(keyLock) {
        val keyStore = keyStore()
        if (create) ensureKeyExists(keyStore)
        (keyStore.getEntry(keyAlias, null) as KeyStore.SecretKeyEntry).secretKey
    }

    private inline fun <T> storage(operation: SessionStorageOperation, block: () -> T): T =
        try {
            block()
        } catch (_: Exception) {
            // Keystore and JSON exceptions can include sensitive inputs.
            throw SessionStorageException(operation)
        }

    @android.annotation.SuppressLint("UseKtx")
    override fun saveSession(session: AuthSession) = synchronized(prefs) {
        storage(SessionStorageOperation.SAVE) {
            val json = JSONObject().apply {
                put("user_id", session.userId)
                put("email", session.email)
                put("access_token", session.accessToken)
                put("refresh_token", session.refreshToken)
                put("expires_at", session.expiresAtEpochSeconds)
            }.toString()

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey(create = true))
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(json.toByteArray(Charsets.UTF_8))

            val encodedIv = Base64.encodeToString(iv, Base64.NO_WRAP)
            val encodedPayload = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)

            val previousIv = prefs.getString(KEY_IV, null)
            val previousPayload = prefs.getString(KEY_PAYLOAD, null)
            if (!prefs.edit().putString(KEY_IV, encodedIv).putString(KEY_PAYLOAD, encodedPayload).commit()) {
                // SharedPreferences updates process memory even when its disk write fails.
                prefs.edit().putString(KEY_IV, previousIv).putString(KEY_PAYLOAD, previousPayload).commit()
                error("Session commit failed")
            }
        }
    }

    override fun getSession(): AuthSession? = synchronized(prefs) {
        storage(SessionStorageOperation.READ) {
            val encodedIv = prefs.getString(KEY_IV, null)
            val encodedPayload = prefs.getString(KEY_PAYLOAD, null)
            if (encodedIv == null && encodedPayload == null) return@storage null
            check(encodedIv != null && encodedPayload != null)
            val iv = Base64.decode(encodedIv, Base64.NO_WRAP)
            val encryptedBytes = Base64.decode(encodedPayload, Base64.NO_WRAP)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val spec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), spec)
            val decryptedBytes = cipher.doFinal(encryptedBytes)
            val json = JSONObject(String(decryptedBytes, Charsets.UTF_8))

            AuthSession(
                userId = json.getString("user_id"),
                email = json.getString("email"),
                accessToken = json.getString("access_token"),
                refreshToken = json.getString("refresh_token"),
                expiresAtEpochSeconds = json.getLong("expires_at")
            ).also { check(it.userId.isNotBlank() && it.accessToken.isNotBlank() && it.refreshToken.isNotBlank()) }
        }
    }

    @android.annotation.SuppressLint("UseKtx")
    override fun clearSession() = synchronized(prefs) {
        storage(SessionStorageOperation.CLEAR) {
            check(prefs.edit().clear().commit())
        }
    }

    override fun clearSessionMatching(matches: (AuthSession) -> Boolean) = synchronized(prefs) {
        super.clearSessionMatching(matches)
    }

    companion object {
        private val keyLock = Any()
        private const val KEY_IV = "auth_iv"
        private const val KEY_PAYLOAD = "auth_payload"
    }
}

