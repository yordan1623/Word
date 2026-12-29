package com.example

import android.content.Context
import androidx.compose.ui.text.TextRange
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiEndpointValidator
import com.example.data.ai.AiHttpResponse
import com.example.data.ai.AiHttpTransport
import com.example.data.ai.AiSecretSanitizer
import com.example.data.ai.AiWritingService
import com.example.data.ai.EncryptedApiKeyStore
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.domain.model.AiAssistAction
import com.example.domain.model.AiProvider
import com.example.domain.model.AiResult
import com.example.domain.model.AiRewriteMode
import com.example.domain.model.AiServiceError
import com.example.domain.model.AiToneStyle
import com.example.domain.model.ParagraphBlock
import com.example.presentation.state.EditorDialog
import com.example.presentation.viewmodel.EditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiAssistantAndVaultTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var vault: EncryptedApiKeyStore
    private lateinit var db: WordDatabase

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(EncryptedApiKeyStore.VAULT_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        vault = EncryptedApiKeyStore(context)
        db = Room.inMemoryDatabaseBuilder(context, WordDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun encryptedApiKeyStoreNeverStoresPlaintextAndDecryptsAccurately() {
        val rawSecret = "AIzaSyFakeTestKeyWordStudio9012"
        val snapshot = vault.saveConfigAndKey(
            apiKey = rawSecret,
            provider = AiProvider.GEMINI,
            modelName = "gemini-2.5-flash",
            customEndpointUrl = "",
            isValidated = true,
            realtimeGrammarEnabled = true
        )

        assertTrue(snapshot.isKeyConfigured)
        assertTrue(snapshot.isKeyValidated)
        assertTrue(snapshot.isAiActive)
        assertEquals("••••••••9012", snapshot.maskedApiKey)
        assertFalse(snapshot.maskedApiKey.contains("AIza"))

        // Inspect raw SharedPreferences storage: plaintext secret must NEVER exist on disk
        val rawPrefs = context.getSharedPreferences(EncryptedApiKeyStore.VAULT_PREFS_NAME, Context.MODE_PRIVATE)
        val allEntries = rawPrefs.all
        assertTrue(allEntries.isNotEmpty())
        allEntries.forEach { (k, v) ->
            val valueStr = v?.toString().orEmpty()
            assertFalse("Key $k leaked plaintext secret!", valueStr.contains(rawSecret))
            assertFalse("Key $k leaked secret prefix!", valueStr.contains("AIzaSyFake"))
        }

        // Decryption returns exact original key
        assertEquals(rawSecret, vault.readDecryptedApiKey())

        // Clearing wipes encrypted key and deactivates AI
        val cleared = vault.clearApiKey()
        assertFalse(cleared.isKeyConfigured)
        assertFalse(cleared.isAiActive)
        assertNull(vault.readDecryptedApiKey())
    }

    @Test
    fun customEndpointValidatorBlocksHttpPrivateAndLocalhostUrls() {
        assertNotNull(AiEndpointValidator.validateCustomEndpoint("http://api.example.com/v1/chat/completions"))
        assertNotNull(AiEndpointValidator.validateCustomEndpoint("https://localhost:8080/v1/chat/completions"))
        assertNotNull(AiEndpointValidator.validateCustomEndpoint("https://127.0.0.1/v1/chat/completions"))
        assertNotNull(AiEndpointValidator.validateCustomEndpoint("https://169.254.169.254/latest/meta-data"))
        assertNotNull(AiEndpointValidator.validateCustomEndpoint("https://192.168.1.50/v1/chat/completions"))
        assertNotNull(AiEndpointValidator.validateCustomEndpoint("https://10.0.0.12/v1/chat/completions"))
        assertNotNull(AiEndpointValidator.validateModelName("../evil/path"))

        assertNull(AiEndpointValidator.validateCustomEndpoint("https://api.example.com/v1/chat/completions"))
        assertNull(AiEndpointValidator.validateModelName("gemini-2.5-flash"))
    }

    @Test
    fun serviceRetriesTransient503ErrorsAndCachesIdenticalRequests() = runBlocking {
        val rawSecret = "AIzaSyRetryTestSecretKey8844"
        val recordedCalls = mutableListOf<Triple<String, Map<String, String>, String>>()
        val responses = ArrayDeque(
            listOf(
                // 1. Validation ping succeeds
                AiHttpResponse(200, geminiJson("OK")),
                // 2. Tone call fails twice with 503, succeeds on 3rd attempt
                AiHttpResponse(503, """{"error":{"message":"Service temporarily overloaded"}}"""),
                AiHttpResponse(503, """{"error":{"message":"Service temporarily overloaded"}}"""),
                AiHttpResponse(200, geminiJson("Estimado equipo, adjunto el informe ejecutivo correspondiente."))
            )
        )

        val fakeTransport = object : AiHttpTransport {
            override suspend fun postJson(
                url: String,
                headers: Map<String, String>,
                jsonBody: String
            ): AiHttpResponse {
                recordedCalls += Triple(url, headers, jsonBody)
                return responses.removeFirst()
            }
        }

        val service = AiWritingService(
            vault = vault,
            transport = fakeTransport,
            maxRetryAttempts = 2,
            retryDelayProvider = {}
        )

        val validation = service.validateAndSaveApiKey(
            rawApiKey = rawSecret,
            provider = AiProvider.GEMINI,
            modelName = "gemini-2.5-flash",
            customEndpointUrl = "",
            realtimeGrammarEnabled = true
        )
        assertTrue(validation is AiResult.Success)
        // Verify API key is sent in header and NEVER in URL query params
        val pingCall = recordedCalls.first()
        assertFalse(pingCall.first.contains("?key="))
        assertFalse(pingCall.first.contains(rawSecret))
        assertEquals(rawSecret, pingCall.second["x-goog-api-key"])

        val firstTone = service.improveTone(
            text = "Hola equipo aqui va el reporte",
            tone = AiToneStyle.FORMAL,
            documentLanguage = "Español"
        )
        assertTrue(firstTone is AiResult.Success)
        val firstData = (firstTone as AiResult.Success).data
        assertEquals("Estimado equipo, adjunto el informe ejecutivo correspondiente.", firstData.resultText)
        assertFalse(firstData.fromCache)
        assertEquals(4, recordedCalls.size) // 1 ping + 3 attempts

        // Repeat exact same request -> served instantaneously from LRU cache with 0 network calls
        val cachedTone = service.improveTone(
            text = "Hola equipo aqui va el reporte",
            tone = AiToneStyle.FORMAL,
            documentLanguage = "Español"
        )
        assertTrue(cachedTone is AiResult.Success)
        assertTrue((cachedTone as AiResult.Success).data.fromCache)
        assertEquals(0L, cachedTone.data.latencyMs)
        assertEquals(4, recordedCalls.size)
    }

    @Test
    fun invalidApiKey401DoesNotRetrySanitizesSecretsAndMarksKeyInactive() = runBlocking {
        val leakedSecret = "sk-proj-TestSensitiveKey999999"
        var callCount = 0
        val fakeTransport = object : AiHttpTransport {
            override suspend fun postJson(
                url: String,
                headers: Map<String, String>,
                jsonBody: String
            ): AiHttpResponse {
                callCount++
                return AiHttpResponse(
                    code = 401,
                    body = """{"error":{"message":"Incorrect API key provided: $leakedSecret"}}"""
                )
            }
        }

        val service = AiWritingService(
            vault = vault,
            transport = fakeTransport,
            maxRetryAttempts = 2,
            retryDelayProvider = {}
        )

        val result = service.validateAndSaveApiKey(
            rawApiKey = leakedSecret,
            provider = AiProvider.OPENAI,
            modelName = "gpt-4o-mini",
            customEndpointUrl = "",
            realtimeGrammarEnabled = true
        )

        assertTrue(result is AiResult.Failure)
        val err = (result as AiResult.Failure).error
        assertTrue(err is AiServiceError.InvalidApiKey)
        assertEquals(1, callCount) // Never retry 401 auth errors
        assertFalse(err.userMessageEs.contains(leakedSecret))
        assertFalse(vault.loadConfigSnapshot().isAiActive)

        // Verify sanitizer scrubs keys and bearer tokens
        val scrubbed = AiSecretSanitizer.redact("Failed with Bearer $leakedSecret and ?key=AIzaSy1234567890", leakedSecret)
        assertFalse(scrubbed.contains(leakedSecret))
        assertFalse(scrubbed.contains("AIzaSy1234567890"))
    }

    @Test
    fun smartRewriteAndGrammarJsonParsingWorkForOpenAiProvider() = runBlocking {
        val fakeKey = "sk-validOpenAiKey123456"
        val responses = ArrayDeque(
            listOf(
                AiHttpResponse(200, openAiJson("OK")),
                AiHttpResponse(200, openAiJson("El informe presenta hallazgos relevantes sobre el crecimiento anual.")),
                AiHttpResponse(
                    200,
                    openAiJson(
                        """{"correctedText":"Había mucha información útil en la reunión.","issues":[{"original":"Habian","suggestion":"Había","explanation":"Verbo haber impersonal en singular","category":"Gramática"},{"original":"informacion","suggestion":"información","explanation":"Falta tilde en palabra aguda","category":"Ortografía"}]}"""
                    )
                )
            )
        )
        val fakeTransport = object : AiHttpTransport {
            override suspend fun postJson(
                url: String,
                headers: Map<String, String>,
                jsonBody: String
            ): AiHttpResponse {
                assertEquals("Bearer $fakeKey", headers["Authorization"])
                return responses.removeFirst()
            }
        }

        val service = AiWritingService(
            vault = vault,
            transport = fakeTransport,
            retryDelayProvider = {}
        )

        assertTrue(
            service.validateAndSaveApiKey(
                rawApiKey = fakeKey,
                provider = AiProvider.OPENAI,
                modelName = "gpt-4o-mini",
                customEndpointUrl = "",
                realtimeGrammarEnabled = true
            ) is AiResult.Success
        )

        val rewrite = service.smartRewrite(
            text = "El reporte tiene datos muy importantes del crecimiento de este año.",
            mode = AiRewriteMode.PARAPHRASE
        )
        assertTrue(rewrite is AiResult.Success)
        assertEquals(
            "El informe presenta hallazgos relevantes sobre el crecimiento anual.",
            (rewrite as AiResult.Success).data.resultText
        )

        val grammar = service.checkGrammarAndSpelling(
            paragraphId = "p1",
            text = "Habian mucha informacion útil en la reunión."
        )
        assertTrue(grammar is AiResult.Success)
        val gData = (grammar as AiResult.Success).data
        assertEquals("Había mucha información útil en la reunión.", gData.correctedText)
        assertEquals(2, gData.issues.size)
        assertEquals("Habian", gData.issues[0].originalFragment)
        assertEquals("Había", gData.issues[0].suggestedReplacement)
    }

    @Test
    fun viewModelEndToEndGatesToolsAppliesToneAndRunsDebouncedLiveGrammar() = runTest(testDispatcher) {
        val fakeKey = "AIzaSyLiveEditorFlowKey5678"
        val fakeTransport = object : AiHttpTransport {
            override suspend fun postJson(
                url: String,
                headers: Map<String, String>,
                jsonBody: String
            ): AiHttpResponse {
                return when {
                    jsonBody.contains("\"Ping\"") -> AiHttpResponse(200, geminiJson("OK"))
                    jsonBody.contains("corrector ortográfico") -> AiHttpResponse(
                        200,
                        geminiJson(
                            """{"correctedText":"Esta reunión tiene información importante.","issues":[{"original":"reunion","suggestion":"reunión","explanation":"Lleva tilde","category":"Ortografía"},{"original":"informacion","suggestion":"información","explanation":"Lleva tilde","category":"Ortografía"}]}"""
                        )
                    )
                    else -> AiHttpResponse(
                        200,
                        geminiJson("La presente reunión contiene información relevante para el equipo.")
                    )
                }
            }
        }

        val service = AiWritingService(
            vault = vault,
            transport = fakeTransport,
            retryDelayProvider = {}
        )
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(
            repository = repo,
            aiService = service,
            liveGrammarDebounceMs = 20L
        )

        var loadAttempts = 0
        while (vm.uiState.value.isLoading && loadAttempts < 200) {
            advanceUntilIdle()
            Thread.sleep(5)
            loadAttempts++
        }
        assertFalse(vm.uiState.value.isLoading)

        // 1. Before configuring key, opening AI assistant redirects cleanly to AI Settings
        vm.openAiAssistant(AiAssistAction.ImproveTone(AiToneStyle.FORMAL), autoRun = true)
        assertEquals(EditorDialog.AiSettings, vm.uiState.value.activeDialog)
        assertFalse(vm.uiState.value.aiState.config.isAiActive)

        // 2. Validate & save key -> activates AI
        vm.validateAndSaveAiApiKey(
            rawApiKey = fakeKey,
            provider = AiProvider.GEMINI,
            modelName = "gemini-2.5-flash",
            customEndpointUrl = "",
            realtimeGrammarEnabled = true
        )
        advanceUntilIdle()
        assertTrue(vm.uiState.value.aiState.config.isAiActive)
        assertFalse(vm.uiState.value.aiState.isValidatingKey)

        // 3. Real-time debounced grammar detection triggers automatically on typing
        val firstParagraphId = vm.uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .first().id
        val typoText = "Esta reunion tiene informacion importante."
        vm.onParagraphTextChanged(firstParagraphId, typoText, TextRange(typoText.length))

        advanceTimeBy(100L)
        advanceUntilIdle()
        val liveGrammar = vm.uiState.value.aiState.liveGrammarResult
        assertNotNull(liveGrammar)
        assertEquals(2, liveGrammar!!.issues.size)

        // Apply all live grammar fixes directly to paragraph
        vm.applyAllLiveGrammarCorrections()
        advanceUntilIdle()
        val fixedParagraph = vm.uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .first { it.id == firstParagraphId }
        assertEquals("Esta reunión tiene información importante.", fixedParagraph.plainText)
        assertNull(vm.uiState.value.aiState.liveGrammarResult)

        // 4. Improve tone via AI Assistant and apply replacement with Undo support
        vm.openAiAssistant(AiAssistAction.ImproveTone(AiToneStyle.FORMAL), autoRun = true)
        assertEquals(EditorDialog.AiAssistant, vm.uiState.value.activeDialog)
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.aiState.transformResult)

        vm.applyAiResultToDocument(insertBelow = false)
        advanceUntilIdle()
        assertEquals(EditorDialog.None, vm.uiState.value.activeDialog)
        val afterTone = vm.uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .first { it.id == firstParagraphId }
        assertEquals("La presente reunión contiene información relevante para el equipo.", afterTone.plainText)

        // Undo reverts AI replacement cleanly
        vm.undo()
        advanceUntilIdle()
        val afterUndo = vm.uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .first { it.id == firstParagraphId }
        assertEquals("Esta reunión tiene información importante.", afterUndo.plainText)
    }

    private fun geminiJson(text: String): String {
        val escaped = text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        return """{"candidates":[{"content":{"parts":[{"text":"$escaped"}]}}]}"""
    }

    private fun openAiJson(text: String): String {
        val escaped = text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        return """{"choices":[{"message":{"role":"assistant","content":"$escaped"}}]}"""
    }
}
