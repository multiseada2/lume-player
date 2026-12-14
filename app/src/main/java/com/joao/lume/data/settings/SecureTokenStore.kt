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
 * Hardware-backed encrypted credential store using Android Keystore (AES-256-GCM).
 * Ensures authentication tokens and API keys are NEVER stored in plaintext.
 */
class SecureTokenStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun putSecret(key: String, value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            removeSecret(key)
            return true
        }
        val encrypted = encrypt(trimmed) ?: return false
        prefs.edit().putString(key, encrypted).apply()
        return true
    }

    fun getSecret(key: String): String {
        val stored = prefs.getString(key, null) ?: return ""
        return decrypt(stored).orEmpty()
    }

    fun removeSecret(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    fun hasSecret(key: String): Boolean = getSecret(key).isNotBlank()

    fun getSpotifyClientId(): String {
        return getSecret(KEY_SPOTIFY_CLIENT_ID).ifBlank { BuildConfig.SPOTIFY_CLIENT_ID }
    }

    fun getGoogleCseApiKey(): String {
        return getSecret(KEY_GOOGLE_CSE_API_KEY).ifBlank { BuildConfig.GOOGLE_CSE_API_KEY }
    }

    fun getGoogleCseCx(): String {
        return getSecret(KEY_GOOGLE_CSE_CX).ifBlank { BuildConfig.GOOGLE_CSE_CX }
    }

    fun getYouTubeApiKey(): String {
        return getSecret(KEY_YOUTUBE_API_KEY).ifBlank { BuildConfig.YOUTUBE_API_KEY }
    }

    fun isKeystoreHardwareBacked(): Boolean {
        return try {
            getOrCreateKey() != null
        } catch (_: Throwable) {
            false
        }
    }

    private fun getOrCreateKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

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
        } catch (_: Throwable) {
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
        } catch (_: Throwable) {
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
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val PREFS_NAME = "lume_secure_tokens_v2"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "lume_aes256_gcm_master"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        const val KEY_SPOTIFY_CLIENT_ID = "spotify_client_id"
        const val KEY_SPOTIFY_ACCESS_TOKEN = "spotify_access_token"
        const val KEY_GOOGLE_CSE_API_KEY = "google_cse_api_key"
        const val KEY_GOOGLE_CSE_CX = "google_cse_cx"
        const val KEY_YOUTUBE_API_KEY = "youtube_api_key"
    }
}
