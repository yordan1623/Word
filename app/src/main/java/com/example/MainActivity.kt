package com.example

import android.content.res.Configuration
import android.graphics.Color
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

    private val aiWritingService by lazy {
        AiWritingService(vault = EncryptedApiKeyStore(applicationContext))
    }

    private val prefs by lazy {
        getSharedPreferences("wordstudio_prefs", MODE_PRIVATE)
    }

    private val editorViewModel: EditorViewModel by viewModels {
        EditorViewModel.Factory(
            repository = documentRepository,
            initialDarkMode = prefs.getBoolean("dark_mode_enabled", false),
            onPersistDarkMode = { enabled ->
                prefs.edit().putBoolean("dark_mode_enabled", enabled).apply()
            },
            docxService = docxService,
            autosaveService = autosaveService,
            storageFolderService = storageFolderService,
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
}
