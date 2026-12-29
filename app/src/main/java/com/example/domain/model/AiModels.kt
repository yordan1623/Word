package com.example.domain.model

enum class AiProvider(
    val labelEs: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val keyPlaceholder: String,
    val requiresCustomUrl: Boolean = false
) {
    GEMINI(
        labelEs = "Google Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyPlaceholder = "Clave API de Gemini (ej. AIza...)"
    ),
    OPENAI(
        labelEs = "OpenAI",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1/chat/completions",
        keyPlaceholder = "Clave API de OpenAI (ej. sk-...)"
    ),
    CUSTOM_OPENAI_COMPATIBLE(
        labelEs = "Endpoint HTTPS compatible",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "",
        keyPlaceholder = "Clave Bearer de tu proveedor HTTPS",
        requiresCustomUrl = true
    )
}

enum class AiToneStyle(val labelEs: String, val descriptionEs: String) {
    FORMAL("Formal", "Registro profesional, cortés y ejecutivo"),
    CLARITY("Claridad", "Directo, preciso y fácil de comprender"),
    PERSUASIVE("Persuasivo", "Convincente, sólido y orientado a resultados"),
    ACADEMIC("Académico", "Objetivo, riguroso y con precisión técnica")
}

enum class AiRewriteMode(val labelEs: String, val descriptionEs: String) {
    PARAPHRASE("Parafrasear", "Reescribe con vocabulario distinto conservando el sentido original"),
    FLUENCY("Mejorar fluidez", "Mejora ritmo y cohesión sin alterar las ideas"),
    CONCISE("Sintetizar", "Reduce extensión manteniendo la información esencial"),
    EXPAND("Ampliar", "Desarrolla las ideas con mayor detalle y claridad")
}

sealed interface AiAssistAction {
    val labelEs: String
    val cacheKey: String

    data class ImproveTone(val tone: AiToneStyle) : AiAssistAction {
        override val labelEs: String get() = "Tono: ${tone.labelEs}"
        override val cacheKey: String get() = "tone_${tone.name}"
    }

    data class SmartRewrite(val mode: AiRewriteMode) : AiAssistAction {
        override val labelEs: String get() = "Reescritura: ${mode.labelEs}"
        override val cacheKey: String get() = "rewrite_${mode.name}"
    }

    data object GrammarCheck : AiAssistAction {
        override val labelEs: String = "Corrección gramatical y ortográfica"
        override val cacheKey: String = "grammar_check"
    }
}

data class AiGrammarIssue(
    val id: String,
    val originalFragment: String,
    val suggestedReplacement: String,
    val explanation: String,
    val category: String = "Ortografía"
)

data class AiGrammarResult(
    val sourceParagraphId: String,
    val sourceText: String,
    val correctedText: String,
    val issues: List<AiGrammarIssue>,
    val fromCache: Boolean = false,
    val latencyMs: Long = 0L
)

data class AiTransformResult(
    val action: AiAssistAction,
    val originalText: String,
    val resultText: String,
    val summaryNote: String = "",
    val fromCache: Boolean = false,
    val latencyMs: Long = 0L
)

/**
 * UI-safe snapshot of the user's custom AI API configuration.
 * Intentionally NEVER holds the plaintext API key.
 */
data class AiConfigSnapshot(
    val provider: AiProvider = AiProvider.GEMINI,
    val modelName: String = AiProvider.GEMINI.defaultModel,
    val customEndpointUrl: String = "",
    val isKeyConfigured: Boolean = false,
    val isKeyValidated: Boolean = false,
    val maskedApiKey: String = "",
    val validatedAtEpochMs: Long? = null,
    val realtimeGrammarEnabled: Boolean = true
) {
    val isAiActive: Boolean
        get() = isKeyConfigured && isKeyValidated
}

sealed class AiServiceError(
    val userMessageEs: String,
    val isRetryable: Boolean,
    val requiresKeyAttention: Boolean = false
) {
    data object MissingApiKey : AiServiceError(
        userMessageEs = "Configura y valida tu clave de API en Ajustes de IA para activar las herramientas inteligentes.",
        isRetryable = false,
        requiresKeyAttention = true
    )

    data class InvalidApiKey(val providerLabel: String) : AiServiceError(
        userMessageEs = "La clave de API de $providerLabel no es válida o no tiene permisos. Verifícala en Ajustes de IA.",
        isRetryable = false,
        requiresKeyAttention = true
    )

    data class QuotaExceeded(val providerLabel: String) : AiServiceError(
        userMessageEs = "Se alcanzó el límite de cuota o facturación en $providerLabel. Revisa tu cuenta o intenta más tarde.",
        isRetryable = false
    )

    data class RateLimited(val retryAfterSeconds: Int? = null) : AiServiceError(
        userMessageEs = if (retryAfterSeconds != null && retryAfterSeconds > 0) {
            "Demasiadas solicitudes consecutivas. Intenta nuevamente en ${retryAfterSeconds}s."
        } else {
            "El servicio de IA recibió demasiadas solicitudes. Reintenta en unos segundos."
        },
        isRetryable = true
    )

    data class ServiceUnavailable(val httpCode: Int) : AiServiceError(
        userMessageEs = "El servicio de IA no está disponible temporalmente (HTTP $httpCode). Puedes reintentar en unos segundos.",
        isRetryable = true
    )

    data object NetworkUnavailable : AiServiceError(
        userMessageEs = "Sin conexión a internet para consultar la IA. Tu documento local sigue seguro y editable sin conexión.",
        isRetryable = true
    )

    data object Timeout : AiServiceError(
        userMessageEs = "La solicitud de IA excedió el tiempo de espera. Reintenta para obtener una respuesta.",
        isRetryable = true
    )

    data class InvalidEndpoint(val reasonEs: String) : AiServiceError(
        userMessageEs = reasonEs,
        isRetryable = false,
        requiresKeyAttention = true
    )

    data object ResponseParseError : AiServiceError(
        userMessageEs = "No se pudo interpretar la respuesta del proveedor de IA. Intenta de nuevo.",
        isRetryable = true
    )

    data class Unknown(val safeDetail: String) : AiServiceError(
        userMessageEs = safeDetail.ifBlank {
            "Ocurrió un error inesperado al comunicarse con el servicio de IA."
        },
        isRetryable = true
    )
}

sealed interface AiResult<out T> {
    data class Success<T>(val data: T) : AiResult<T>
    data class Failure(val error: AiServiceError) : AiResult<Nothing>
}
