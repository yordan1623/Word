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
        assertEquals(12, catalog.size)

        val sansFonts = catalog.filter { it.category == com.example.ui.theme.FontCategory.SANS_SERIF }
        val serifFonts = catalog.filter { it.category == com.example.ui.theme.FontCategory.SERIF }
        val monoFonts = catalog.filter { it.category == com.example.ui.theme.FontCategory.MONOSPACE }

        assertEquals(7, sansFonts.size)
        assertEquals(3, serifFonts.size)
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

    @Test
    fun cursorTrackingAndDeletionAutoScrollMathBehaveAccurately() {
        // 1. Deletion detection: single-char Backspace & multi-char selection deletion
        assertEquals(
            com.example.presentation.input.CursorChangeCause.DELETION,
            com.example.presentation.input.CursorAutoScrollCalculator.classifyEditCause(
                previousText = "Hola mundo",
                newText = "Hola mund",
                previousSelection = androidx.compose.ui.text.TextRange(10, 10),
                newSelection = androidx.compose.ui.text.TextRange(9, 9)
            )
        )
        assertEquals(
            com.example.presentation.input.CursorChangeCause.DELETION,
            com.example.presentation.input.CursorAutoScrollCalculator.classifyEditCause(
                previousText = "Borrar selección completa",
                newText = "Borrar completa",
                previousSelection = androidx.compose.ui.text.TextRange(7, 17),
                newSelection = androidx.compose.ui.text.TextRange(7, 7)
            )
        )
        assertEquals(
            com.example.presentation.input.CursorChangeCause.TYPING,
            com.example.presentation.input.CursorAutoScrollCalculator.classifyEditCause(
                previousText = "Hola",
                newText = "Hola!",
                previousSelection = androidx.compose.ui.text.TextRange(4, 4),
                newSelection = androidx.compose.ui.text.TextRange(5, 5)
            )
        )

        // 2. Vertical auto-scroll: comfortable mid-screen produces 0f (no jitter)
        assertEquals(
            0f,
            com.example.presentation.input.CursorAutoScrollCalculator.computeVerticalScrollDeltaPx(
                caretTopPx = 300f,
                caretBottomPx = 324f,
                viewportHeightPx = 800f,
                cause = com.example.presentation.input.CursorChangeCause.TYPING
            ),
            0.01f
        )

        // 3. Proactive upward auto-scroll on Backspace deletion near top of viewport
        val deletionUpDelta = com.example.presentation.input.CursorAutoScrollCalculator.computeVerticalScrollDeltaPx(
            caretTopPx = 60f,
            caretBottomPx = 84f,
            viewportHeightPx = 800f,
            cause = com.example.presentation.input.CursorChangeCause.DELETION
        )
        assertTrue(deletionUpDelta < -100f)

        // 4. Proactive downward auto-scroll while typing near bottom of viewport
        val typingDownDelta = com.example.presentation.input.CursorAutoScrollCalculator.computeVerticalScrollDeltaPx(
            caretTopPx = 720f,
            caretBottomPx = 744f,
            viewportHeightPx = 800f,
            cause = com.example.presentation.input.CursorChangeCause.TYPING
        )
        assertTrue(typingDownDelta > 80f)

        // 5. Horizontal auto-scroll when zoomed in and deleting leftward
        val horizontalLeftDelta = com.example.presentation.input.CursorAutoScrollCalculator.computeHorizontalScrollDeltaPx(
            caretLeftPx = 20f,
            viewportWidthPx = 400f,
            cause = com.example.presentation.input.CursorChangeCause.DELETION
        )
        assertTrue(horizontalLeftDelta < 0f)

        // 6. Document-wide visual line computation across wrapped paragraphs
        val docLine = com.example.presentation.input.CursorAutoScrollCalculator.computeDocumentLineNumber(
            orderedParagraphIds = listOf("p1", "p2", "p3"),
            lineCountsByBlockId = mapOf("p1" to 3, "p2" to 2, "p3" to 4),
            activeBlockId = "p3",
            paragraphLineIndex = 1
        )
        assertEquals(7, docLine)
    }

    @Test
    fun paperFormatPresetsMarginsPaginationAndPdfMappingStayConsistent() {
        // 1. Default setup is ISO A4 with Word standard margins (2.5 cm vert, 3.0 cm horiz)
        val defaultSetup = com.example.domain.model.PageSetup()
        assertEquals(com.example.domain.model.PageSizePreset.A4, defaultSetup.pageSize)
        assertEquals(210.0f, defaultSetup.pageSize.widthMm, 0.01f)
        assertEquals(297.0f, defaultSetup.pageSize.heightMm, 0.01f)
        assertEquals(595.28f, defaultSetup.pageSize.widthPt, 0.01f)
        assertEquals(841.89f, defaultSetup.pageSize.heightPt, 0.01f)
        assertEquals(1.414f, defaultSetup.pageSize.heightToWidthRatio, 0.002f)
        assertEquals(3.0f, defaultSetup.resolvedLeftMarginCm, 0.01f)
        assertEquals(2.5f, defaultSetup.resolvedTopMarginCm, 0.01f)

        // 2. All 5 standard paper presets expose exact aspect ratios & PDF point sizes
        assertEquals(5, com.example.domain.model.PageSizePreset.entries.size)
        assertEquals(1.294f, com.example.domain.model.PageSizePreset.LETTER.heightToWidthRatio, 0.002f)
        assertEquals(1.647f, com.example.domain.model.PageSizePreset.LEGAL.heightToWidthRatio, 0.002f)
        assertEquals(1.448f, com.example.domain.model.PageSizePreset.EXECUTIVE.heightToWidthRatio, 0.002f)
        assertEquals(1.419f, com.example.domain.model.PageSizePreset.A5.heightToWidthRatio, 0.002f)

        assertEquals(
            595 to 842,
            com.example.data.pdf.DocumentPdfExporter.resolvePdfPageSizePt(
                com.example.domain.model.PageSizePreset.A4,
                com.example.domain.model.PageOrientation.PORTRAIT
            )
        )
        assertEquals(
            842 to 595,
            com.example.data.pdf.DocumentPdfExporter.resolvePdfPageSizePt(
                com.example.domain.model.PageSizePreset.A4,
                com.example.domain.model.PageOrientation.LANDSCAPE
            )
        )
        assertEquals(
            612 to 792,
            com.example.data.pdf.DocumentPdfExporter.resolvePdfPageSizePt(
                com.example.domain.model.PageSizePreset.LETTER,
                com.example.domain.model.PageOrientation.PORTRAIT
            )
        )
        assertEquals(
            612 to 1008,
            com.example.data.pdf.DocumentPdfExporter.resolvePdfPageSizePt(
                com.example.domain.model.PageSizePreset.LEGAL,
                com.example.domain.model.PageOrientation.PORTRAIT
            )
        )
        assertEquals(
            522 to 756,
            com.example.data.pdf.DocumentPdfExporter.resolvePdfPageSizePt(
                com.example.domain.model.PageSizePreset.EXECUTIVE,
                com.example.domain.model.PageOrientation.PORTRAIT
            )
        )
        assertEquals(
            420 to 595,
            com.example.data.pdf.DocumentPdfExporter.resolvePdfPageSizePt(
                com.example.domain.model.PageSizePreset.A5,
                com.example.domain.model.PageOrientation.PORTRAIT
            )
        )

        // 3. Compact A5 scales margins proportionally smaller than A4
        val a5Setup = com.example.domain.model.PageSetup(pageSize = com.example.domain.model.PageSizePreset.A5)
        assertTrue(a5Setup.resolvedLeftMarginCm < defaultSetup.resolvedLeftMarginCm)
        assertTrue(a5Setup.resolvedTopMarginCm < defaultSetup.resolvedTopMarginCm)
        assertTrue(a5Setup.usableHeightPt < defaultSetup.usableHeightPt)

        // 4. Changing paper format dynamically recalculates pagination (A5 requires more pages than Legal)
        val longBlocks = List(18) { idx ->
            ParagraphBlock(
                runs = listOf(
                    TextRun("Párrafo de prueba número ${idx + 1} con contenido extenso para verificar el recálculo dinámico de saltos de página y área útil de escritura.")
                )
            )
        }
        val a5Pages = PaginationEngine.paginate(
            DocumentModel(pageSetup = a5Setup, blocks = longBlocks),
            ViewLayoutMode.PRINT_LAYOUT
        )
        val legalPages = PaginationEngine.paginate(
            DocumentModel(
                pageSetup = com.example.domain.model.PageSetup(pageSize = com.example.domain.model.PageSizePreset.LEGAL),
                blocks = longBlocks
            ),
            ViewLayoutMode.PRINT_LAYOUT
        )
        assertTrue(a5Pages.size > legalPages.size)
    }

    @Test
    fun imageResizeWrappingAndJsonPersistenceWorkAccurately() {
        val sampleImg = com.example.domain.model.ImageBlock(
            id = "img-1",
            localFilePath = "/tmp/sample.png",
            caption = "Diagrama arquitectura",
            naturalWidthPx = 800,
            naturalHeightPx = 400, // 2:1 aspect ratio
            widthDp = 160f,
            heightDp = 80f,
            lockAspectRatio = true,
            wrapMode = com.example.domain.model.ImageWrapMode.SQUARE,
            offsetXFraction = 0.0f,
            offsetYDp = 20f,
            wrapMarginDp = 14f,
            opacity = 1.0f
        )

        // 1. Locked aspect ratio corner resize preserves 2:1 proportion
        val lockedResized = com.example.domain.engine.ImageLayoutEngine.computeResizedGeometry(
            image = sampleImg,
            handle = com.example.domain.engine.ImageResizeHandle.BOTTOM_RIGHT,
            deltaXDp = 40f,
            deltaYDp = 5f,
            maxContentWidthDp = 320f
        )
        assertEquals(200f, lockedResized.widthDp, 0.5f)
        assertEquals(100f, lockedResized.heightDp, 0.5f)

        // 2. Free aspect ratio edge resize changes width independently of height
        val freeResized = com.example.domain.engine.ImageLayoutEngine.computeResizedGeometry(
            image = sampleImg.copy(lockAspectRatio = false),
            handle = com.example.domain.engine.ImageResizeHandle.RIGHT,
            deltaXDp = 50f,
            deltaYDp = 0f,
            maxContentWidthDp = 320f
        )
        assertEquals(210f, freeResized.widthDp, 0.5f)
        assertEquals(80f, freeResized.heightDp, 0.5f)

        // 3. Pinch-to-scale scales proportionally within bounds
        val pinched = com.example.domain.engine.ImageLayoutEngine.computePinchedGeometry(
            image = sampleImg,
            scaleFactor = 1.25f,
            maxContentWidthDp = 320f
        )
        assertEquals(200f, pinched.widthDp, 0.5f)
        assertEquals(100f, pinched.heightDp, 0.5f)

        // 4. Floating drag clamps cleanly inside page bounds
        val (dragXFrac, dragY) = com.example.domain.engine.ImageLayoutEngine.computeDraggedOffset(
            image = sampleImg,
            deltaXDp = 500f,
            deltaYDp = 40f,
            maxContentWidthDp = 320f,
            maxContentHeightDp = 400f
        )
        assertEquals(1.0f, dragXFrac, 0.01f)
        assertEquals(60f, dragY, 0.5f)

        // 5. Text wrapping: Square > Tight > In Front / Behind (= 0)
        val squareInsets = com.example.domain.engine.ImageLayoutEngine.computeParagraphWrapInsets(
            paragraphTopDp = 24f,
            paragraphBottomDp = 44f,
            floatingImages = listOf(sampleImg),
            printableWidthDp = 340f
        )
        val tightInsets = com.example.domain.engine.ImageLayoutEngine.computeParagraphWrapInsets(
            paragraphTopDp = 24f,
            paragraphBottomDp = 44f,
            floatingImages = listOf(sampleImg.copy(wrapMode = com.example.domain.model.ImageWrapMode.TIGHT)),
            printableWidthDp = 340f
        )
        val inFrontInsets = com.example.domain.engine.ImageLayoutEngine.computeParagraphWrapInsets(
            paragraphTopDp = 24f,
            paragraphBottomDp = 44f,
            floatingImages = listOf(sampleImg.copy(wrapMode = com.example.domain.model.ImageWrapMode.IN_FRONT)),
            printableWidthDp = 340f
        )
        val behindInsets = com.example.domain.engine.ImageLayoutEngine.computeParagraphWrapInsets(
            paragraphTopDp = 24f,
            paragraphBottomDp = 44f,
            floatingImages = listOf(sampleImg.copy(wrapMode = com.example.domain.model.ImageWrapMode.BEHIND)),
            printableWidthDp = 340f
        )

        assertTrue(squareInsets.leftInsetDp > 160f)
        assertTrue(tightInsets.leftInsetDp > 0f && tightInsets.leftInsetDp < squareInsets.leftInsetDp)
        assertEquals(0f, inFrontInsets.leftInsetDp, 0.01f)
        assertEquals(0f, behindInsets.leftInsetDp, 0.01f)
    }

    @Test
    fun tableMultiCellRangeSelectionFormattingAndSafeDeletionWorkAccurately() {
        // Build a 4x4 table with distinct text in every cell
        val base = com.example.domain.engine.TableEngine.createTable(
            rowCount = 4,
            colCount = 4,
            includeHeader = false
        ).let { table ->
            table.copy(
                rows = table.rows.mapIndexed { r, row ->
                    row.copy(
                        cells = row.cells.mapIndexed { c, cell ->
                            cell.copy(text = "R${r}C${c}")
                        }
                    )
                }
            )
        }

        // 1. Resolve contiguous 2x2 range (rows 1..2, cols 1..2)
        val anchorId = base.rows[1].cells[1].id
        val endId = base.rows[2].cells[2].id
        val range = com.example.domain.engine.TableEngine.resolveRange(base, anchorId, endId)!!
        assertEquals(1, range.startRow)
        assertEquals(2, range.endRow)
        assertEquals(1, range.startCol)
        assertEquals(2, range.endCol)
        assertTrue(range.isMultiCell)
        assertEquals(4, com.example.domain.engine.TableEngine.collectAnchorCellIdsInRange(base, range).size)
        assertTrue(com.example.domain.engine.TableEngine.canMergeSelection(base, range))
        assertFalse(com.example.domain.engine.TableEngine.canSplitSelection(base, range))

        // 2. Group formatting applies ONLY to cells inside the range
        val aligned = com.example.domain.engine.TableEngine.updateRangeAlignment(
            base,
            range,
            com.example.domain.model.TextAlignment.RIGHT
        )
        val shaded = com.example.domain.engine.TableEngine.updateRangeShading(
            aligned,
            range,
            0xFFEAF2FFL
        )
        val styled = com.example.domain.engine.TableEngine.updateRangeCells(shaded, range) {
            it.copy(isBold = true, isItalic = true)
        }
        assertEquals(com.example.domain.model.TextAlignment.RIGHT, styled.rows[1].cells[1].alignment)
        assertEquals(com.example.domain.model.TextAlignment.RIGHT, styled.rows[2].cells[2].alignment)
        assertEquals(0xFFEAF2FFL, styled.rows[2].cells[1].backgroundColorArgb)
        assertTrue(styled.rows[1].cells[2].isBold && styled.rows[1].cells[2].isItalic)
        // Cells outside range stay untouched
        assertEquals(com.example.domain.model.TextAlignment.CENTER, styled.rows[0].cells[0].alignment)
        assertEquals(null, styled.rows[0].cells[0].backgroundColorArgb)
        assertFalse(styled.rows[0].cells[0].isBold)

        // 3. Merging the selected range preserves text from all 4 cells and supports span-expanded range & split
        val merged = com.example.domain.engine.TableEngine.mergeRange(styled, anchorId, endId)
        val mergedAnchor = merged.rows[1].cells[1]
        assertEquals(2, mergedAnchor.rowSpan)
        assertEquals(2, mergedAnchor.colSpan)
        assertEquals("R1C1 R1C2 R2C1 R2C2", mergedAnchor.text)

        // Selecting across a partial overlap with the merged cell expands cleanly to include the whole span
        val expandedRange = com.example.domain.engine.TableEngine.resolveRange(
            merged,
            merged.rows[0].cells[1].id,
            merged.rows[1].cells[1].id
        )!!
        assertEquals(0, expandedRange.startRow)
        assertEquals(2, expandedRange.endRow)
        assertEquals(1, expandedRange.startCol)
        assertEquals(2, expandedRange.endCol)
        assertTrue(com.example.domain.engine.TableEngine.canSplitSelection(merged, expandedRange))

        val split = com.example.domain.engine.TableEngine.splitRange(merged, expandedRange)
        assertEquals(1, split.rows[1].cells[1].rowSpan)
        assertEquals(1, split.rows[1].cells[1].colSpan)
        assertTrue(split.rows.flatten().none { it.isMergedContinuation })

        // 4. Clear cells content clears ONLY text inside the range without altering row/col count or outside cells
        val cleared = com.example.domain.engine.TableEngine.clearCellsContent(styled, range)
        assertEquals(4, cleared.rows.size)
        assertEquals(4, cleared.columnCount)
        assertEquals("", cleared.rows[1].cells[1].text)
        assertEquals("", cleared.rows[2].cells[2].text)
        assertEquals("R0C0", cleared.rows[0].cells[0].text)
        assertEquals("R3C3", cleared.rows[3].cells[3].text)

        // 5. Delete rows in range removes ONLY the 2 selected rows (rows 1..2 -> 2 rows remain)
        val rowsDeleted = com.example.domain.engine.TableEngine.deleteRowsInRange(styled, range)
        assertEquals(2, rowsDeleted.rows.size)
        assertEquals("R0C0", rowsDeleted.rows[0].cells[0].text)
        assertEquals("R3C0", rowsDeleted.rows[1].cells[0].text)

        // Even selecting all rows preserves at least 1 row so the table is never accidentally destroyed
        val allRowsRange = com.example.domain.engine.TableCellRange(0, rowsDeleted.rows.lastIndex, 0, 0)
        val safeRowFloor = com.example.domain.engine.TableEngine.deleteRowsInRange(rowsDeleted, allRowsRange)
        assertEquals(1, safeRowFloor.rows.size)

        // 6. Delete columns in range removes ONLY the 2 selected columns (cols 1..2 -> 2 cols remain)
        val colsDeleted = com.example.domain.engine.TableEngine.deleteColumnsInRange(styled, range)
        assertEquals(2, colsDeleted.columnCount)
        assertEquals("R0C0", colsDeleted.rows[0].cells[0].text)
        assertEquals("R0C3", colsDeleted.rows[0].cells[1].text)

        // Even selecting all columns preserves at least 1 column
        val allColsRange = com.example.domain.engine.TableCellRange(0, 0, 0, colsDeleted.columnCount - 1)
        val safeColFloor = com.example.domain.engine.TableEngine.deleteColumnsInRange(colsDeleted, allColsRange)
        assertEquals(1, safeColFloor.columnCount)
    }

    @Test
    fun responsiveLayoutMetricsAdaptAcrossPhoneAndTabletOrientations() {
        // 1. Phone Portrait (390 x 844 dp)
        val phonePortrait = com.example.presentation.responsive.ResponsiveLayoutMetrics.compute(390f, 844f)
        assertEquals(com.example.presentation.responsive.WindowWidthTier.COMPACT, phonePortrait.widthTier)
        assertFalse(phonePortrait.isLandscapeViewport)
        assertFalse(phonePortrait.useExpandedStartSidebar)
        assertFalse(phonePortrait.showTwoPaneStartDashboard)
        assertEquals(2, phonePortrait.startTemplateColumns)
        assertFalse(phonePortrait.showEditorSidePanelCapable)
        assertFalse(phonePortrait.useSideBySidePdfPreview)
        assertFalse(phonePortrait.useReadingTwoPageSpread)

        // 2. Phone Landscape (800 x 390 dp) — short height enables single-row ribbon & keeps compact rail
        val phoneLandscape = com.example.presentation.responsive.ResponsiveLayoutMetrics.compute(800f, 390f)
        assertEquals(com.example.presentation.responsive.WindowWidthTier.MEDIUM, phoneLandscape.widthTier)
        assertTrue(phoneLandscape.isLandscapeViewport)
        assertTrue(phoneLandscape.isShortHeightLandscape)
        assertTrue(phoneLandscape.isPhoneLandscape)
        assertTrue(phoneLandscape.useCompactRibbonChrome)
        assertTrue(phoneLandscape.useSingleRowCompactRibbon)
        assertFalse(phoneLandscape.useExpandedStartSidebar)
        assertEquals(72f, phoneLandscape.startSidebarWidthDp.value, 0.01f)
        assertEquals(3, phoneLandscape.startTemplateColumns)
        assertFalse(phoneLandscape.showEditorSidePanelCapable)
        assertFalse(phoneLandscape.useWideRibbonLayout)
        assertFalse(phoneLandscape.useReadingTwoPageSpread)
        assertTrue(phoneLandscape.useSideBySidePdfPreview)

        // 2b. Large Phone Landscape (880 x 412 dp) — stays in phone-landscape single-row ribbon with 4 template columns
        val largePhoneLandscape = com.example.presentation.responsive.ResponsiveLayoutMetrics.compute(880f, 412f)
        assertTrue(largePhoneLandscape.isPhoneLandscape)
        assertTrue(largePhoneLandscape.useSingleRowCompactRibbon)
        assertFalse(largePhoneLandscape.useExpandedStartSidebar)
        assertEquals(4, largePhoneLandscape.startTemplateColumns)
        assertFalse(largePhoneLandscape.showEditorSidePanelCapable)

        // 3. Tablet Portrait (768 x 1024 dp)
        val tabletPortrait = com.example.presentation.responsive.ResponsiveLayoutMetrics.compute(768f, 1024f)
        assertEquals(com.example.presentation.responsive.WindowWidthTier.MEDIUM, tabletPortrait.widthTier)
        assertTrue(tabletPortrait.isTabletPortrait)
        assertFalse(tabletPortrait.isPhoneLandscape)
        assertTrue(tabletPortrait.useExpandedStartSidebar)
        assertEquals(3, tabletPortrait.startTemplateColumns)
        assertTrue(tabletPortrait.useSideBySidePdfPreview)
        assertTrue(tabletPortrait.useSideBySideTemplateDialog)

        // 4. Tablet Landscape (1280 x 800 dp) — full 2-pane dashboard, editor side panel, wide ribbon, 2-page reading spread
        val tabletLandscape = com.example.presentation.responsive.ResponsiveLayoutMetrics.compute(1280f, 800f)
        assertEquals(com.example.presentation.responsive.WindowWidthTier.EXPANDED, tabletLandscape.widthTier)
        assertTrue(tabletLandscape.isTabletLandscape)
        assertFalse(tabletLandscape.isPhoneLandscape)
        assertTrue(tabletLandscape.useExpandedStartSidebar)
        assertTrue(tabletLandscape.showTwoPaneStartDashboard)
        assertEquals(4, tabletLandscape.startTemplateColumns)
        assertTrue(tabletLandscape.showEditorSidePanelCapable)
        assertTrue(tabletLandscape.useWideRibbonLayout)
        assertFalse(tabletLandscape.useCompactRibbonChrome)
        assertFalse(tabletLandscape.useSingleRowCompactRibbon)
        assertTrue(tabletLandscape.useSideBySidePdfPreview)
        assertTrue(tabletLandscape.useSideBySideTemplateDialog)
        assertTrue(tabletLandscape.useReadingTwoPageSpread)
        assertTrue(tabletLandscape.maxPortraitPageWidthDp.value >= 640f)
        assertTrue(tabletLandscape.maxLandscapePageWidthDp.value >= 820f)
    }

    private fun List<TableRowModel>.flatten(): List<TableCellModel> = flatMap { it.cells }
}
