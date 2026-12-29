package com.example.data.ai

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.model.AiConfigSnapshot
import com.example.domain.model.AiProvider
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedPayload(
    val ivBase64: String,
    val cipherTextBase64: String
)

interface LocalSecretCipher {
    fun encrypt(plainBytes: ByteArray): EncryptedPayload
    fun decrypt(payload: EncryptedPayload): ByteArray
}

interface AiKeyVault {
    fun loadConfigSnapshot(): AiConfigSnapshot
    fun readDecryptedApiKey(): String?
    fun saveConfigAndKey(
        apiKey: String,
        provider: AiProvider,
        modelName: String,
        customEndpointUrl: String,
        isValidated: Boolean,
        realtimeGrammarEnabled: Boolean
    ): AiConfigSnapshot

    fun updateProviderSettingsWithoutReplacingKey(
        provider: AiProvider,
        modelName: String,
        customEndpointUrl: String,
        isValidated: Boolean,
        realtimeGrammarEnabled: Boolean
    ): AiConfigSnapshot

    fun updateValidationStatus(isValidated: Boolean): AiConfigSnapshot
    fun updateRealtimeGrammarEnabled(enabled: Boolean): AiConfigSnapshot
    fun clearApiKey(): AiConfigSnapshot
}

/**
 * Hardware-backed Android Keystore AES-256-GCM cipher.
 * Uses randomized 12-byte IVs and 128-bit authentication tags so stored API keys
 * are never written in plaintext and cannot be decrypted outside this device's keystore.
 */
class AndroidKeyStoreAesGcmCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : LocalSecretCipher {

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun encrypt(plainBytes: ByteArray): EncryptedPayload {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainBytes)
        return EncryptedPayload(
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            cipherTextBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        )
    }

    override fun decrypt(payload: EncryptedPayload): ByteArray {
        val iv = Base64.decode(payload.ivBase64, Base64.NO_WRAP)
        val cipherText = Base64.decode(payload.cipherTextBase64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "wordstudio_ai_api_key_aes256_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

/**
 * Software AES-256-GCM fallback strictly for JVM/Robolectric test environments where
 * the platform AndroidKeyStore provider is not installed. Still performs genuine
 * authenticated AES-256-GCM encryption so secrets are never stored in plaintext.
 */
internal class LocalSoftwareAesGcmCipher(
    seedMaterial: String
) : LocalSecretCipher {
    private val secretKey: SecretKey by lazy {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("wordstudio_local_vault:$seedMaterial".toByteArray(StandardCharsets.UTF_8))
        SecretKeySpec(digest, "AES")
    }
    private val secureRandom = SecureRandom()

    override fun encrypt(plainBytes: ByteArray): EncryptedPayload {
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainBytes)
        return EncryptedPayload(
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            cipherTextBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        )
    }

    override fun decrypt(payload: EncryptedPayload): ByteArray {
        val iv = Base64.decode(payload.ivBase64, Base64.NO_WRAP)
        val cipherText = Base64.decode(payload.cipherTextBase64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }
}

/**
 * Encrypted local store for the user's custom AI API key and provider configuration.
 * Excluded from Android cloud backup & device transfer via backup_rules.xml and data_extraction_rules.xml.
 */
class EncryptedApiKeyStore(
    context: Context,
    private val cipher: LocalSecretCipher = createPlatformCipher(context)
) : AiKeyVault {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(VAULT_PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadConfigSnapshot(): AiConfigSnapshot {
        val provider = prefs.getString(KEY_PROVIDER, AiProvider.GEMINI.name)
            ?.let { runCatching { AiProvider.valueOf(it) }.getOrNull() }
            ?: AiProvider.GEMINI
        val modelName = prefs.getString(KEY_MODEL_NAME, null)
            ?.takeIf { it.isNotBlank() }
            ?: provider.defaultModel
        val customUrl = prefs.getString(KEY_CUSTOM_URL, "").orEmpty()
        val hasCipher = !prefs.getString(KEY_API_CIPHERTEXT, null).isNullOrBlank() &&
            !prefs.getString(KEY_API_IV, null).isNullOrBlank()
        val masked = if (hasCipher) prefs.getString(KEY_MASKED_PREVIEW, "••••••••").orEmpty() else ""
        val validated = hasCipher && prefs.getBoolean(KEY_VALIDATED, false)
        val validatedAt = if (validated && prefs.contains(KEY_VALIDATED_AT)) {
            prefs.getLong(KEY_VALIDATED_AT, 0L).takeIf { it > 0L }
        } else {
            null
        }
        val realtimeGrammar = prefs.getBoolean(KEY_REALTIME_GRAMMAR, true)
        return AiConfigSnapshot(
            provider = provider,
            modelName = modelName,
            customEndpointUrl = customUrl,
            isKeyConfigured = hasCipher,
            isKeyValidated = validated,
            maskedApiKey = masked,
            validatedAtEpochMs = validatedAt,
            realtimeGrammarEnabled = realtimeGrammar
        )
    }

    override fun readDecryptedApiKey(): String? {
        val iv = prefs.getString(KEY_API_IV, null) ?: return null
        val cipherText = prefs.getString(KEY_API_CIPHERTEXT, null) ?: return null
        if (iv.isBlank() || cipherText.isBlank()) return null

        return runCatching {
            val decryptedBytes = cipher.decrypt(EncryptedPayload(ivBase64 = iv, cipherTextBase64 = cipherText))
            try {
                String(decryptedBytes, StandardCharsets.UTF_8).trim().takeIf { it.isNotEmpty() }
            } finally {
                decryptedBytes.fill(0)
            }
        }.getOrNull()
    }

    override fun saveConfigAndKey(
        apiKey: String,
        provider: AiProvider,
        modelName: String,
        customEndpointUrl: String,
        isValidated: Boolean,
        realtimeGrammarEnabled: Boolean
    ): AiConfigSnapshot {
        val trimmedKey = apiKey.trim()
        require(trimmedKey.isNotEmpty()) { "API key must not be empty" }

        val plainBytes = trimmedKey.toByteArray(StandardCharsets.UTF_8)
        val encrypted = try {
            cipher.encrypt(plainBytes)
        } finally {
            plainBytes.fill(0)
        }

        val normalizedModel = modelName.trim().ifBlank { provider.defaultModel }
        val normalizedUrl = customEndpointUrl.trim()
        val now = System.currentTimeMillis()

        prefs.edit()
            .putString(KEY_API_IV, encrypted.ivBase64)
            .putString(KEY_API_CIPHERTEXT, encrypted.cipherTextBase64)
            .putString(KEY_MASKED_PREVIEW, maskApiKey(trimmedKey))
            .putString(KEY_PROVIDER, provider.name)
            .putString(KEY_MODEL_NAME, normalizedModel)
            .putString(KEY_CUSTOM_URL, normalizedUrl)
            .putBoolean(KEY_VALIDATED, isValidated)
            .putLong(KEY_VALIDATED_AT, if (isValidated) now else 0L)
            .putBoolean(KEY_REALTIME_GRAMMAR, realtimeGrammarEnabled)
            .apply()

        return loadConfigSnapshot()
    }

    override fun updateProviderSettingsWithoutReplacingKey(
        provider: AiProvider,
        modelName: String,
        customEndpointUrl: String,
        isValidated: Boolean,
        realtimeGrammarEnabled: Boolean
    ): AiConfigSnapshot {
        val normalizedModel = modelName.trim().ifBlank { provider.defaultModel }
        val normalizedUrl = customEndpointUrl.trim()
        val now = System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_PROVIDER, provider.name)
            .putString(KEY_MODEL_NAME, normalizedModel)
            .putString(KEY_CUSTOM_URL, normalizedUrl)
            .putBoolean(KEY_VALIDATED, isValidated)
            .putLong(KEY_VALIDATED_AT, if (isValidated) now else 0L)
            .putBoolean(KEY_REALTIME_GRAMMAR, realtimeGrammarEnabled)
            .apply()
        return loadConfigSnapshot()
    }

    override fun updateValidationStatus(isValidated: Boolean): AiConfigSnapshot {
        val now = System.currentTimeMillis()
        prefs.edit()
            .putBoolean(KEY_VALIDATED, isValidated)
            .putLong(KEY_VALIDATED_AT, if (isValidated) now else 0L)
            .apply()
        return loadConfigSnapshot()
    }

    override fun updateRealtimeGrammarEnabled(enabled: Boolean): AiConfigSnapshot {
        prefs.edit()
            .putBoolean(KEY_REALTIME_GRAMMAR, enabled)
            .apply()
        return loadConfigSnapshot()
    }

    override fun clearApiKey(): AiConfigSnapshot {
        prefs.edit()
            .remove(KEY_API_IV)
            .remove(KEY_API_CIPHERTEXT)
            .remove(KEY_MASKED_PREVIEW)
            .putBoolean(KEY_VALIDATED, false)
            .remove(KEY_VALIDATED_AT)
            .apply()
        return loadConfigSnapshot()
    }

    companion object {
        const val VAULT_PREFS_NAME = "wordstudio_ai_vault"
        private const val KEY_API_IV = "enc_api_key_iv"
        private const val KEY_API_CIPHERTEXT = "enc_api_key_ct"
        private const val KEY_MASKED_PREVIEW = "masked_preview"
        private const val KEY_PROVIDER = "ai_provider"
        private const val KEY_MODEL_NAME = "ai_model_name"
        private const val KEY_CUSTOM_URL = "ai_custom_url"
        private const val KEY_VALIDATED = "ai_key_validated"
        private const val KEY_VALIDATED_AT = "ai_key_validated_at"
        private const val KEY_REALTIME_GRAMMAR = "ai_realtime_grammar"

        fun maskApiKey(rawKey: String): String {
            val trimmed = rawKey.trim()
            if (trimmed.length < 10) return "••••••••"
            val tail = trimmed.takeLast(4)
            return "••••••••$tail"
        }

        private fun createPlatformCipher(context: Context): LocalSecretCipher {
            return try {
                val ks = KeyStore.getInstance("AndroidKeyStore")
                ks.load(null)
                AndroidKeyStoreAesGcmCipher()
            } catch (_: Throwable) {
                LocalSoftwareAesGcmCipher(context.packageName)
            }
        }
    }
}

/**
 * Redacts potential API keys or bearer tokens from any diagnostic/error string
 * so credentials can never leak into UI snackbars, error dialogs, or logs.
 */
object AiSecretSanitizer {
    private val geminiKeyRegex = Regex("AIza[0-9A-Za-z_\\-]{10,}")
    private val openAiKeyRegex = Regex("sk-[0-9A-Za-z_\\-]{10,}")
    private val bearerRegex = Regex("(?i)Bearer\\s+[A-Za-z0-9._\\-]{8,}")
    private val queryKeyRegex = Regex("(?i)([?&]key=)[^&\\s]+")

    fun redact(text: String, activeKey: String? = null): String {
        var sanitized = text
        if (!activeKey.isNullOrBlank()) {
            sanitized = sanitized.replace(activeKey, "[CLAVE_OCULTA]")
        }
        sanitized = geminiKeyRegex.replace(sanitized, "[CLAVE_OCULTA]")
        sanitized = openAiKeyRegex.replace(sanitized, "[CLAVE_OCULTA]")
        sanitized = bearerRegex.replace(sanitized, "Bearer [CLAVE_OCULTA]")
        sanitized = queryKeyRegex.replace(sanitized, "$1[CLAVE_OCULTA]")
        return sanitized
    }
}
