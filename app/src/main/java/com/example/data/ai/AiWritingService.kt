package com.example.data.ai

import com.example.domain.model.AiAssistAction
import com.example.domain.model.AiConfigSnapshot
import com.example.domain.model.AiGrammarIssue
import com.example.domain.model.AiGrammarResult
import com.example.domain.model.AiProvider
import com.example.domain.model.AiResult
import com.example.domain.model.AiRewriteMode
import com.example.domain.model.AiServiceError
import com.example.domain.model.AiToneStyle
import com.example.domain.model.AiTransformResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

data class AiHttpResponse(
    val code: Int,
    val body: String,
    val retryAfterSeconds: Int? = null
)

interface AiHttpTransport {
    suspend fun postJson(
        url: String,
        headers: Map<String, String>,
        jsonBody: String
    ): AiHttpResponse
}

/**
 * Production OkHttp transport configured with HTTP/2 connection pooling and tight timeouts
 * for low-latency AI requests. Intentionally attaches NO logging interceptor so API keys
 * sent in HTTPS headers can never appear in device or debug logs.
 */
class OkHttpAiTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false) // Managed explicitly by AiWritingService retry policy
        .build()
) : AiHttpTransport {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun postJson(
        url: String,
        headers: Map<String, String>,
        jsonBody: String
    ): AiHttpResponse = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(jsonMediaType))
        headers.forEach { (key, value) ->
            builder.header(key, value)
        }
        client.newCall(builder.build()).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            val retryAfter = response.header("Retry-After")?.trim()?.toIntOrNull()
            AiHttpResponse(
                code = response.code,
                body = responseBody,
                retryAfterSeconds = retryAfter
            )
        }
    }
}

object AiEndpointValidator {
    private val safeModelRegex = Regex("^[A-Za-z0-9._:/\\-]{1,120}$")
    private val ipv4Regex = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    fun validateModelName(modelName: String): AiServiceError.InvalidEndpoint? {
        val trimmed = modelName.trim()
        if (trimmed.isEmpty() || !safeModelRegex.matches(trimmed) || trimmed.contains("..")) {
            return AiServiceError.InvalidEndpoint("El nombre del modelo contiene caracteres inválidos.")
        }
        return null
    }

    fun validateCustomEndpoint(rawUrl: String): AiServiceError.InvalidEndpoint? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return AiServiceError.InvalidEndpoint("Ingresa la URL HTTPS del endpoint compatible con OpenAI.")
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return AiServiceError.InvalidEndpoint("La URL del endpoint no tiene un formato válido.")

        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return AiServiceError.InvalidEndpoint("Por seguridad, el endpoint personalizado debe usar HTTPS.")
        }
        val host = uri.host?.lowercase()?.trim().orEmpty()
        if (host.isEmpty()) {
            return AiServiceError.InvalidEndpoint("La URL del endpoint debe incluir un dominio válido.")
        }
        if (isDisallowedHost(host)) {
            return AiServiceError.InvalidEndpoint("No se permiten direcciones locales ni redes privadas como endpoint de IA.")
        }
        return null
    }

    private fun isDisallowedHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return true
        val cleaned = host.removePrefix("[").removeSuffix("]")
        if (cleaned == "::1" || cleaned.startsWith("fe80:") || cleaned.startsWith("fc") || cleaned.startsWith("fd")) {
            return true
        }
        val ipMatch = ipv4Regex.matchEntire(cleaned) ?: return false
        val octets = ipMatch.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return true
        val a = octets[0]
        val b = octets[1]
        return a == 0 ||
            a == 10 ||
            a == 127 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168)
    }
}

/**
 * Thread-safe bounded LRU cache to eliminate redundant API calls and latency
 * when re-evaluating unchanged text with the same AI operation.
 */
internal class AiResponseLruCache<V>(private val maxEntries: Int = 48) {
    private val map = object : LinkedHashMap<String, V>(maxEntries + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?): Boolean {
            return size > maxEntries
        }
    }

    @Synchronized
    fun get(key: String): V? = map[key]

    @Synchronized
    fun put(key: String, value: V) {
        map[key] = value
    }

    @Synchronized
    fun clear() {
        map.clear()
    }
}

interface AiWritingAssistantEngine {
    fun loadConfig(): AiConfigSnapshot
    fun clearCache()

    suspend fun validateAndSaveApiKey(
        rawApiKey: String?,
        provider: AiProvider,
        modelName: String,
        customEndpointUrl: String,
        realtimeGrammarEnabled: Boolean
    ): AiResult<AiConfigSnapshot>

    fun updateRealtimeGrammarEnabled(enabled: Boolean): AiConfigSnapshot
    fun clearApiKey(): AiConfigSnapshot

    suspend fun improveTone(
        text: String,
        tone: AiToneStyle,
        documentLanguage: String = "Español",
        bypassCache: Boolean = false
    ): AiResult<AiTransformResult>

    suspend fun smartRewrite(
        text: String,
        mode: AiRewriteMode,
        documentLanguage: String = "Español",
        bypassCache: Boolean = false
    ): AiResult<AiTransformResult>

    suspend fun checkGrammarAndSpelling(
        paragraphId: String,
        text: String,
        documentLanguage: String = "Español",
        bypassCache: Boolean = false
    ): AiResult<AiGrammarResult>
}

class AiWritingService(
    private val vault: AiKeyVault,
    private val transport: AiHttpTransport = OkHttpAiTransport(),
    private val maxRetryAttempts: Int = 2,
    private val retryDelayProvider: suspend (Long) -> Unit = { ms -> delay(ms) },
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : AiWritingAssistantEngine {

    private val transformCache = AiResponseLruCache<AiTransformResult>(maxEntries = 48)
    private val grammarCache = AiResponseLruCache<AiGrammarResult>(maxEntries = 48)

    override fun loadConfig(): AiConfigSnapshot = vault.loadConfigSnapshot()

    override fun clearCache() {
        transformCache.clear()
        grammarCache.clear()
    }

    override fun updateRealtimeGrammarEnabled(enabled: Boolean): AiConfigSnapshot {
        return vault.updateRealtimeGrammarEnabled(enabled)
    }

    override fun clearApiKey(): AiConfigSnapshot {
        clearCache()
        return vault.clearApiKey()
    }

    override suspend fun validateAndSaveApiKey(
        rawApiKey: String?,
        provider: AiProvider,
        modelName: String,
        customEndpointUrl: String,
        realtimeGrammarEnabled: Boolean
    ): AiResult<AiConfigSnapshot> {
        val candidateKey = rawApiKey?.trim()?.takeIf { it.isNotEmpty() }
            ?: vault.readDecryptedApiKey()?.trim()
            ?: return AiResult.Failure(AiServiceError.MissingApiKey)

        if (candidateKey.length < 8 || candidateKey.any { it.isWhitespace() || it.isISOControl() }) {
            return AiResult.Failure(AiServiceError.InvalidApiKey(provider.labelEs))
        }

        val normalizedModel = modelName.trim().ifBlank { provider.defaultModel }
        AiEndpointValidator.validateModelName(normalizedModel)?.let {
            return AiResult.Failure(it)
        }
        if (provider.requiresCustomUrl) {
            AiEndpointValidator.validateCustomEndpoint(customEndpointUrl)?.let {
                return AiResult.Failure(it)
            }
        }

        val probeConfig = AiConfigSnapshot(
            provider = provider,
            modelName = normalizedModel,
            customEndpointUrl = customEndpointUrl.trim(),
            isKeyConfigured = true,
            isKeyValidated = false,
            realtimeGrammarEnabled = realtimeGrammarEnabled
        )

        val pingResult = executeCompletion(
            config = probeConfig,
            apiKey = candidateKey,
            systemInstruction = "Responde únicamente con OK.",
            userPrompt = "Ping",
            temperature = 0.0,
            maxOutputTokens = 8,
            expectJsonObject = false
        )

        return when (pingResult) {
            is AiResult.Success -> {
                clearCache()
                val saved = if (!rawApiKey.isNullOrBlank()) {
                    vault.saveConfigAndKey(
                        apiKey = candidateKey,
                        provider = provider,
                        modelName = normalizedModel,
                        customEndpointUrl = customEndpointUrl.trim(),
                        isValidated = true,
                        realtimeGrammarEnabled = realtimeGrammarEnabled
                    )
                } else {
                    vault.updateProviderSettingsWithoutReplacingKey(
                        provider = provider,
                        modelName = normalizedModel,
                        customEndpointUrl = customEndpointUrl.trim(),
                        isValidated = true,
                        realtimeGrammarEnabled = realtimeGrammarEnabled
                    )
                }
                AiResult.Success(saved)
            }

            is AiResult.Failure -> {
                // If user was re-validating an existing key and it failed auth, mark it invalid locally
                if (rawApiKey.isNullOrBlank() && pingResult.error is AiServiceError.InvalidApiKey) {
                    vault.updateValidationStatus(false)
                }
                AiResult.Failure(pingResult.error)
            }
        }
    }

    override suspend fun improveTone(
        text: String,
        tone: AiToneStyle,
        documentLanguage: String,
        bypassCache: Boolean
    ): AiResult<AiTransformResult> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            return AiResult.Failure(AiServiceError.Unknown("Selecciona o escribe texto antes de usar el asistente de IA."))
        }
        val action = AiAssistAction.ImproveTone(tone)
        return runTextTransform(
            action = action,
            text = cleaned,
            documentLanguage = documentLanguage,
            bypassCache = bypassCache,
            temperature = 0.4,
            systemInstruction = buildToneSystemPrompt(tone, documentLanguage),
            summaryNote = "Tono ajustado a ${tone.labelEs.lowercase()}"
        )
    }

    override suspend fun smartRewrite(
        text: String,
        mode: AiRewriteMode,
        documentLanguage: String,
        bypassCache: Boolean
    ): AiResult<AiTransformResult> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            return AiResult.Failure(AiServiceError.Unknown("Selecciona o escribe texto antes de usar el asistente de IA."))
        }
        val action = AiAssistAction.SmartRewrite(mode)
        return runTextTransform(
            action = action,
            text = cleaned,
            documentLanguage = documentLanguage,
            bypassCache = bypassCache,
            temperature = if (mode == AiRewriteMode.CONCISE) 0.35 else 0.55,
            systemInstruction = buildRewriteSystemPrompt(mode, documentLanguage),
            summaryNote = "Reescritura: ${mode.labelEs.lowercase()}"
        )
    }

    override suspend fun checkGrammarAndSpelling(
        paragraphId: String,
        text: String,
        documentLanguage: String,
        bypassCache: Boolean
    ): AiResult<AiGrammarResult> {
        val cleaned = text.trim()
        if (cleaned.length < 4) {
            return AiResult.Success(
                AiGrammarResult(
                    sourceParagraphId = paragraphId,
                    sourceText = text,
                    correctedText = text,
                    issues = emptyList(),
                    fromCache = true,
                    latencyMs = 0L
                )
            )
        }

        val config = vault.loadConfigSnapshot()
        if (!config.isAiActive) {
            return AiResult.Failure(AiServiceError.MissingApiKey)
        }
        val apiKey = vault.readDecryptedApiKey()
            ?: return AiResult.Failure(AiServiceError.MissingApiKey)

        val cacheKey = hashCacheKey(config, AiAssistAction.GrammarCheck.cacheKey, documentLanguage, cleaned)
        if (!bypassCache) {
            grammarCache.get(cacheKey)?.let { cached ->
                return AiResult.Success(
                    cached.copy(
                        sourceParagraphId = paragraphId,
                        sourceText = text,
                        fromCache = true,
                        latencyMs = 0L
                    )
                )
            }
        }

        val startedAt = clockMs()
        val systemPrompt = buildGrammarSystemPrompt(documentLanguage)
        val completion = executeCompletion(
            config = config,
            apiKey = apiKey,
            systemInstruction = systemPrompt,
            userPrompt = cleaned,
            temperature = 0.1,
            maxOutputTokens = estimateMaxTokens(cleaned, multiplier = 2.2, minTokens = 256, maxTokens = 1400),
            expectJsonObject = true
        )

        return when (completion) {
            is AiResult.Failure -> {
                if (completion.error is AiServiceError.InvalidApiKey) {
                    vault.updateValidationStatus(false)
                }
                AiResult.Failure(completion.error)
            }

            is AiResult.Success -> {
                val parsed = parseGrammarJson(
                    rawResponse = completion.data,
                    paragraphId = paragraphId,
                    originalText = text,
                    latencyMs = (clockMs() - startedAt).coerceAtLeast(0L)
                ) ?: return AiResult.Failure(AiServiceError.ResponseParseError)

                grammarCache.put(cacheKey, parsed)
                AiResult.Success(parsed)
            }
        }
    }

    private suspend fun runTextTransform(
        action: AiAssistAction,
        text: String,
        documentLanguage: String,
        bypassCache: Boolean,
        temperature: Double,
        systemInstruction: String,
        summaryNote: String
    ): AiResult<AiTransformResult> {
        val config = vault.loadConfigSnapshot()
        if (!config.isAiActive) {
            return AiResult.Failure(AiServiceError.MissingApiKey)
        }
        val apiKey = vault.readDecryptedApiKey()
            ?: return AiResult.Failure(AiServiceError.MissingApiKey)

        val cacheKey = hashCacheKey(config, action.cacheKey, documentLanguage, text)
        if (!bypassCache) {
            transformCache.get(cacheKey)?.let { cached ->
                return AiResult.Success(cached.copy(fromCache = true, latencyMs = 0L))
            }
        }

        val startedAt = clockMs()
        val completion = executeCompletion(
            config = config,
            apiKey = apiKey,
            systemInstruction = systemInstruction,
            userPrompt = text,
            temperature = temperature,
            maxOutputTokens = estimateMaxTokens(text, multiplier = 1.8, minTokens = 220, maxTokens = 1600),
            expectJsonObject = false
        )

        return when (completion) {
            is AiResult.Failure -> {
                if (completion.error is AiServiceError.InvalidApiKey) {
                    vault.updateValidationStatus(false)
                }
                AiResult.Failure(completion.error)
            }

            is AiResult.Success -> {
                val cleanedOutput = sanitizeGeneratedText(completion.data)
                if (cleanedOutput.isBlank()) {
                    return AiResult.Failure(AiServiceError.ResponseParseError)
                }
                val result = AiTransformResult(
                    action = action,
                    originalText = text,
                    resultText = cleanedOutput,
                    summaryNote = summaryNote,
                    fromCache = false,
                    latencyMs = (clockMs() - startedAt).coerceAtLeast(0L)
                )
                transformCache.put(cacheKey, result)
                AiResult.Success(result)
            }
        }
    }

    private suspend fun executeCompletion(
        config: AiConfigSnapshot,
        apiKey: String,
        systemInstruction: String,
        userPrompt: String,
        temperature: Double,
        maxOutputTokens: Int,
        expectJsonObject: Boolean
    ): AiResult<String> {
        val modelError = AiEndpointValidator.validateModelName(config.modelName)
        if (modelError != null) return AiResult.Failure(modelError)

        val (url, headers, body) = when (config.provider) {
            AiProvider.GEMINI -> buildGeminiRequest(
                model = config.modelName,
                apiKey = apiKey,
                systemInstruction = systemInstruction,
                userPrompt = userPrompt,
                temperature = temperature,
                maxOutputTokens = maxOutputTokens,
                expectJsonObject = expectJsonObject
            )

            AiProvider.OPENAI -> buildOpenAiRequest(
                url = AiProvider.OPENAI.defaultBaseUrl,
                model = config.modelName,
                apiKey = apiKey,
                systemInstruction = systemInstruction,
                userPrompt = userPrompt,
                temperature = temperature,
                maxOutputTokens = maxOutputTokens,
                expectJsonObject = expectJsonObject
            )

            AiProvider.CUSTOM_OPENAI_COMPATIBLE -> {
                AiEndpointValidator.validateCustomEndpoint(config.customEndpointUrl)?.let {
                    return AiResult.Failure(it)
                }
                buildOpenAiRequest(
                    url = config.customEndpointUrl.trim(),
                    model = config.modelName,
                    apiKey = apiKey,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    temperature = temperature,
                    maxOutputTokens = maxOutputTokens,
                    expectJsonObject = expectJsonObject
                )
            }
        }

        val totalAttempts = (maxRetryAttempts + 1).coerceAtLeast(1)
        var lastError: AiServiceError = AiServiceError.Unknown("Sin respuesta del proveedor.")

        for (attempt in 0 until totalAttempts) {
            try {
                val response = transport.postJson(url, headers, body)
                if (response.code in 200..299) {
                    val extracted = when (config.provider) {
                        AiProvider.GEMINI -> extractGeminiText(response.body)
                        AiProvider.OPENAI, AiProvider.CUSTOM_OPENAI_COMPATIBLE -> extractOpenAiText(response.body)
                    }
                    return if (!extracted.isNullOrBlank()) {
                        AiResult.Success(extracted)
                    } else {
                        AiResult.Failure(AiServiceError.ResponseParseError)
                    }
                }

                lastError = mapHttpError(
                    code = response.code,
                    responseBody = response.body,
                    retryAfterSeconds = response.retryAfterSeconds,
                    provider = config.provider,
                    activeKey = apiKey
                )
                if (!lastError.isRetryable || attempt == totalAttempts - 1) {
                    return AiResult.Failure(lastError)
                }

                val waitMs = computeRetryDelayMs(attempt, response.retryAfterSeconds)
                retryDelayProvider(waitMs)
            } catch (ce: CancellationException) {
                throw ce
            } catch (ste: SocketTimeoutException) {
                lastError = AiServiceError.Timeout
                if (attempt == totalAttempts - 1) return AiResult.Failure(lastError)
                retryDelayProvider(computeRetryDelayMs(attempt, null))
            } catch (uhe: UnknownHostException) {
                lastError = AiServiceError.NetworkUnavailable
                if (attempt == totalAttempts - 1) return AiResult.Failure(lastError)
                retryDelayProvider(computeRetryDelayMs(attempt, null))
            } catch (ioe: IOException) {
                lastError = AiServiceError.NetworkUnavailable
                if (attempt == totalAttempts - 1) return AiResult.Failure(lastError)
                retryDelayProvider(computeRetryDelayMs(attempt, null))
            } catch (t: Throwable) {
                val safeMsg = AiSecretSanitizer.redact(t.message.orEmpty(), apiKey)
                return AiResult.Failure(AiServiceError.Unknown(safeMsg))
            }
        }

        return AiResult.Failure(lastError)
    }

    private fun computeRetryDelayMs(attemptIndex: Int, retryAfterSeconds: Int?): Long {
        if (retryAfterSeconds != null && retryAfterSeconds > 0) {
            return (retryAfterSeconds.coerceAtMost(4) * 1000L)
        }
        return when (attemptIndex) {
            0 -> 650L
            1 -> 1500L
            else -> 2400L
        }
    }

    private fun mapHttpError(
        code: Int,
        responseBody: String,
        retryAfterSeconds: Int?,
        provider: AiProvider,
        activeKey: String
    ): AiServiceError {
        val lower = responseBody.lowercase()
        val apiErrorMsg = extractErrorMessage(responseBody, activeKey)
        return when (code) {
            401, 403 -> AiServiceError.InvalidApiKey(provider.labelEs)
            400 -> {
                if (lower.contains("api key") || lower.contains("api_key_invalid") || lower.contains("invalid_api_key")) {
                    AiServiceError.InvalidApiKey(provider.labelEs)
                } else if (lower.contains("model") && lower.contains("not found")) {
                    AiServiceError.InvalidEndpoint("El modelo configurado no existe o no está disponible en ${provider.labelEs}.")
                } else {
                    AiServiceError.Unknown(apiErrorMsg.ifBlank { "Solicitud rechazada por ${provider.labelEs} (HTTP 400)." })
                }
            }
            404 -> AiServiceError.InvalidEndpoint("Endpoint o modelo no encontrado en ${provider.labelEs} (HTTP 404).")
            429 -> {
                if (lower.contains("insufficient_quota") || lower.contains("billing")) {
                    AiServiceError.QuotaExceeded(provider.labelEs)
                } else {
                    AiServiceError.RateLimited(retryAfterSeconds)
                }
            }
            500, 502, 503, 504 -> AiServiceError.ServiceUnavailable(code)
            else -> AiServiceError.Unknown(
                apiErrorMsg.ifBlank { "Error HTTP $code al consultar ${provider.labelEs}." }
            )
        }
    }

    private fun extractErrorMessage(body: String, activeKey: String): String {
        val parsed = runCatching {
            val root = JSONObject(body)
            val errObj = root.optJSONObject("error")
            errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: root.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull().orEmpty()
        return AiSecretSanitizer.redact(parsed, activeKey).take(180)
    }

    private fun buildGeminiRequest(
        model: String,
        apiKey: String,
        systemInstruction: String,
        userPrompt: String,
        temperature: Double,
        maxOutputTokens: Int,
        expectJsonObject: Boolean
    ): Triple<String, Map<String, String>, String> {
        val cleanModel = model.removePrefix("models/")
        val url = "${AiProvider.GEMINI.defaultBaseUrl}/models/$cleanModel:generateContent"
        // Always pass Gemini API key in header (never in URL query string)
        val headers = mapOf(
            "Content-Type" to "application/json",
            "x-goog-api-key" to apiKey
        )
        val generationConfig = JSONObject().apply {
            put("temperature", temperature)
            put("maxOutputTokens", maxOutputTokens)
            if (expectJsonObject) {
                put("responseMimeType", "application/json")
            }
        }
        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                )
            )
            put("generationConfig", generationConfig)
        }
        return Triple(url, headers, payload.toString())
    }

    private fun buildOpenAiRequest(
        url: String,
        model: String,
        apiKey: String,
        systemInstruction: String,
        userPrompt: String,
        temperature: Double,
        maxOutputTokens: Int,
        expectJsonObject: Boolean
    ): Triple<String, Map<String, String>, String> {
        val headers = mapOf(
            "Content-Type" to "application/json",
            "Authorization" to "Bearer $apiKey"
        )
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", systemInstruction))
            .put(JSONObject().put("role", "user").put("content", userPrompt))

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("temperature", temperature)
            put("max_tokens", maxOutputTokens)
            if (expectJsonObject) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }
        return Triple(url, headers, payload.toString())
    }

    private fun extractGeminiText(body: String): String? {
        return runCatching {
            val root = JSONObject(body)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts") ?: return null
            buildString {
                for (i in 0 until parts.length()) {
                    val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
                    if (partText.isNotEmpty()) append(partText)
                }
            }.trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun extractOpenAiText(body: String): String? {
        return runCatching {
            val root = JSONObject(body)
            val choices = root.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            choices.getJSONObject(0)
                .optJSONObject("message")
                ?.optString("content")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun parseGrammarJson(
        rawResponse: String,
        paragraphId: String,
        originalText: String,
        latencyMs: Long
    ): AiGrammarResult? {
        val jsonCandidate = extractJsonObjectCandidate(rawResponse) ?: return null
        return runCatching {
            val root = JSONObject(jsonCandidate)
            val corrected = root.optString("correctedText", "").trim().ifBlank { originalText }
            val issuesArray = root.optJSONArray("issues") ?: JSONArray()
            val issues = mutableListOf<AiGrammarIssue>()
            for (i in 0 until issuesArray.length()) {
                val obj = issuesArray.optJSONObject(i) ?: continue
                val orig = obj.optString("original", "").trim()
                val sugg = obj.optString("suggestion", "").trim()
                val expl = obj.optString("explanation", "").trim()
                val cat = obj.optString("category", "Ortografía").trim().ifBlank { "Ortografía" }
                if (orig.isNotEmpty() && sugg.isNotEmpty() && orig != sugg) {
                    issues += AiGrammarIssue(
                        id = UUID.randomUUID().toString(),
                        originalFragment = orig,
                        suggestedReplacement = sugg,
                        explanation = expl.ifBlank { "Sugerencia de corrección" },
                        category = cat
                    )
                }
            }
            AiGrammarResult(
                sourceParagraphId = paragraphId,
                sourceText = originalText,
                correctedText = corrected,
                issues = issues,
                fromCache = false,
                latencyMs = latencyMs
            )
        }.getOrNull()
    }

    private fun extractJsonObjectCandidate(raw: String): String? {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return trimmed.substring(start, end + 1)
    }

    private fun sanitizeGeneratedText(raw: String): String {
        return raw.trim()
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
            .removeSurrounding("\"")
            .trim()
    }

    private fun buildToneSystemPrompt(tone: AiToneStyle, language: String): String {
        val instruction = when (tone) {
            AiToneStyle.FORMAL -> "Reescribe el texto con tono formal, profesional y cortés, evitando coloquialismos."
            AiToneStyle.CLARITY -> "Reescribe el texto maximizando claridad, precisión y legibilidad con frases directas."
            AiToneStyle.PERSUASIVE -> "Reescribe el texto con tono persuasivo, convincente y orientado a la acción, sin exageraciones falsas."
            AiToneStyle.ACADEMIC -> "Reescribe el texto con registro académico, objetivo y preciso."
        }
        return "Eres un editor profesional en $language. $instruction Conserva todos los hechos, datos, cifras y el significado original. Devuelve ÚNICAMENTE el texto final sin explicaciones ni comillas."
    }

    private fun buildRewriteSystemPrompt(mode: AiRewriteMode, language: String): String {
        val instruction = when (mode) {
            AiRewriteMode.PARAPHRASE -> "Parafrasea el texto con vocabulario y estructura renovados manteniendo fielmente el sentido original."
            AiRewriteMode.FLUENCY -> "Mejora la fluidez, cohesión y naturalidad de lectura del texto conservando su contenido."
            AiRewriteMode.CONCISE -> "Sintetiza el texto eliminando redundancias y preservando todas las ideas clave."
            AiRewriteMode.EXPAND -> "Amplía y desarrolla el texto con mayor claridad y matices útiles sin inventar datos concretos."
        }
        return "Eres un asistente de redacción experto en $language. $instruction Devuelve ÚNICAMENTE el texto reescrito sin encabezados ni comentarios."
    }

    private fun buildGrammarSystemPrompt(language: String): String {
        return "Eres un corrector ortográfico y gramatical experto en $language. Analiza el texto del usuario y detecta errores de ortografía, acentuación, concordancia, gramática o puntuación. Responde EXCLUSIVAMENTE con un objeto JSON válido con este formato exacto: {\"correctedText\":\"texto completo corregido\",\"issues\":[{\"original\":\"fragmento exacto con error\",\"suggestion\":\"fragmento corregido\",\"explanation\":\"explicación breve\",\"category\":\"Ortografía|Gramática|Puntuación|Estilo\"}]}. Si el texto es correcto, devuelve issues vacío y correctedText igual al texto original."
    }

    private fun estimateMaxTokens(text: String, multiplier: Double, minTokens: Int, maxTokens: Int): Int {
        val approxInputTokens = (text.length / 3.5).toInt().coerceAtLeast(32)
        return (approxInputTokens * multiplier).toInt().coerceIn(minTokens, maxTokens)
    }

    private fun hashCacheKey(
        config: AiConfigSnapshot,
        actionKey: String,
        language: String,
        text: String
    ): String {
        val raw = "${config.provider.name}|${config.modelName}|${config.customEndpointUrl}|$actionKey|$language|$text"
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(StandardCharsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
