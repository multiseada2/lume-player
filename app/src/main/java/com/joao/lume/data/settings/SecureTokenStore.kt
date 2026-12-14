package com.joao.lume.data.settings

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.joao.lume.BuildConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted credential store using Android Keystore (AES-256-GCM) with automatic
 * alias corruption recovery and synchronous commit + readback verification.
 *
 * Security model:
 * - Tokens and API keys (access/refresh tokens, YouTube API key, Google CSE API key)
 *   are ALWAYS encrypted with AES-256-GCM via Android Keystore and NEVER written in plaintext.
 * - Public OAuth/engine identifiers (Spotify Client ID for PKCE, Google CSE CX) are
 *   encrypted via Android Keystore whenever available; only if an OEM Keystore is
 *   genuinely broken after alias recovery do they fall back to app-private MODE_PRIVATE
 *   storage (since PKCE client_id is public by RFC 7636 and sent in browser URLs).
 */
enum class SecretStorageMode {
    KEYSTORE_AES256_GCM,
    APP_PRIVATE_PUBLIC_ID
}

data class SecretWriteResult(
    val success: Boolean,
    val storageMode: SecretStorageMode? = null,
    val errorReason: String? = null
)

class SecureTokenStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Volatile
    var lastKeystoreError: String? = null
        private set

    fun putSecret(key: String, value: String): Boolean {
        return putSecretDetailed(key, value).success
    }

    fun putSecretDetailed(key: String, value: String): SecretWriteResult {
        val cleaned = sanitizeCredentialInput(value)
        if (cleaned.isEmpty()) {
            removeSecret(key)
            return SecretWriteResult(success = true)
        }

        val encrypted = encryptWithRecovery(cleaned)
        if (encrypted != null) {
            val committed = prefs.edit().putString(key, encrypted).commit()
            if (committed && decrypt(encrypted) == cleaned) {
                lastKeystoreError = null
                return SecretWriteResult(
                    success = true,
                    storageMode = SecretStorageMode.KEYSTORE_AES256_GCM
                )
            }
            lastKeystoreError = "Falha ao confirmar leitura após gravação criptografada"
        }

        // Only non-secret public identifiers (RFC 7636 OAuth PKCE client_id, Google CSE cx)
        // may fall back to app-private MODE_PRIVATE storage if OEM Keystore fails completely.
        if (key in PUBLIC_IDENTIFIER_KEYS) {
            val committed = prefs.edit().putString(key, "$PUBLIC_ID_PREFIX$cleaned").commit()
            if (committed) {
                return SecretWriteResult(
                    success = true,
                    storageMode = SecretStorageMode.APP_PRIVATE_PUBLIC_ID,
                    errorReason = lastKeystoreError
                )
            }
        }

        return SecretWriteResult(
            success = false,
            errorReason = lastKeystoreError ?: "Android Keystore indisponível neste aparelho"
        )
    }

    fun getSecret(key: String): String {
        val stored = prefs.getString(key, null) ?: return ""
        if (key in PUBLIC_IDENTIFIER_KEYS && stored.startsWith(PUBLIC_ID_PREFIX)) {
            return stored.removePrefix(PUBLIC_ID_PREFIX)
        }
        return decrypt(stored).orEmpty()
    }

    fun removeSecret(key: String) {
        prefs.edit().remove(key).commit()
    }

    fun clearAll() {
        prefs.edit().clear().commit()
    }

    fun hasSecret(key: String): Boolean = getSecret(key).isNotBlank()

    fun getSpotifyClientId(): String {
        return getSecret(KEY_SPOTIFY_CLIENT_ID).ifBlank { BuildConfig.SPOTIFY_CLIENT_ID }
    }

    fun getSpotifyClientIdPreview(): String = maskCredentialPreview(getSpotifyClientId())

    fun isSpotifyClientIdFromBuildConfigOnly(): Boolean {
        return getSecret(KEY_SPOTIFY_CLIENT_ID).isBlank() && BuildConfig.SPOTIFY_CLIENT_ID.isNotBlank()
    }

    fun getGoogleCseApiKey(): String {
        return getSecret(KEY_GOOGLE_CSE_API_KEY).ifBlank { BuildConfig.GOOGLE_CSE_API_KEY }
    }

    fun getGoogleCseApiKeyPreview(): String = maskCredentialPreview(getGoogleCseApiKey())

    fun getGoogleCseCx(): String {
        return getSecret(KEY_GOOGLE_CSE_CX).ifBlank { BuildConfig.GOOGLE_CSE_CX }
    }

    fun getGoogleCseCxPreview(): String = maskCredentialPreview(getGoogleCseCx())

    fun getYouTubeApiKey(): String {
        return getSecret(KEY_YOUTUBE_API_KEY).ifBlank { BuildConfig.YOUTUBE_API_KEY }
    }

    fun getYouTubeApiKeyPreview(): String = maskCredentialPreview(getYouTubeApiKey())

    /**
     * Persists a short-lived PKCE transaction so OAuth callback succeeds even if Android
     * recreates or kills the background Lume process while the browser is open.
     */
    fun savePendingSpotifyPkce(codeVerifier: String, state: String) {
        val payload = "$state|$codeVerifier|${System.currentTimeMillis()}"
        val encrypted = encryptWithRecovery(payload)
        if (encrypted != null) {
            prefs.edit().putString(KEY_SPOTIFY_PENDING_PKCE, encrypted).commit()
        }
    }

    fun consumePendingSpotifyPkce(maxAgeMs: Long = 15L * 60L * 1000L): Pair<String, String>? {
        val stored = prefs.getString(KEY_SPOTIFY_PENDING_PKCE, null) ?: return null
        prefs.edit().remove(KEY_SPOTIFY_PENDING_PKCE).commit()
        val decoded = decrypt(stored) ?: return null
        val parts = decoded.split("|")
        if (parts.size != 3) return null
        val state = parts[0]
        val verifier = parts[1]
        val createdAt = parts[2].toLongOrNull() ?: return null
        if (System.currentTimeMillis() - createdAt > maxAgeMs) return null
        if (state.isBlank() || verifier.isBlank()) return null
        return state to verifier
    }

    fun clearPendingSpotifyPkce() {
        prefs.edit().remove(KEY_SPOTIFY_PENDING_PKCE).commit()
    }

    fun isKeystoreHardwareBacked(): Boolean {
        return try {
            getOrCreateKey() != null
        } catch (_: Throwable) {
            false
        }
    }

    private fun encryptWithRecovery(plaintext: String): String? {
        encrypt(plaintext)?.let { return it }
        // First failure may be caused by an invalidated/corrupted Keystore alias after OS/lockscreen change.
        // Delete alias once and retry generating a clean AES-256-GCM key.
        deleteKeyAlias()
        return encrypt(plaintext)
    }

    private fun deleteKeyAlias() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        }
    }

    private fun getOrCreateKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = runCatching { keyStore.getKey(KEY_ALIAS, null) as? SecretKey }.getOrNull()
            if (existing != null) return existing

            if (keyStore.containsAlias(KEY_ALIAS)) {
                runCatching { keyStore.deleteEntry(KEY_ALIAS) }
            }

            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE
            )
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (t: Throwable) {
            lastKeystoreError = t.javaClass.simpleName
            null
        }
    }

    private fun encrypt(plaintext: String): String? {
        return try {
            val secretKey = getOrCreateKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + ciphertext.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (t: Throwable) {
            lastKeystoreError = t.javaClass.simpleName
            null
        }
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val secretKey = getOrCreateKey() ?: return null
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 14) return null
            val ivSize = combined[0].toInt() and 0xFF
            if (ivSize <= 0 || combined.size <= 1 + ivSize) return null
            val iv = combined.copyOfRange(1, 1 + ivSize)
            val ciphertext = combined.copyOfRange(1 + ivSize, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (t: Throwable) {
            lastKeystoreError = t.javaClass.simpleName
            null
        }
    }

    companion object {
        private const val PREFS_NAME = "lume_secure_tokens_v2"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "lume_aes256_gcm_master"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PUBLIC_ID_PREFIX = "pub_v1:"
        private const val KEY_SPOTIFY_PENDING_PKCE = "spotify_pending_pkce_v1"

        const val KEY_SPOTIFY_CLIENT_ID = "spotify_client_id"
        const val KEY_SPOTIFY_ACCESS_TOKEN = "spotify_access_token"
        const val KEY_GOOGLE_CSE_API_KEY = "google_cse_api_key"
        const val KEY_GOOGLE_CSE_CX = "google_cse_cx"
        const val KEY_YOUTUBE_API_KEY = "youtube_api_key"

        private val PUBLIC_IDENTIFIER_KEYS = setOf(
            KEY_SPOTIFY_CLIENT_ID,
            KEY_GOOGLE_CSE_CX
        )

        fun sanitizeCredentialInput(raw: String): String {
            return raw
                .trim()
                .replace("\n", "")
                .replace("\r", "")
                .replace("\t", "")
                .trim('"', '\'', '`', ' ')
        }

        fun maskCredentialPreview(value: String): String {
            val clean = sanitizeCredentialInput(value)
            if (clean.isEmpty()) return ""
            if (clean.length <= 8) return "••••"
            return "${clean.take(4)}••••${clean.takeLast(4)}"
        }

        fun isLikelySpotifyClientId(raw: String): Boolean {
            val clean = sanitizeCredentialInput(raw)
            return clean.length == 32 && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        }
    }
}
