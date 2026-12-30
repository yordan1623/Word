package com.example

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ai.AiWritingService
import com.example.data.ai.EncryptedApiKeyStore
import com.example.data.autosave.AutosaveService
import com.example.data.backup.LibraryBackupService
import com.example.data.docx.DocxService
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.data.storage.StorageFolderService
import com.example.presentation.EditorScreen
import com.example.presentation.viewmodel.EditorViewModel
import com.example.ui.theme.WordStudioTheme

class MainActivity : ComponentActivity() {

    private val documentRepository by lazy {
        val db = WordDatabase.getInstance(applicationContext)
        LocalDocumentRepository(db.documentDao(), db.revisionDao())
    }

    private val docxService by lazy {
        DocxService(applicationContext)
    }

    private val autosaveService by lazy {
        AutosaveService(applicationContext)
    }

    private val storageFolderService by lazy {
        StorageFolderService(applicationContext, docxService)
    }

    private val libraryBackupService by lazy {
        LibraryBackupService(applicationContext)
    }

    private val aiWritingService by lazy {
        AiWritingService(vault = EncryptedApiKeyStore(applicationContext))
    }

    private val prefs by lazy {
        getSharedPreferences("wordstudio_prefs", MODE_PRIVATE)
    }

    internal val editorViewModel: EditorViewModel by viewModels {
        EditorViewModel.Factory(
            repository = documentRepository,
            initialDarkMode = prefs.getBoolean("dark_mode_enabled", false),
            onPersistDarkMode = { enabled ->
                prefs.edit().putBoolean("dark_mode_enabled", enabled).apply()
            },
            docxService = docxService,
            autosaveService = autosaveService,
            storageFolderService = storageFolderService,
            backupService = libraryBackupService,
            aiService = aiWritingService
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        AutosaveService.schedulePeriodicCleanup(applicationContext)

        setContent {
            val uiState by editorViewModel.uiState.collectAsStateWithLifecycle()
            WordStudioTheme(darkTheme = uiState.isDarkMode) {
                EditorScreen(viewModel = editorViewModel)
            }
        }

        handleIncomingDocxIntent(
            incomingIntent = intent,
            isActivityRecreated = savedInstanceState != null
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingDocxIntent(
            incomingIntent = intent,
            isActivityRecreated = false
        )
    }

    private fun handleIncomingDocxIntent(
        incomingIntent: Intent?,
        isActivityRecreated: Boolean
    ) {
        when (val decision = resolveExternalDocxIntent(incomingIntent, isActivityRecreated)) {
            ExternalDocxIntentDecision.Ignore -> Unit
            ExternalDocxIntentDecision.InvalidUri -> {
                editorViewModel.showToast("No se pudo abrir el archivo Word: no se recibió una ruta válida.")
            }
            is ExternalDocxIntentDecision.Import -> {
                editorViewModel.importDocxFromUri(decision.uri)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Configuration & orientation transitions (mobile/tablet landscape & portrait) are handled
        // in-place without recreating MainActivity; ViewModel, Compose state, cursor, and zoom remain intact.
    }

    override fun onResume() {
        super.onResume()
        editorViewModel.onAppResumed()
    }

    override fun onPause() {
        super.onPause()
        editorViewModel.flushPendingSave()
    }

    override fun onStop() {
        super.onStop()
        editorViewModel.flushPendingSave()
    }

    internal sealed interface ExternalDocxIntentDecision {
        data object Ignore : ExternalDocxIntentDecision
        data object InvalidUri : ExternalDocxIntentDecision
        data class Import(val uri: Uri) : ExternalDocxIntentDecision
    }

    companion object {
        internal const val EXTRA_DOCX_INTENT_HANDLED = "com.example.EXTRA_DOCX_INTENT_HANDLED"

        internal fun resolveExternalDocxIntent(
            incomingIntent: Intent?,
            isActivityRecreated: Boolean
        ): ExternalDocxIntentDecision {
            if (incomingIntent == null) return ExternalDocxIntentDecision.Ignore
            if (incomingIntent.action != Intent.ACTION_VIEW) return ExternalDocxIntentDecision.Ignore
            // Do not re-import the same launch intent when the activity/screen is recreated
            // or relaunched from the Android Recents history stack.
            if (isActivityRecreated) return ExternalDocxIntentDecision.Ignore
            if ((incomingIntent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
                return ExternalDocxIntentDecision.Ignore
            }

            val alreadyHandled = runCatching {
                incomingIntent.getBooleanExtra(EXTRA_DOCX_INTENT_HANDLED, false)
            }.getOrDefault(false)
            if (alreadyHandled) return ExternalDocxIntentDecision.Ignore

            // Mark consumed immediately so subsequent lifecycle events or duplicate dispatches ignore it.
            runCatching { incomingIntent.putExtra(EXTRA_DOCX_INTENT_HANDLED, true) }

            val uri = extractIncomingUri(incomingIntent)
                ?: return ExternalDocxIntentDecision.InvalidUri
            return ExternalDocxIntentDecision.Import(uri)
        }

        internal fun extractIncomingUri(intent: Intent): Uri? {
            intent.data?.let { return it }
            val clipData = intent.clipData
            if (clipData != null && clipData.itemCount > 0) {
                clipData.getItemAt(0)?.uri?.let { return it }
            }
            return null
        }
    }
}
