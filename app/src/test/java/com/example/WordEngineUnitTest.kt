package com.example

import com.example.domain.engine.DocumentAnalysisEngine
import com.example.domain.engine.FormattingEngine
import com.example.domain.engine.PaginationEngine
import com.example.domain.engine.UndoRedoManager
import com.example.domain.model.DocumentModel
import com.example.domain.model.ListStyleType
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableBlock
import com.example.domain.model.TableCellModel
import com.example.domain.model.TableRowModel
import com.example.domain.model.TextRun
import com.example.domain.model.TextStyleFormat
import com.example.domain.model.ViewLayoutMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordEngineUnitTest {

    @Test
    fun inlineFormattingSplitsAndPreservesSurroundingRuns() {
        val paragraph = ParagraphBlock(
            runs = listOf(TextRun("Hola mundo WordStudio", TextStyleFormat()))
        )

        val formatted = FormattingEngine.applyInlineFormat(paragraph, 5, 10) {
            it.copy(isBold = true, textColorArgb = 0xFF1F497DL)
        }

        assertEquals(3, formatted.runs.size)
        assertEquals("Hola ", formatted.runs[0].text)
        assertFalse(formatted.runs[0].format.isBold)
        assertEquals("mundo", formatted.runs[1].text)
        assertTrue(formatted.runs[1].format.isBold)
        assertEquals(" WordStudio", formatted.runs[2].text)
        assertFalse(formatted.runs[2].format.isBold)
    }

    @Test
    fun updateParagraphTextPreservesInlineSpansDuringEditing() {
        val base = ParagraphBlock(
            runs = listOf(
                TextRun("Hola ", TextStyleFormat()),
                TextRun("mundo", TextStyleFormat(isBold = true))
            )
        )
        val edited = FormattingEngine.updateParagraphText(
            paragraph = base,
            newText = "Hola gran mundo",
            activeTypingFormat = TextStyleFormat(isItalic = true)
        )

        assertEquals("Hola gran mundo", edited.plainText)
        assertTrue(edited.runs.any { it.text.contains("gran") && it.format.isItalic })
        assertTrue(edited.runs.any { it.text.contains("mundo") && it.format.isBold })
    }

    @Test
    fun paginationRespectsPageBreaksAndContinuousFlow() {
        val doc = DocumentModel(
            blocks = listOf(
                ParagraphBlock(runs = listOf(TextRun("Página uno"))),
                PageBreakBlock(),
                ParagraphBlock(runs = listOf(TextRun("Página dos"))),
                TableBlock(
                    caption = "Resumen",
                    rows = listOf(
                        TableRowModel(cells = listOf(TableCellModel(text = "Q1"), TableCellModel(text = "Q2")))
                    )
                )
            )
        )

        val printPages = PaginationEngine.paginate(doc, ViewLayoutMode.PRINT_LAYOUT)
        assertEquals(2, printPages.size)
        assertEquals(1, printPages[0].pageNumber)
        assertEquals(2, printPages[1].pageNumber)

        val continuous = PaginationEngine.paginate(doc, ViewLayoutMode.CONTINUOUS_FLOW)
        assertEquals(1, continuous.size)
        assertEquals(3, continuous[0].blocks.size)
    }

    @Test
    fun undoRedoAndWordStatsWorkAccurately() {
        val manager = UndoRedoManager()
        val v1 = DocumentModel(blocks = listOf(ParagraphBlock(runs = listOf(TextRun("Uno dos tres")))))
        val v2 = DocumentModel(
            blocks = listOf(
                ParagraphBlock(
                    runs = listOf(TextRun("Uno dos tres cuatro cinco")),
                    styleType = ParagraphStyleType.NORMAL,
                    listType = ListStyleType.BULLET
                )
            )
        )

        manager.recordSnapshot(v1)
        assertTrue(manager.canUndo)
        assertEquals(5, DocumentAnalysisEngine.computeStats(v2).wordCount)

        val undone = manager.undo(v2)
        assertEquals(v1, undone)
        assertTrue(manager.canRedo)

        val redone = manager.redo(v1)
        assertEquals(v2, redone)
    }

    @Test
    fun tableEngineMergesSplitsAndHandlesSpansAcrossRowColumnMutations() {
        val base = com.example.domain.engine.TableEngine.createTable(
            rowCount = 3,
            colCount = 3,
            caption = "Métricas"
        )
        val topLeft = base.rows[0].cells[0]
        val midCenter = base.rows[1].cells[1]

        // Merge 2x2 rectangle (rows 0..1, cols 0..1)
        val merged = com.example.domain.engine.TableEngine.mergeRange(base, topLeft.id, midCenter.id)
        val anchor = merged.rows[0].cells[0]
        assertEquals(2, anchor.rowSpan)
        assertEquals(2, anchor.colSpan)
        assertTrue(merged.rows[0].cells[1].isMergedContinuation)
        assertTrue(merged.rows[1].cells[0].isMergedContinuation)
        assertTrue(merged.rows[1].cells[1].isMergedContinuation)
        assertEquals(anchor.id, merged.rows[1].cells[1].mergedIntoCellId)

        // Inserting a row inside the vertical span should stretch rowSpan cleanly to 3
        val rowInserted = com.example.domain.engine.TableEngine.insertRow(merged, anchorRowIndex = 0, insertBelow = true)
        assertEquals(4, rowInserted.rows.size)
        assertEquals(3, rowInserted.rows[0].cells[0].rowSpan)
        assertEquals(anchor.id, rowInserted.rows[1].cells[0].mergedIntoCellId)

        // Inserting a column inside the horizontal span should stretch colSpan cleanly to 3
        val colInserted = com.example.domain.engine.TableEngine.insertColumn(rowInserted, anchorColIndex = 0, insertAfter = true)
        assertEquals(4, colInserted.columnCount)
        assertEquals(3, colInserted.rows[0].cells[0].colSpan)
        assertEquals(anchor.id, colInserted.rows[0].cells[1].mergedIntoCellId)

        // Splitting restores every covered cell to 1x1 non-continuation
        val split = com.example.domain.engine.TableEngine.splitCell(colInserted, anchor.id)
        assertEquals(1, split.rows[0].cells[0].rowSpan)
        assertEquals(1, split.rows[0].cells[0].colSpan)
        assertTrue(split.rows.flatten().none { it.isMergedContinuation })

        // Updating borders & column weights persists cleanly
        val styled = com.example.domain.engine.TableEngine.updateBorders(
            split,
            com.example.domain.model.TableBorders(
                style = com.example.domain.model.TableBorderStyle.HORIZONTAL_ONLY,
                lineType = com.example.domain.model.TableBorderLineType.DOUBLE,
                widthDp = 2.0f,
                colorArgb = 0xFF1F497DL
            )
        )
        assertEquals(com.example.domain.model.TableBorderStyle.HORIZONTAL_ONLY, styled.borders.style)
        assertEquals(com.example.domain.model.TableBorderLineType.DOUBLE, styled.borders.lineType)
    }

    @Test
    fun documentTemplateCatalogMaterializesAllProfessionalTemplates() {
        val specs = com.example.domain.model.DocumentTemplateCatalog.templates
        assertEquals(8, specs.size)
        specs.forEachIndexed { idx, spec ->
            val doc = com.example.domain.model.DocumentTemplateCatalog.materializeDocument(spec, idx + 1)
            assertTrue(doc.title.endsWith(".docx"))
            assertTrue(doc.blocks.isNotEmpty())
        }
    }

    @Test
    fun customMarginsAndParagraphIndentsPersistAndFormatAccurately() {
        val setup = com.example.domain.model.PageSetup(
            leftMarginDp = 42f,
            rightMarginDp = 36f,
            topMarginDp = 48f,
            bottomMarginDp = 32f
        )
        assertTrue(setup.hasCustomMargins)
        assertEquals(42f, setup.resolvedLeftMarginDp, 0.01f)
        assertEquals(36f, setup.resolvedRightMarginDp, 0.01f)
        assertEquals(48f, setup.resolvedTopMarginDp, 0.01f)
        assertEquals(32f, setup.resolvedBottomMarginDp, 0.01f)

        assertEquals(24f, com.example.presentation.components.RulerMeasurementFormatter.snapDp(23.6f, 2f), 0.01f)
        val formattedCm = com.example.presentation.components.RulerMeasurementFormatter.formatCm(
            dpValue = 36f,
            basePageWidthDp = 360f,
            orientation = com.example.domain.model.PageOrientation.PORTRAIT
        )
        assertTrue(formattedCm.endsWith("cm"))
    }

    @Test
    fun darkCanvasAdaptsInkAndPageSurfaceNonDestructively() {
        val lightInk = com.example.presentation.components.adaptInkColorForNightCanvas(0xFF1A1C20L, isDarkCanvas = false)
        val darkInk = com.example.presentation.components.adaptInkColorForNightCanvas(0xFF1A1C20L, isDarkCanvas = true)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF1A1C20L), lightInk)
        assertTrue(darkInk.red > 0.8f && darkInk.green > 0.8f && darkInk.blue > 0.8f)

        val darkHeading = com.example.presentation.components.adaptInkColorForNightCanvas(0xFF1F497DL, isDarkCanvas = true)
        assertTrue(darkHeading.blue > 0.85f)

        val lightPage = com.example.presentation.components.adaptPageSurfaceForNightCanvas(0xFFFFFFFFL, isDarkCanvas = false)
        val darkPage = com.example.presentation.components.adaptPageSurfaceForNightCanvas(0xFFFFFFFFL, isDarkCanvas = true)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFFL), lightPage)
        assertTrue(darkPage.red < 0.2f && darkPage.green < 0.2f && darkPage.blue < 0.25f)
    }

    @Test
    fun shortcutRegistryResolvesCrossPlatformCtrlAndCmdAndSupportsExtensibility() {
        val registry = com.example.presentation.input.ShortcutRegistry()

        // Ctrl+B and Cmd(Meta)+B both resolve to ToggleBold
        val ctrlBold = registry.resolve(
            key = androidx.compose.ui.input.key.Key.B,
            isCtrlPressed = true,
            isMetaPressed = false,
            isShiftPressed = false,
            isAltPressed = false
        )
        val cmdBold = registry.resolve(
            key = androidx.compose.ui.input.key.Key.B,
            isCtrlPressed = false,
            isMetaPressed = true,
            isShiftPressed = false,
            isAltPressed = false
        )
        assertEquals(com.example.domain.command.EditorCommand.ToggleBold, ctrlBold?.command)
        assertEquals(com.example.domain.command.EditorCommand.ToggleBold, cmdBold?.command)

        // Ctrl+Shift+Z resolves to Redo; Ctrl+Z resolves to Undo
        val redoShift = registry.resolve(
            key = androidx.compose.ui.input.key.Key.Z,
            isCtrlPressed = true,
            isMetaPressed = false,
            isShiftPressed = true,
            isAltPressed = false
        )
        assertEquals(com.example.domain.command.EditorCommand.Redo, redoShift?.command)

        // Dynamic registration overrides or adds custom shortcut without changing UI
        registry.register(
            com.example.presentation.input.ShortcutBinding(
                key = androidx.compose.ui.input.key.Key.K,
                requirePrimaryModifier = true,
                command = com.example.domain.command.EditorCommand.ToggleReadingMode,
                labelEs = "Modo Lectura",
                category = com.example.presentation.input.ShortcutCategory.VIEW,
                keyDisplay = "K"
            )
        )
        val custom = registry.resolve(
            key = androidx.compose.ui.input.key.Key.K,
            isCtrlPressed = true,
            isMetaPressed = false,
            isShiftPressed = false,
            isAltPressed = false
        )
        assertEquals(com.example.domain.command.EditorCommand.ToggleReadingMode, custom?.command)
    }

    @Test
    fun textNavigationAndTwoFingerGestureClassifierBehaveAccurately() {
        val sample = "Información técnica rápida"
        val wordRange = com.example.domain.command.TextNavigationEngine.findWordRange(sample, 14)
        assertEquals("técnica", sample.substring(wordRange.first, wordRange.last))

        val prevWord = com.example.domain.command.TextNavigationEngine.findPreviousWordOffset(sample, sample.length)
        assertEquals(20, prevWord)
        val nextWord = com.example.domain.command.TextNavigationEngine.findNextWordOffset(sample, 0)
        assertEquals(12, nextWord)

        // Two-finger pinch vs horizontal undo/redo swipe
        assertEquals(
            com.example.domain.command.TwoFingerGestureDecision.PINCH_ZOOM,
            com.example.domain.command.TwoFingerGestureClassifier.classify(
                cumulativeScale = 1.15f,
                cumulativeDxPx = 10f,
                cumulativeDyPx = 5f,
                swipeThresholdPx = 100f
            )
        )
        assertEquals(
            com.example.domain.command.TwoFingerGestureDecision.SWIPE_UNDO,
            com.example.domain.command.TwoFingerGestureClassifier.classify(
                cumulativeScale = 1.01f,
                cumulativeDxPx = -120f,
                cumulativeDyPx = 12f,
                swipeThresholdPx = 100f
            )
        )
        assertEquals(
            com.example.domain.command.TwoFingerGestureDecision.SWIPE_REDO,
            com.example.domain.command.TwoFingerGestureClassifier.classify(
                cumulativeScale = 0.99f,
                cumulativeDxPx = 130f,
                cumulativeDyPx = -10f,
                swipeThresholdPx = 100f
            )
        )
    }

    @Test
    fun dictationTextProcessorHandlesSpacingPunctuationCapitalizationAndLocale() {
        assertEquals("es-ES", com.example.domain.engine.DictationTextProcessor.resolveLocaleTag("Español (España)"))
        assertEquals("en-US", com.example.domain.engine.DictationTextProcessor.resolveLocaleTag("English (US)"))

        val first = com.example.domain.engine.DictationTextProcessor.insertTranscript(
            existingText = "",
            selectionStart = 0,
            selectionEnd = 0,
            rawTranscript = "hola mundo punto"
        )
        assertEquals("Hola mundo.", first.updatedText)
        assertEquals(first.updatedText.length, first.newCursorOffset)
        assertFalse(first.splitIntoNewParagraph)

        val second = com.example.domain.engine.DictationTextProcessor.insertTranscript(
            existingText = first.updatedText,
            selectionStart = first.newCursorOffset,
            selectionEnd = first.newCursorOffset,
            rawTranscript = "esta es una prueba coma gracias"
        )
        assertEquals("Hola mundo. Esta es una prueba, gracias", second.updatedText)

        val split = com.example.domain.engine.DictationTextProcessor.insertTranscript(
            existingText = second.updatedText,
            selectionStart = second.newCursorOffset,
            selectionEnd = second.newCursorOffset,
            rawTranscript = "nuevo párrafo"
        )
        assertTrue(split.splitIntoNewParagraph)
    }

    @Test
    fun templateCatalogMaterializesResumesMeetingNotesAndAcademicPapers() {
        val resumeMatches = com.example.domain.model.DocumentTemplateCatalog.filterTemplates(
            category = com.example.domain.model.TemplateCategory.ALL,
            query = "resume"
        )
        assertTrue(resumeMatches.any { it.previewStyle == com.example.domain.model.TemplatePreviewStyle.MODERN_RESUME })

        val meetingMatches = com.example.domain.model.DocumentTemplateCatalog.filterTemplates(
            category = com.example.domain.model.TemplateCategory.MEETINGS,
            query = ""
        )
        assertTrue(meetingMatches.any { it.previewStyle == com.example.domain.model.TemplatePreviewStyle.MEETING_MINUTES })

        val academicSpec = com.example.domain.model.DocumentTemplateCatalog.templates
            .first { it.previewStyle == com.example.domain.model.TemplatePreviewStyle.ACADEMIC_PAPER }
        val academicDoc = com.example.domain.model.DocumentTemplateCatalog.materializeDocument(academicSpec, 1)
        assertEquals("Articulo_Academico1.docx", academicDoc.title)
        assertTrue(academicDoc.blocks.filterIsInstance<ParagraphBlock>().any { it.firstLineIndentDp < 0f })
        assertTrue(academicDoc.blocks.filterIsInstance<TableBlock>().isNotEmpty())

        val resumeSpec = com.example.domain.model.DocumentTemplateCatalog.templates
            .first { it.previewStyle == com.example.domain.model.TemplatePreviewStyle.MODERN_RESUME }
        val resumeDoc = com.example.domain.model.DocumentTemplateCatalog.materializeDocument(resumeSpec, 2)
        assertEquals(com.example.domain.model.MarginPreset.NARROW, resumeDoc.pageSetup.marginPreset)
        assertTrue(resumeDoc.blocks.filterIsInstance<TableBlock>().isNotEmpty())
    }

    @Test
    fun documentFontsCatalogCoversSerifSansSerifAndMonospaceCategories() {
        val catalog = com.example.ui.theme.DocumentFonts.catalog
        assertEquals(6, catalog.size)

        val sansFonts = catalog.filter { it.category == com.example.ui.theme.FontCategory.SANS_SERIF }
        val serifFonts = catalog.filter { it.category == com.example.ui.theme.FontCategory.SERIF }
        val monoFonts = catalog.filter { it.category == com.example.ui.theme.FontCategory.MONOSPACE }

        assertEquals(2, sansFonts.size)
        assertEquals(2, serifFonts.size)
        assertEquals(2, monoFonts.size)

        assertEquals(
            com.example.ui.theme.FontCategory.SANS_SERIF,
            com.example.ui.theme.DocumentFonts.categoryOf(com.example.ui.theme.DocumentFonts.CALIBRI)
        )
        assertEquals(
            com.example.ui.theme.FontCategory.SERIF,
            com.example.ui.theme.DocumentFonts.categoryOf(com.example.ui.theme.DocumentFonts.LORA)
        )
        assertEquals(
            com.example.ui.theme.FontCategory.MONOSPACE,
            com.example.ui.theme.DocumentFonts.categoryOf(com.example.ui.theme.DocumentFonts.JETBRAINS_MONO)
        )

        assertEquals(
            com.example.ui.theme.DocumentFonts.CALIBRI,
            com.example.ui.theme.DocumentFonts.defaultFontFor(com.example.ui.theme.FontCategory.SANS_SERIF)
        )
        assertEquals(
            com.example.ui.theme.DocumentFonts.MERRIWEATHER,
            com.example.ui.theme.DocumentFonts.defaultFontFor(com.example.ui.theme.FontCategory.SERIF)
        )
        assertEquals(
            com.example.ui.theme.DocumentFonts.MONO,
            com.example.ui.theme.DocumentFonts.defaultFontFor(com.example.ui.theme.FontCategory.MONOSPACE)
        )
    }

    private fun List<TableRowModel>.flatten(): List<TableCellModel> = flatMap { it.cells }
}
