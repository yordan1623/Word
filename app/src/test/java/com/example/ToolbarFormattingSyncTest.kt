package com.example

import android.content.Context
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.domain.engine.FormattingEngine
import com.example.domain.model.DocumentModel
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.TextRun
import com.example.domain.model.TextStyleFormat
import com.example.presentation.viewmodel.EditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ToolbarFormattingSyncTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var database: WordDatabase
    private lateinit var repository: LocalDocumentRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = WordDatabase.createInMemory(context)
        repository = LocalDocumentRepository(database.documentDao(), database.revisionDao())
    }

    @After
    fun teardown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun extractFormatForSelectionHandlesRunBoundariesReversedAndMixedSelections() {
        val paragraph = ParagraphBlock(
            id = "p-1",
            runs = listOf(
                TextRun("Hola ", TextStyleFormat(isBold = false, isItalic = false, isUnderline = false)),
                TextRun("mundo", TextStyleFormat(isBold = true, isItalic = true, isUnderline = true)),
                TextRun("!", TextStyleFormat(isBold = false, isItalic = false, isUnderline = false))
            )
        )

        // Forward selection starting exactly on the run boundary [5, 10) ("mundo")
        val forwardBold = FormattingEngine.extractFormatForSelection(paragraph, 5, 10)
        assertTrue(forwardBold.isBold)
        assertTrue(forwardBold.isItalic)
        assertTrue(forwardBold.isUnderline)

        // Backward selection [10, 5) ("mundo")
        val backwardBold = FormattingEngine.extractFormatForSelection(paragraph, 10, 5)
        assertTrue(backwardBold.isBold)
        assertTrue(backwardBold.isItalic)
        assertTrue(backwardBold.isUnderline)

        // Mixed selection spanning normal + bold [3, 8) ("a mun") -> toggles should be inactive
        val mixed = FormattingEngine.extractFormatForSelection(paragraph, 3, 8)
        assertFalse(mixed.isBold)
        assertFalse(mixed.isItalic)
        assertFalse(mixed.isUnderline)

        // Collapsed caret immediately after "Hola " (offset 5) -> left-character affinity is normal
        val caretBeforeBold = FormattingEngine.extractFormatForSelection(paragraph, 5, 5)
        assertFalse(caretBeforeBold.isBold)

        // Collapsed caret inside/end of "mundo" (offset 10) -> left-character affinity is bold
        val caretAfterBold = FormattingEngine.extractFormatForSelection(paragraph, 10, 10)
        assertTrue(caretAfterBold.isBold)
        assertTrue(caretAfterBold.isItalic)
        assertTrue(caretAfterBold.isUnderline)
    }

    @Test
    fun viewModelToolbarTogglesSyncImmediatelyOnClickTypingDeletionSelectionAndUndoRedo() = runTest {
        val doc = DocumentModel(
            id = "doc-sync-1",
            title = "Prueba.docx",
            blocks = listOf(
                ParagraphBlock(
                    id = "p-sync",
                    runs = listOf(
                        TextRun("Hola ", TextStyleFormat()),
                        TextRun("mundo", TextStyleFormat(isBold = true))
                    )
                )
            )
        )
        repository.saveDocument(doc)
        val viewModel = EditorViewModel(repository = repository)
        advanceUntilIdle()
        viewModel.openDocumentById(doc.id)
        var attempts = 0
        while (viewModel.uiState.value.document.id != doc.id && attempts < 200) {
            advanceUntilIdle()
            Thread.sleep(10)
            attempts++
        }
        advanceUntilIdle()

        // 1. Selecting "mundo" [5, 10) immediately activates Bold
        viewModel.onParagraphSelectionChanged("p-sync", TextRange(5, 10))
        assertTrue(viewModel.uiState.value.activeFormat.isBold)
        assertFalse(viewModel.uiState.value.activeFormat.isItalic)

        // 2. Clicking Italic & Underline on selected range activates both immediately
        viewModel.toggleItalic()
        viewModel.toggleUnderline()
        assertTrue(viewModel.uiState.value.activeFormat.isBold)
        assertTrue(viewModel.uiState.value.activeFormat.isItalic)
        assertTrue(viewModel.uiState.value.activeFormat.isUnderline)

        // 3. Undoing Underline immediately turns Underline button off
        viewModel.undo()
        assertFalse(viewModel.uiState.value.activeFormat.isUnderline)
        assertTrue(viewModel.uiState.value.activeFormat.isItalic)

        // 4. Redoing Underline immediately turns Underline button back on
        viewModel.redo()
        assertTrue(viewModel.uiState.value.activeFormat.isUnderline)

        // 5. Moving caret to normal "Hola " (offset 2) immediately turns B/I/U off
        viewModel.onParagraphSelectionChanged("p-sync", TextRange(2, 2))
        assertFalse(viewModel.uiState.value.activeFormat.isBold)
        assertFalse(viewModel.uiState.value.activeFormat.isItalic)
        assertFalse(viewModel.uiState.value.activeFormat.isUnderline)

        // 6. Clicking Bold at collapsed caret arms Bold immediately & survives redundant IME selection callback
        viewModel.toggleBold()
        assertTrue(viewModel.uiState.value.activeFormat.isBold)
        viewModel.onParagraphSelectionChanged("p-sync", TextRange(2, 2))
        assertTrue("Pending bold toggle must survive redundant same-offset selection event", viewModel.uiState.value.activeFormat.isBold)

        // Typing a character stamps it bold without bolding surrounding "Hola "
        viewModel.onParagraphTextChanged("p-sync", "HoXla mundo", TextRange(3, 3))
        assertTrue(viewModel.uiState.value.activeFormat.isBold)
        val paraAfterType = viewModel.uiState.value.document.blocks.first() as ParagraphBlock
        assertFalse(FormattingEngine.extractFormatForSelection(paraAfterType, 0, 2).isBold)
        assertTrue(FormattingEngine.extractFormatForSelection(paraAfterType, 2, 3).isBold)

        // 7. Backspacing the newly inserted bold 'X' immediately turns Bold button back off
        viewModel.onParagraphTextChanged("p-sync", "Hola mundo", TextRange(2, 2))
        assertFalse(viewModel.uiState.value.activeFormat.isBold)
    }
}
