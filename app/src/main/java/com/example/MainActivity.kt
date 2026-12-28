package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.presentation.EditorScreen
import com.example.presentation.viewmodel.EditorViewModel
import com.example.ui.theme.WordStudioTheme

class MainActivity : ComponentActivity() {

    private val documentRepository by lazy {
        val db = WordDatabase.getInstance(applicationContext)
        LocalDocumentRepository(db.documentDao(), db.revisionDao())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val prefs = getSharedPreferences("wordstudio_prefs", MODE_PRIVATE)
        val initialDarkMode = prefs.getBoolean("dark_mode_enabled", false)

        setContent {
            val editorViewModel: EditorViewModel = viewModel(
                factory = EditorViewModel.Factory(
                    repository = documentRepository,
                    initialDarkMode = initialDarkMode,
                    onPersistDarkMode = { enabled ->
                        prefs.edit().putBoolean("dark_mode_enabled", enabled).apply()
                    }
                )
            )
            val uiState by editorViewModel.uiState.collectAsStateWithLifecycle()
            WordStudioTheme(darkTheme = uiState.isDarkMode) {
                EditorScreen(viewModel = editorViewModel)
            }
        }
    }
}
