package com.example

import android.content.Context
import androidx.compose.ui.text.TextRange
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.domain.model.ParagraphBlock
import com.example.presentation.state.AppScreen
import com.example.presentation.state.EditorDialog
import com.example.presentation.state.RibbonTab
import com.example.presentation.state.SaveStatus
import com.example.presentation.viewmodel.EditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FileBackstageNavigationTest {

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

    private fun waitUntil(maxAttempts: Int = 80, condition: () -> Boolean) {
        repeat(maxAttempts) {
            testDispatcher.scheduler.advanceUntilIdle()
            if (condition()) return
            Thread.sleep(10)
        }
    }

    private fun createReadyViewModel(): EditorViewModel {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(repository = repo)
        waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.document.blocks.isNotEmpty() }
        vm.returnToEditor()
        testDispatcher.scheduler.advanceUntilIdle()
        return vm
    }

    @Test
    fun selectingFileTabOpensDedicatedFileBackstageAndPreservesPreviousRibbonTab() = runTest(testDispatcher) {
        val vm = createReadyViewModel()

        vm.selectTab(RibbonTab.INSERT)
        assertEquals(AppScreen.EDITOR, vm.uiState.value.currentScreen)
        assertEquals(RibbonTab.INSERT, vm.uiState.value.activeTab)

        vm.selectTab(RibbonTab.FILE)
        assertEquals(AppScreen.FILE_BACKSTAGE, vm.uiState.value.currentScreen)
        assertEquals(
            "Opening File Backstage must preserve the previous editing ribbon tab",
            RibbonTab.INSERT,
            vm.uiState.value.activeTab
        )
        assertFalse(vm.uiState.value.isContextMenuVisible)

        vm.closeFileBackstage()
        assertEquals(AppScreen.EDITOR, vm.uiState.value.currentScreen)
        assertEquals(RibbonTab.INSERT, vm.uiState.value.activeTab)
    }

    @Test
    fun quickAccessActionsWorkInsideFileBackstageWithoutLeavingScreen() = runTest(testDispatcher) {
        val vm = createReadyViewModel()
        val firstPara = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first()
        val originalText = firstPara.plainText

        vm.onParagraphTextChanged(firstPara.id, "Texto modificado para prueba", TextRange(28))
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value.canUndo)

        vm.openFileBackstage()
        assertEquals(AppScreen.FILE_BACKSTAGE, vm.uiState.value.currentScreen)

        // Undo and Redo from the replicated TopAppBar quick-access icons
        vm.undo()
        assertEquals(AppScreen.FILE_BACKSTAGE, vm.uiState.value.currentScreen)
        val afterUndoText = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first().plainText
        assertEquals(originalText, afterUndoText)
        assertTrue(vm.uiState.value.canRedo)

        vm.redo()
        assertEquals(AppScreen.FILE_BACKSTAGE, vm.uiState.value.currentScreen)
        val afterRedoText = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first().plainText
        assertEquals("Texto modificado para prueba", afterRedoText)

        // Dark mode toggle and Save Now stay cleanly in File Backstage
        val wasDark = vm.uiState.value.isDarkMode
        vm.toggleDarkMode()
        assertEquals(!wasDark, vm.uiState.value.isDarkMode)
        assertEquals(AppScreen.FILE_BACKSTAGE, vm.uiState.value.currentScreen)

        vm.saveNow()
        waitUntil { vm.uiState.value.saveStatus == SaveStatus.SAVED }
        assertEquals(SaveStatus.SAVED, vm.uiState.value.saveStatus)
        assertEquals(AppScreen.FILE_BACKSTAGE, vm.uiState.value.currentScreen)
    }

    @Test
    fun documentCreationDuplicationAndStartHomeTransitionOutOfFileBackstage() = runTest(testDispatcher) {
        val vm = createReadyViewModel()
        val initialDocId = vm.uiState.value.document.id

        // 1. Duplicating from File Backstage opens the new copy in the editor
        vm.openFileBackstage()
        assertEquals(AppScreen.FILE_BACKSTAGE, vm.uiState.value.currentScreen)

        vm.duplicateCurrentDocument()
        waitUntil { vm.uiState.value.document.id != initialDocId && vm.uiState.value.currentScreen == AppScreen.EDITOR }
        val duplicatedDocId = vm.uiState.value.document.id
        assertNotEquals(initialDocId, duplicatedDocId)
        assertEquals(AppScreen.EDITOR, vm.uiState.value.currentScreen)

        // 2. Creating a new blank document from File Backstage returns to the editor
        vm.openFileBackstage()
        vm.createNewDocument()
        waitUntil { vm.uiState.value.document.id != duplicatedDocId && vm.uiState.value.currentScreen == AppScreen.EDITOR }
        assertEquals(AppScreen.EDITOR, vm.uiState.value.currentScreen)

        // 3. Navigating to Start Home from File Backstage switches cleanly to START_HOME
        vm.openFileBackstage()
        vm.openDialog(EditorDialog.WordStats)
        assertEquals(EditorDialog.WordStats, vm.uiState.value.activeDialog)
        vm.closeFileBackstage()
        assertEquals(EditorDialog.None, vm.uiState.value.activeDialog)
        assertEquals(AppScreen.EDITOR, vm.uiState.value.currentScreen)

        vm.openFileBackstage()
        vm.navigateToStartHome()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(AppScreen.START_HOME, vm.uiState.value.currentScreen)
    }
}
