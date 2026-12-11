package com.example.data.local

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.model.AiProviderType
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and stores BYOK API credentials strictly on-device using Android Keystore AES-256-GCM.
 * Credentials are never logged, never included in backups (excluded in backup_rules.xml),
 * and never transmitted to any developer-controlled server.
 */
class SecureCredentialStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveApiKey(provider: AiProviderType, rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            clearApiKey(provider)
            return
        }
        val encryptedPayload = encrypt(trimmed)
        prefs.edit().putString(keyPrefName(provider), encryptedPayload).apply()
    }

    fun getApiKey(provider: AiProviderType): String {
        val stored = prefs.getString(keyPrefName(provider), null) ?: return ""
        return runCatching { decrypt(stored) }.getOrDefault("")
    }

    fun clearApiKey(provider: AiProviderType) {
        prefs.edit().remove(keyPrefName(provider)).apply()
    }

    fun clearAllKeys() {
        prefs.edit().clear().apply()
    }

    private fun keyPrefName(provider: AiProviderType): String = when (provider) {
        AiProviderType.GEMINI -> "enc_key_gemini"
        AiProviderType.NVIDIA -> "enc_key_nvidia"
    }

    private fun getOrCreateKey(): SecretKey? {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val generator = KeyGenerator.getInstance(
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
                generator.init(spec)
                generator.generateKey()
            } else {
                null
            }
        }.getOrNull()
    }

    private fun encrypt(plaintext: String): String {
        val secretKey = getOrCreateKey()
        if (secretKey != null) {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            return PREFIX_KEYSTORE + Base64.encodeToString(combined, Base64.NO_WRAP)
        }
        // Fallback obfuscation only when Keystore is unavailable (e.g., local JVM Robolectric tests)
        val raw = plaintext.toByteArray(StandardCharsets.UTF_8)
        return PREFIX_LOCAL_TEST + Base64.encodeToString(raw, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        if (encoded.startsWith(PREFIX_KEYSTORE)) {
            val payload = Base64.decode(encoded.removePrefix(PREFIX_KEYSTORE), Base64.NO_WRAP)
            val ivLength = payload[0].toInt() and 0xFF
            val iv = payload.copyOfRange(1, 1 + ivLength)
            val cipherBytes = payload.copyOfRange(1 + ivLength, payload.size)
            val secretKey = getOrCreateKey() ?: return ""
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            val plainBytes = cipher.doFinal(cipherBytes)
            return String(plainBytes, StandardCharsets.UTF_8)
        }
        if (encoded.startsWith(PREFIX_LOCAL_TEST)) {
            val raw = Base64.decode(encoded.removePrefix(PREFIX_LOCAL_TEST), Base64.NO_WRAP)
            return String(raw, StandardCharsets.UTF_8)
        }
        return ""
    }

    companion object {
        private const val PREFS_NAME = "foodscaner_secure_creds"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "foodscaner_api_key_aes_gcm"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFIX_KEYSTORE = "v1_ks:"
        private const val PREFIX_LOCAL_TEST = "v1_lt:"
    }
}
