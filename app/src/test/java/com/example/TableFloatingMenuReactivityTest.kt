package com.example

import android.content.Context
import androidx.compose.ui.text.TextRange
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.TableBlock
import com.example.presentation.viewmodel.EditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
class TableFloatingMenuReactivityTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var db: WordDatabase

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, WordDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun waitForEditorReady(vm: EditorViewModel) {
        repeat(40) {
            testDispatcher.scheduler.advanceUntilIdle()
            if (!vm.uiState.value.isLoading && vm.uiState.value.document.blocks.isNotEmpty()) {
                return
            }
            Thread.sleep(5)
        }
    }

    private fun createAndWaitForBlankDocument(vm: EditorViewModel) {
        val previousId = vm.uiState.value.document.id
        vm.createNewDocument()
        repeat(60) {
            testDispatcher.scheduler.advanceUntilIdle()
            if (vm.uiState.value.document.id != previousId &&
                vm.uiState.value.document.blocks.isNotEmpty()
            ) {
                return
            }
            Thread.sleep(5)
        }
    }

    @Test
    fun clearTableSelectionDismissesActiveTableAndCellRangeCleanly() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(repository = repo)
        waitForEditorReady(vm)
        createAndWaitForBlankDocument(vm)

        vm.insertTable(rowCount = 2, colCount = 2, caption = "Tabla de prueba", includeHeader = true, bandedRows = false)
        val table = vm.uiState.value.document.blocks.filterIsInstance<TableBlock>().firstOrNull()
        assertNotNull(table)

        val cell0 = table!!.rows[0].cells[0].id
        val cell1 = table.rows[1].cells[1].id

        // Select a multi-cell range -> table floating menu becomes active
        vm.selectTableCellRange(table.id, cell0, cell1)
        assertEquals(table.id, vm.uiState.value.selection.blockId)
        assertEquals(cell0, vm.uiState.value.selection.cellId)
        assertEquals(cell1, vm.uiState.value.selection.rangeEndCellId)

        // Outside tap calls clearTableSelection -> clears blockId, cellId, rangeEndCellId
        vm.clearTableSelection()
        assertNull(vm.uiState.value.selection.blockId)
        assertNull(vm.uiState.value.selection.cellId)
        assertNull(vm.uiState.value.selection.rangeEndCellId)
        assertFalse(vm.uiState.value.isContextMenuVisible)
    }

    @Test
    fun tappingOutsideParagraphImmediatelyClosesSelectedTableWithoutInterfering() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(repository = repo)
        waitForEditorReady(vm)
        createAndWaitForBlankDocument(vm)

        val paragraphId = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first().id
        vm.insertTable(rowCount = 2, colCount = 2, caption = "Datos", includeHeader = true, bandedRows = false)
        val table = vm.uiState.value.document.blocks.filterIsInstance<TableBlock>().first()
        val firstCellId = table.rows.first().cells.first().id

        // Select table cell
        vm.selectTableCell(table.id, firstCellId)
        assertEquals(table.id, vm.uiState.value.selection.blockId)

        // Tap paragraph outside table -> selection moves to paragraph and table is deselected
        vm.onParagraphSelectionChanged(paragraphId, TextRange(0))
        assertEquals(paragraphId, vm.uiState.value.selection.blockId)
        assertNull(vm.uiState.value.selection.cellId)
        assertNull(vm.uiState.value.selection.rangeEndCellId)

        // Calling clearTableSelection when a paragraph is selected is a safe no-op
        vm.clearTableSelection()
        assertTrue(vm.uiState.value.selection.blockId == paragraphId)
        advanceUntilIdle()
    }
}
