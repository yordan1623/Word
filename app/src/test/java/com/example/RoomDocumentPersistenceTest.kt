package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.domain.engine.TableEngine
import com.example.domain.model.DocumentModel
import com.example.domain.model.MarginPreset
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSetup
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderLineType
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableBorders
import com.example.domain.model.TableCellPadding
import com.example.domain.model.TextRun
import com.example.domain.model.TextScript
import com.example.domain.model.TextStyleFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomDocumentPersistenceTest {

    private lateinit var database: WordDatabase
    private lateinit var repository: LocalDocumentRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = WordDatabase.createInMemory(context)
        repository = LocalDocumentRepository(database.documentDao(), database.revisionDao())
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun saveAndLoadComplexDocumentRoundTripsLosslesslyInRoom() = runTest {
        val baseTable = TableEngine.createTable(
            rowCount = 3,
            colCount = 3,
            caption = "Matriz Financiera",
            includeHeader = true,
            bandedRows = true,
            borders = TableBorders(
                style = TableBorderStyle.ALL_GRID,
                lineType = TableBorderLineType.DOUBLE,
                widthDp = 1.5f,
                colorArgb = 0xFF1F497DL
            ),
            cellPadding = TableCellPadding.RELAXED
        )
        val mergedTable = TableEngine.mergeRange(
            baseTable,
            baseTable.rows[0].cells[0].id,
            baseTable.rows[1].cells[1].id
        ).let { TableEngine.adjustColumnWeight(it, 1, 0.5f) }

        val complexDoc = DocumentModel(
            id = "doc-complex-1",
            title = "Arquitectura_Final.docx",
            language = "Español (México)",
            pageSetup = PageSetup(
                marginPreset = MarginPreset.WIDE,
                orientation = PageOrientation.LANDSCAPE,
                showRulers = true
            ),
            blocks = listOf(
                ParagraphBlock(
                    id = "p1",
                    styleType = ParagraphStyleType.HEADING_1,
                    runs = listOf(
                        TextRun("Informe ", TextStyleFormat(isBold = true, fontSizePt = 19f)),
                        TextRun("2026", TextStyleFormat(script = TextScript.SUPERSCRIPT, highlightColorArgb = 0xFFFFF176L))
                    )
                ),
                mergedTable,
                PageBreakBlock(id = "pb1")
            )
        )

        repository.saveDocument(complexDoc)
        val reloaded = repository.getDocumentById("doc-complex-1")

        assertNotNull(reloaded)
        assertEquals("Arquitectura_Final.docx", reloaded!!.title)
        assertEquals(MarginPreset.WIDE, reloaded.pageSetup.marginPreset)
        assertEquals(PageOrientation.LANDSCAPE, reloaded.pageSetup.orientation)

        val reloadedPara = reloaded.blocks[0] as ParagraphBlock
        assertEquals(2, reloadedPara.runs.size)
        assertEquals(TextScript.SUPERSCRIPT, reloadedPara.runs[1].format.script)
        assertEquals(0xFFFFF176L, reloadedPara.runs[1].format.highlightColorArgb)

        val reloadedTable = reloaded.blocks[1] as TableBlock
        assertEquals("Matriz Financiera", reloadedTable.caption)
        assertEquals(TableBorderLineType.DOUBLE, reloadedTable.borders.lineType)
        assertEquals(TableCellPadding.RELAXED, reloadedTable.cellPadding)
        assertEquals(2, reloadedTable.rows[0].cells[0].rowSpan)
        assertEquals(2, reloadedTable.rows[0].cells[0].colSpan)
        assertTrue(reloadedTable.rows[1].cells[1].isMergedContinuation)
        assertEquals(1.5f, reloadedTable.resolvedColumnWeights[1], 0.01f)
    }

    @Test
    fun listSearchPinAndRevisionHistoryWorkWithCascadeDelete() = runTest {
        val docA = repository.createBlankDocument("Acta_Reunion")
        val docB = repository.createTemplateDocument("Informe_KPI")

        // Pin docA so it sorts first ahead of newer docB
        repository.togglePin(docA.id, pinned = true)
        val all = repository.observeDocumentSummaries().first()
        assertEquals(2, all.size)
        assertEquals(docA.id, all.first().id)
        assertTrue(all.first().isPinned)

        // SQLite search filters cleanly by title or snippet
        val searchResults = repository.searchDocumentSummaries("KPI").first()
        assertEquals(1, searchResults.size)
        assertEquals(docB.id, searchResults.first().id)
        assertEquals(1, searchResults.first().tableCount)

        // Save snapshot, mutate document, then restore earlier snapshot from Room
        repository.saveRevisionSnapshot(docB, "Checkpoint v1")
        val mutated = docB.copy(title = "Informe_Modificado.docx")
        repository.saveDocument(mutated)
        assertEquals("Informe_Modificado.docx", repository.getDocumentById(docB.id)?.title)

        val revisions = repository.observeRevisions(docB.id).first()
        assertTrue(revisions.any { it.label == "Checkpoint v1" })
        val checkpoint = revisions.first { it.label == "Checkpoint v1" }

        val restored = repository.restoreRevision(checkpoint.id)
        assertNotNull(restored)
        assertEquals("Informe_KPI.docx", restored!!.title)

        // Deleting parent cascades to revisions cleanly
        repository.deleteDocument(docB.id)
        assertNull(repository.getDocumentById(docB.id))
        assertTrue(repository.observeRevisions(docB.id).first().isEmpty())
    }

    @Test
    fun saveAndLoadImageBlockPreservesWrapModeGeometryAndOpacity() = runTest {
        val imageBlock = com.example.domain.model.ImageBlock(
            id = "img-room-1",
            localFilePath = "/data/user/0/com.example/files/document_images/sample.png",
            caption = "Gráfico Q4",
            naturalWidthPx = 1200,
            naturalHeightPx = 600,
            widthDp = 210f,
            heightDp = 105f,
            lockAspectRatio = false,
            wrapMode = com.example.domain.model.ImageWrapMode.BEHIND,
            offsetXFraction = 0.75f,
            offsetYDp = 128f,
            wrapMarginDp = 16f,
            opacity = 0.35f
        )
        val doc = DocumentModel(
            id = "doc-img-1",
            title = "ConImagenes.docx",
            blocks = listOf(
                ParagraphBlock(id = "p-img-1", runs = listOf(TextRun("Contenido con marca de agua."))),
                imageBlock
            )
        )
        repository.saveDocument(doc)
        val reloaded = repository.getDocumentById("doc-img-1")
        assertNotNull(reloaded)
        val restoredImg = reloaded!!.blocks.filterIsInstance<com.example.domain.model.ImageBlock>().firstOrNull()
        assertNotNull(restoredImg)
        assertEquals(imageBlock.localFilePath, restoredImg!!.localFilePath)
        assertEquals(com.example.domain.model.ImageWrapMode.BEHIND, restoredImg.wrapMode)
        assertEquals(false, restoredImg.lockAspectRatio)
        assertEquals(210f, restoredImg.widthDp, 0.01f)
        assertEquals(105f, restoredImg.heightDp, 0.01f)
        assertEquals(0.75f, restoredImg.offsetXFraction, 0.001f)
        assertEquals(128f, restoredImg.offsetYDp, 0.01f)
        assertEquals(16f, restoredImg.wrapMarginDp, 0.01f)
        assertEquals(0.35f, restoredImg.opacity, 0.001f)
    }

    @Test
    fun editorViewModelPreservesDocumentCursorZoomAndSettingsAcrossStateRestoration() {
        val sharedHandle = androidx.lifecycle.SavedStateHandle()
        val firstVm = com.example.presentation.viewmodel.EditorViewModel(
            repository = repository,
            savedStateHandle = sharedHandle
        )

        // Wait for initial seeded document load
        awaitCondition { !firstVm.uiState.value.isLoading }

        val initialPara = firstVm.uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .first()
        val editedText = "Texto editado antes de rotar el teléfono a horizontal"

        firstVm.returnToEditor()
        firstVm.onParagraphTextChanged(
            initialPara.id,
            editedText,
            androidx.compose.ui.text.TextRange(editedText.length)
        )
        firstVm.onParagraphSelectionChanged(initialPara.id, androidx.compose.ui.text.TextRange(6, 13))
        firstVm.setZoomPercent(135)
        firstVm.setPageSize(com.example.domain.model.PageSizePreset.LETTER)
        firstVm.setOrientation(PageOrientation.LANDSCAPE)
        firstVm.flushPendingSave()

        // Wait for Room persistence and SavedStateHandle sync
        awaitCondition {
            firstVm.uiState.value.saveStatus == com.example.presentation.state.SaveStatus.SAVED &&
                sharedHandle.get<Int>("state_zoom_percent") == 135 &&
                sharedHandle.get<Int>("state_sel_end") == 13
        }

        // Simulate full ViewModel recreation with the same SavedStateHandle & local Room storage
        val restoredVm = com.example.presentation.viewmodel.EditorViewModel(
            repository = repository,
            savedStateHandle = sharedHandle
        )
        awaitCondition { !restoredVm.uiState.value.isLoading }

        val restored = restoredVm.uiState.value
        val restoredPara = restored.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .first { it.id == initialPara.id }

        assertEquals(com.example.presentation.state.AppScreen.EDITOR, restored.currentScreen)
        assertEquals(135, restored.zoomPercent)
        assertEquals(com.example.domain.model.PageSizePreset.LETTER, restored.document.pageSetup.pageSize)
        assertEquals(PageOrientation.LANDSCAPE, restored.document.pageSetup.orientation)
        assertEquals(editedText, restoredPara.plainText)
        assertEquals(initialPara.id, restored.selection.blockId)
        assertEquals(6, restored.selection.startOffset)
        assertEquals(13, restored.selection.endOffset)
    }

    @Test
    fun clearImageSelectionDeselectsActiveImageAndPreservesParagraphSelection() {
        val vm = com.example.presentation.viewmodel.EditorViewModel(repository)
        awaitCondition { !vm.uiState.value.isLoading }

        val firstPara = vm.uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .first()

        // Calling clearImageSelection when a paragraph is selected must keep paragraph selection intact
        vm.onParagraphSelectionChanged(firstPara.id, androidx.compose.ui.text.TextRange(0, 0))
        vm.clearImageSelection()
        assertEquals(firstPara.id, vm.uiState.value.selection.blockId)

        // Insert & select an image, then tap outside -> clearImageSelection clears active image selection
        vm.insertImage(
            com.example.data.media.ImportedImageAsset(
                localFilePath = "/tmp/test_image.png",
                naturalWidthPx = 600,
                naturalHeightPx = 400,
                initialWidthDp = 220f,
                initialHeightDp = 146f
            )
        )
        val insertedImage = vm.uiState.value.document.blocks
            .filterIsInstance<com.example.domain.model.ImageBlock>()
            .first()
        assertEquals(insertedImage.id, vm.uiState.value.selection.blockId)

        vm.clearImageSelection()
        assertNull(vm.uiState.value.selection.blockId)
    }

    private fun awaitCondition(timeoutMs: Long = 3000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            if (predicate()) return
            Thread.sleep(25L)
        }
        assertTrue("Condition did not become true within ${timeoutMs}ms", predicate())
    }
}
