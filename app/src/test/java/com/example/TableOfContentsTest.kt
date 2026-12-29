package com.example

import android.content.Context
import androidx.compose.ui.text.TextRange
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.docx.DocxService
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.data.serializer.DocumentJsonMapper
import com.example.domain.engine.TocService
import com.example.domain.model.DocumentModel
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableOfContentsBlock
import com.example.domain.model.TextRun
import com.example.domain.model.TocLeaderStyle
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
import java.io.File
import java.util.zip.ZipFile

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TableOfContentsTest {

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
    fun detectsHeadingsLevels1To5AndIgnoresNormalSubtitleAndBlankHeadings() {
        val doc = DocumentModel(
            title = "Informe Jerárquico",
            blocks = listOf(
                ParagraphBlock(id = "h1", runs = listOf(TextRun("Capítulo 1")), styleType = ParagraphStyleType.HEADING_1),
                ParagraphBlock(id = "sub", runs = listOf(TextRun("Subtítulo explicativo")), styleType = ParagraphStyleType.SUBTITLE),
                ParagraphBlock(id = "norm", runs = listOf(TextRun("Párrafo normal de cuerpo")), styleType = ParagraphStyleType.NORMAL),
                ParagraphBlock(id = "quote", runs = listOf(TextRun("Cita textual")), styleType = ParagraphStyleType.QUOTE),
                ParagraphBlock(id = "blank", runs = listOf(TextRun("   \t  ")), styleType = ParagraphStyleType.HEADING_1),
                ParagraphBlock(id = "h2", runs = listOf(TextRun("Sección 1.1")), styleType = ParagraphStyleType.HEADING_2),
                ParagraphBlock(id = "h3", runs = listOf(TextRun("Apartado 1.1.1")), styleType = ParagraphStyleType.HEADING_3),
                ParagraphBlock(id = "h4", runs = listOf(TextRun("Detalle 1.1.1.1")), styleType = ParagraphStyleType.HEADING_4),
                ParagraphBlock(id = "h5", runs = listOf(TextRun("Nota 1.1.1.1.1")), styleType = ParagraphStyleType.HEADING_5)
            )
        )

        // Default maxLevel = 3, includeSubtitle = false
        val defaultEntries = TocService.extractEntries(doc, maxLevel = 3, includeSubtitle = false)
        assertEquals(3, defaultEntries.size)
        assertEquals(listOf("h1", "h2", "h3"), defaultEntries.map { it.id })
        assertEquals(listOf(1, 2, 3), defaultEntries.map { it.level })
        assertEquals(listOf("Capítulo 1", "Sección 1.1", "Apartado 1.1.1"), defaultEntries.map { it.title })

        // Complete maxLevel = 5, includeSubtitle = false
        val fullEntries = TocService.extractEntries(doc, maxLevel = 5, includeSubtitle = false)
        assertEquals(5, fullEntries.size)
        assertEquals(listOf("h1", "h2", "h3", "h4", "h5"), fullEntries.map { it.id })
        assertEquals(listOf(1, 2, 3, 4, 5), fullEntries.map { it.level })

        // Optional includeSubtitle = true includes SUBTITLE as level 2
        val withSubtitle = TocService.extractEntries(doc, maxLevel = 3, includeSubtitle = true)
        assertTrue(withSubtitle.any { it.id == "sub" && it.level == 2 })
        assertFalse(withSubtitle.any { it.id == "blank" || it.id == "norm" || it.id == "quote" })
    }

    @Test
    fun calculatesRealPageNumbersAcrossManualPageBreaks() {
        val doc = DocumentModel(
            title = "Documento Paginado",
            blocks = listOf(
                ParagraphBlock(id = "h1", runs = listOf(TextRun("Introducción")), styleType = ParagraphStyleType.HEADING_1),
                ParagraphBlock(id = "p1", runs = listOf(TextRun("Contenido página uno.")), styleType = ParagraphStyleType.NORMAL),
                PageBreakBlock(id = "pb1"),
                ParagraphBlock(id = "h2", runs = listOf(TextRun("Metodología")), styleType = ParagraphStyleType.HEADING_1),
                ParagraphBlock(id = "h2_1", runs = listOf(TextRun("Diseño experimental")), styleType = ParagraphStyleType.HEADING_2),
                PageBreakBlock(id = "pb2"),
                ParagraphBlock(id = "h3", runs = listOf(TextRun("Conclusiones")), styleType = ParagraphStyleType.HEADING_1)
            )
        )

        val withToc = TocService.insertOrReplaceToc(
            document = doc,
            insertIndex = 0,
            maxLevel = 3,
            leaderStyle = TocLeaderStyle.DOTS
        )
        val toc = TocService.findFirstTocBlock(withToc)
        assertNotNull(toc)
        assertFalse(toc!!.isOutdated)
        assertEquals(4, toc.entries.size)
        assertEquals(1, toc.entries[0].pageNumber)
        assertEquals("Introducción", toc.entries[0].title)
        assertEquals(2, toc.entries[1].pageNumber)
        assertEquals("Metodología", toc.entries[1].title)
        assertEquals(2, toc.entries[2].pageNumber)
        assertEquals("Diseño experimental", toc.entries[2].title)
        assertEquals(3, toc.entries[3].pageNumber)
        assertEquals("Conclusiones", toc.entries[3].title)
    }

    @Test
    fun jsonRoundTripAndDocxExportPreserveTocBlockAndAnchors() {
        runBlocking {
            val baseDoc = DocumentModel(
                id = "doc-toc-export",
                title = "Manual Técnico",
                blocks = listOf(
                    ParagraphBlock(id = "h1", runs = listOf(TextRun("Arquitectura")), styleType = ParagraphStyleType.HEADING_1),
                    PageBreakBlock(id = "pb1"),
                    ParagraphBlock(id = "h2", runs = listOf(TextRun("Componentes")), styleType = ParagraphStyleType.HEADING_2)
                )
            )
            val withToc = TocService.insertOrReplaceToc(
                document = baseDoc,
                insertIndex = 0,
                maxLevel = 5,
                includeSubtitle = true,
                leaderStyle = TocLeaderStyle.DASHES
            )

            // 1. JSON round-trip
            val encoded = DocumentJsonMapper.toJson(withToc)
            val decoded = DocumentJsonMapper.fromJson(encoded)
            assertNotNull(decoded)
            val decodedToc = TocService.findFirstTocBlock(decoded!!)
            assertNotNull(decodedToc)
            assertEquals("Tabla de contenido", decodedToc!!.title)
            assertEquals(5, decodedToc.maxLevel)
            assertTrue(decodedToc.includeSubtitle)
            assertEquals(TocLeaderStyle.DASHES, decodedToc.leaderStyle)
            assertEquals(2, decodedToc.entries.size)
            assertEquals("h1", decodedToc.entries[0].id)
            assertEquals(1, decodedToc.entries[0].pageNumber)
            assertEquals("h2", decodedToc.entries[1].id)
            assertEquals(2, decodedToc.entries[1].pageNumber)

            // 2. DOCX export contains TOC title, entries, leader style, and page numbers
            val docxService = DocxService(context)
            val docxBytes = docxService.exportToBytes(withToc)
            val outFile = File(context.cacheDir, "toc_export_test.docx")
            outFile.writeBytes(docxBytes)
            assertTrue(outFile.exists())

            ZipFile(outFile).use { zip ->
                val xml = zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().use { it.readText() }
                assertTrue(xml.contains("Tabla de contenido"))
                assertTrue(xml.contains("Arquitectura"))
                assertTrue(xml.contains("Componentes"))
                assertTrue(xml.contains("w:leader=\"hyphen\""))
            }
            outFile.delete()
        }
    }

    @Test
    fun viewModelInsertRefreshUndoRedoAndRemoveToc() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(
            repository = repo,
            tocAutoUpdateDebounceMs = 500L,
            tocHighlightDurationMs = 1100L
        )
        waitForEditorReady(vm)
        createAndWaitForBlankDocument(vm)

        // Open TOC options dialog
        vm.openTocOptions()
        assertEquals(EditorDialog.TocOptions, vm.uiState.value.activeDialog)
        vm.dismissDialog()

        // Create a heading paragraph
        val firstParaId = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first().id
        vm.onParagraphSelectionChanged(firstParaId, TextRange(0))
        vm.onParagraphTextChanged(firstParaId, "Resumen Ejecutivo", TextRange(17))
        vm.applyStylePreset(ParagraphStyleType.HEADING_1)

        // Insert automatic TOC
        vm.insertAutomaticToc(maxLevel = 3, leaderStyle = TocLeaderStyle.DOTS)
        val insertedToc = TocService.findFirstTocBlock(vm.uiState.value.document)
        assertNotNull(insertedToc)
        assertEquals(1, insertedToc!!.entries.size)
        assertEquals("Resumen Ejecutivo", insertedToc.entries.first().title)
        assertFalse(insertedToc.isOutdated)

        // Undo removes TOC, Redo restores TOC
        assertTrue(vm.uiState.value.canUndo)
        vm.undo()
        assertNull(TocService.findFirstTocBlock(vm.uiState.value.document))
        assertTrue(vm.uiState.value.canRedo)
        vm.redo()
        assertNotNull(TocService.findFirstTocBlock(vm.uiState.value.document))

        // Remove TOC cleanly
        vm.removeTableOfContents()
        assertNull(TocService.findFirstTocBlock(vm.uiState.value.document))
    }

    @Test
    fun viewModelReactiveOutdatedFlagAnd500msDebouncedAutoUpdate() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(
            repository = repo,
            tocAutoUpdateDebounceMs = 500L,
            tocHighlightDurationMs = 1100L
        )
        waitForEditorReady(vm)
        createAndWaitForBlankDocument(vm)

        val headingId = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first().id
        vm.onParagraphSelectionChanged(headingId, TextRange(0))
        vm.onParagraphTextChanged(headingId, "Título Inicial", TextRange(14))
        vm.applyStylePreset(ParagraphStyleType.HEADING_1)

        vm.insertAutomaticToc(maxLevel = 3, leaderStyle = TocLeaderStyle.DOTS)
        assertFalse(TocService.findFirstTocBlock(vm.uiState.value.document)!!.isOutdated)

        // Editing heading text while auto-update is OFF immediately marks TOC as outdated
        vm.onParagraphTextChanged(headingId, "Título Actualizado", TextRange(18))
        val outdatedToc = TocService.findFirstTocBlock(vm.uiState.value.document)!!
        assertTrue(outdatedToc.isOutdated)
        assertEquals("Título Inicial", outdatedToc.entries.first().title)

        // Manual refresh updates entries and clears outdated flag
        vm.refreshTableOfContents()
        val manuallyRefreshed = TocService.findFirstTocBlock(vm.uiState.value.document)!!
        assertFalse(manuallyRefreshed.isOutdated)
        assertEquals("Título Actualizado", manuallyRefreshed.entries.first().title)

        // Enable 500ms debounced auto-update and edit heading again
        vm.setAutoUpdateTocEnabled(true)
        vm.onParagraphTextChanged(headingId, "Título Auto-Refrescado", TextRange(22))
        assertTrue(TocService.findFirstTocBlock(vm.uiState.value.document)!!.isOutdated)

        // Before 500ms, still outdated
        advanceTimeBy(300L)
        assertTrue(TocService.findFirstTocBlock(vm.uiState.value.document)!!.isOutdated)

        // After 500ms debounce completes, automatically refreshed!
        advanceTimeBy(250L)
        advanceUntilIdle()
        val autoRefreshed = TocService.findFirstTocBlock(vm.uiState.value.document)!!
        assertFalse(autoRefreshed.isOutdated)
        assertEquals("Título Auto-Refrescado", autoRefreshed.entries.first().title)
    }

    @Test
    fun viewModelNavigateToTocEntryUpdatesPageSelectionAndTemporaryHighlight() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(
            repository = repo,
            tocAutoUpdateDebounceMs = 500L,
            tocHighlightDurationMs = 1000L
        )
        waitForEditorReady(vm)
        createAndWaitForBlankDocument(vm)

        // Build a 2-page document: Heading 1 on Page 1, PageBreak, Heading 2 on Page 2
        val p1Id = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first().id
        vm.onParagraphSelectionChanged(p1Id, TextRange(0))
        vm.onParagraphTextChanged(p1Id, "Sección Uno", TextRange(11))
        vm.applyStylePreset(ParagraphStyleType.HEADING_1)

        vm.insertPageBreak()
        val p2Id = vm.uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .last()
            .id
        vm.onParagraphSelectionChanged(p2Id, TextRange(0))
        vm.onParagraphTextChanged(p2Id, "Sección Dos", TextRange(11))
        vm.applyStylePreset(ParagraphStyleType.HEADING_1)

        vm.insertAutomaticToc(maxLevel = 3, leaderStyle = TocLeaderStyle.DOTS)
        assertEquals(1, vm.uiState.value.currentPageNumber)

        val toc = TocService.findFirstTocBlock(vm.uiState.value.document)!!
        val entryPage2 = toc.entries.first { it.title == "Sección Dos" }
        assertEquals(2, entryPage2.pageNumber)

        // Tap TOC row for "Sección Dos"
        vm.navigateToTocEntry(entryPage2)
        assertEquals(2, vm.uiState.value.currentPageNumber)
        assertEquals(entryPage2.id, vm.uiState.value.selection.blockId)
        assertEquals(entryPage2.id, vm.uiState.value.highlightedBlockId)

        // Highlight automatically clears after ~1s fade
        advanceTimeBy(1100L)
        advanceUntilIdle()
        assertNull(vm.uiState.value.highlightedBlockId)
    }

    @Test
    fun viewModelPageBreakAdvancesCursorAndTocDeselectionWorks() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(
            repository = repo,
            tocAutoUpdateDebounceMs = 500L,
            tocHighlightDurationMs = 900L
        )
        waitForEditorReady(vm)
        createAndWaitForBlankDocument(vm)

        val p1Id = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first().id
        vm.onParagraphSelectionChanged(p1Id, TextRange(0))
        vm.onParagraphTextChanged(p1Id, "Capítulo Inicial", TextRange(16))
        vm.applyStylePreset(ParagraphStyleType.HEADING_1)

        // Inserting page break automatically places cursor on the new paragraph on Page 2
        vm.insertPageBreak()
        assertEquals(2, vm.uiState.value.currentPageNumber)
        val p2Id = vm.uiState.value.selection.blockId!!
        assertTrue(p2Id != p1Id)
        vm.onParagraphTextChanged(p2Id, "Capítulo Dos", TextRange(12))
        vm.applyStylePreset(ParagraphStyleType.HEADING_1)

        // Insert TOC -> TOC is selected; clearTocSelection deselects cleanly
        vm.insertAutomaticToc(maxLevel = 3)
        val tocId = TocService.findFirstTocBlock(vm.uiState.value.document)!!.id
        assertEquals(tocId, vm.uiState.value.selection.blockId)

        vm.clearTocSelection()
        assertNull(vm.uiState.value.selection.blockId)

        // Tablet outline jumpToBlock selects TOC, then jumps to Page 2 heading with highlight
        vm.jumpToBlock(tocId)
        assertEquals(tocId, vm.uiState.value.selection.blockId)
        assertEquals(1, vm.uiState.value.currentPageNumber)

        vm.jumpToBlock(p2Id)
        assertEquals(p2Id, vm.uiState.value.selection.blockId)
        assertEquals(2, vm.uiState.value.currentPageNumber)
        assertEquals(p2Id, vm.uiState.value.highlightedBlockId)
    }
}
