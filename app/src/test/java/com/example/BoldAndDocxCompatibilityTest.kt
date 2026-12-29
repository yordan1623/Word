package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.test.core.app.ApplicationProvider
import com.example.data.docx.DocxService
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.domain.engine.FormattingEngine
import com.example.domain.engine.TableEngine
import com.example.domain.model.DocumentModel
import com.example.domain.model.ImageBlock
import com.example.domain.model.ImageWrapMode
import com.example.domain.model.ListStyleType
import com.example.domain.model.MarginPreset
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSetup
import com.example.domain.model.PageSizePreset
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableBorders
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.domain.model.TextStyleFormat
import com.example.presentation.components.RichRunVisualTransformation
import com.example.presentation.viewmodel.EditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BoldAndDocxCompatibilityTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: WordDatabase
    private lateinit var repository: LocalDocumentRepository
    private lateinit var docxService: DocxService

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = WordDatabase.createInMemory(context)
        repository = LocalDocumentRepository(database.documentDao(), database.revisionDao())
        docxService = DocxService(context)
    }

    @After
    fun teardown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun richRunVisualTransformationEmitsBoldWeightWithFontSynthesisAll() {
        val runs = listOf(
            TextRun("Normal ", TextStyleFormat(isBold = false, fontFamily = "Calibri")),
            TextRun("Negrita", TextStyleFormat(isBold = true, fontFamily = "Calibri"))
        )
        val transformed = RichRunVisualTransformation(
            runs = runs,
            zoomScale = 1f,
            searchMatches = emptyList()
        ).filter(AnnotatedString("Normal Negrita"))

        val spanStyles = transformed.text.spanStyles
        assertEquals(2, spanStyles.size)

        assertEquals(FontWeight.Normal, spanStyles[0].item.fontWeight)
        assertEquals(FontSynthesis.All, spanStyles[0].item.fontSynthesis)

        assertEquals(FontWeight.Bold, spanStyles[1].item.fontWeight)
        assertEquals(FontSynthesis.All, spanStyles[1].item.fontSynthesis)
        assertEquals(7, spanStyles[1].start)
        assertEquals(14, spanStyles[1].end)
    }

    @Test
    fun boldToggleAppliesToSelectedTextAndPersistsAcrossTypingDuplicatesAndNewlineUntilDisabled() = runTest {
        val doc = DocumentModel(
            id = "doc-bold-lifecycle",
            title = "PruebaBold.docx",
            blocks = listOf(
                ParagraphBlock(
                    id = "p-bold",
                    runs = listOf(TextRun("Hola aa", TextStyleFormat(isBold = false)))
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

        // 1. Select "Hola" [0, 4) and toggle Bold -> immediately bolds "Hola" while keeping " aa" normal
        viewModel.onParagraphSelectionChanged("p-bold", TextRange(0, 4))
        viewModel.toggleBold()
        assertTrue(viewModel.uiState.value.activeFormat.isBold)
        val afterSelectionBold = viewModel.uiState.value.document.blocks.first() as ParagraphBlock
        assertTrue(FormattingEngine.extractFormatForSelection(afterSelectionBold, 0, 4).isBold)
        assertFalse(FormattingEngine.extractFormatForSelection(afterSelectionBold, 4, 7).isBold)

        // 2. Collapse caret between the two 'a's (offset 6, right after first 'a') -> Bold is OFF
        viewModel.onParagraphSelectionChanged("p-bold", TextRange(6, 6))
        assertFalse(viewModel.uiState.value.activeFormat.isBold)

        // 3. Arm Bold and type another duplicate 'a' followed by 'b' -> ONLY the newly inserted chars at [6, 8) are Bold
        viewModel.toggleBold()
        assertTrue(viewModel.uiState.value.activeFormat.isBold)
        viewModel.onParagraphTextChanged("p-bold", "Hola aaa", TextRange(7, 7))
        assertTrue(viewModel.uiState.value.activeFormat.isBold)
        viewModel.onParagraphTextChanged("p-bold", "Hola aaba", TextRange(8, 8))
        assertTrue(viewModel.uiState.value.activeFormat.isBold)

        val afterTyping = viewModel.uiState.value.document.blocks.first() as ParagraphBlock
        assertFalse("Existing 'a' before caret must stay normal", FormattingEngine.extractFormatForSelection(afterTyping, 5, 6).isBold)
        assertTrue("Newly typed 'ab' must be bold", FormattingEngine.extractFormatForSelection(afterTyping, 6, 8).isBold)
        assertFalse("Trailing 'a' after caret must stay normal", FormattingEngine.extractFormatForSelection(afterTyping, 8, 9).isBold)

        // 4. Press Enter at end of bold run (offset 8) -> new paragraph inherits Bold while typing
        viewModel.splitParagraph("p-bold", 8)
        assertTrue("Bold should remain active after pressing Enter", viewModel.uiState.value.activeFormat.isBold)
        val secondParaId = (viewModel.uiState.value.document.blocks[1] as ParagraphBlock).id
        viewModel.onParagraphTextChanged(secondParaId, "Za", TextRange(1, 1))
        val secondParaAfterBoldType = viewModel.uiState.value.document.blocks[1] as ParagraphBlock
        assertTrue(FormattingEngine.extractFormatForSelection(secondParaAfterBoldType, 0, 1).isBold)

        // 5. Disable Bold and type 'n' -> new char is Normal
        viewModel.toggleBold()
        assertFalse(viewModel.uiState.value.activeFormat.isBold)
        viewModel.onParagraphTextChanged(secondParaId, "Zna", TextRange(2, 2))
        val secondParaAfterNormalType = viewModel.uiState.value.document.blocks[1] as ParagraphBlock
        assertTrue(FormattingEngine.extractFormatForSelection(secondParaAfterNormalType, 0, 1).isBold)
        assertFalse(FormattingEngine.extractFormatForSelection(secondParaAfterNormalType, 1, 2).isBold)
    }

    @Test
    fun deepDocxRoundTripPreservesTablesImagesListsWithoutCorruptionAcrossMultipleCycles() = runTest {
        // Create a real valid PNG file on disk for embedded image round-trip testing
        val pngFile = File(context.cacheDir, "roundtrip_test_img_${System.nanoTime()}.png")
        val bmp = Bitmap.createBitmap(24, 16, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(AndroidColor.rgb(31, 73, 125))
        FileOutputStream(pngFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()

        try {
            // Build a complex table: 3x3 with non-equal weights, custom borders, header row,
            // horizontal merge (0,0)-(0,1), vertical merge (1,0)-(2,0), multiline cell, and custom shading
            var complexTable = TableEngine.createTable(
                rowCount = 3,
                colCount = 3,
                caption = "",
                includeHeader = true,
                bandedRows = false
            ).copy(
                columnWeights = listOf(1.5f, 1.0f, 0.5f),
                borders = TableBorders(style = TableBorderStyle.HORIZONTAL_ONLY, widthDp = 1f, colorArgb = 0xFF336699L)
            )
            complexTable = complexTable.copy(
                rows = complexTable.rows.mapIndexed { rIdx, row ->
                    row.copy(
                        cells = row.cells.mapIndexed { cIdx, cell ->
                            when {
                                rIdx == 0 && cIdx == 0 -> cell.copy(text = "Encabezado Doble", isBold = true)
                                rIdx == 1 && cIdx == 0 -> cell.copy(text = "Línea 1\nLínea 2", backgroundColorArgb = 0xFFFFF3CDL)
                                rIdx == 1 && cIdx == 1 -> cell.copy(text = "Dato B2", isItalic = true)
                                else -> cell.copy(text = "C${rIdx}_${cIdx}")
                            }
                        }
                    )
                }
            )
            // Merge horizontal (0,0)-(0,1)
            complexTable = TableEngine.mergeRange(
                complexTable,
                complexTable.rows[0].cells[0].id,
                complexTable.rows[0].cells[1].id
            )
            // Merge vertical (1,0)-(2,0)
            complexTable = TableEngine.mergeRange(
                complexTable,
                complexTable.rows[1].cells[0].id,
                complexTable.rows[2].cells[0].id
            )

            val inlineImg = ImageBlock(
                id = "img-inline",
                localFilePath = pngFile.absolutePath,
                naturalWidthPx = 24,
                naturalHeightPx = 16,
                widthDp = 200f,
                heightDp = 133f,
                wrapMode = ImageWrapMode.IN_LINE,
                alignment = TextAlignment.CENTER
            )
            val floatingImg = ImageBlock(
                id = "img-float",
                localFilePath = pngFile.absolutePath,
                naturalWidthPx = 24,
                naturalHeightPx = 16,
                widthDp = 160f,
                heightDp = 106f,
                wrapMode = ImageWrapMode.SQUARE,
                wrapMarginDp = 16f,
                offsetXFraction = 0.25f,
                offsetYDp = 42f
            )

            val originalDoc = DocumentModel(
                id = "doc-deep-roundtrip",
                title = "Contrato_Maestro.docx",
                pageSetup = PageSetup(
                    pageSize = PageSizePreset.A4,
                    orientation = PageOrientation.PORTRAIT,
                    marginPreset = MarginPreset.NORMAL
                ),
                blocks = listOf(
                    ParagraphBlock(
                        id = "p-1",
                        runs = listOf(
                            TextRun("Texto ", TextStyleFormat()),
                            TextRun("en negrita", TextStyleFormat(isBold = true))
                        )
                    ),
                    ParagraphBlock(
                        id = "p-list-1",
                        listType = ListStyleType.BULLET,
                        indentLevel = 0,
                        runs = listOf(TextRun("Punto principal"))
                    ),
                    ParagraphBlock(
                        id = "p-list-2",
                        listType = ListStyleType.BULLET,
                        indentLevel = 1,
                        runs = listOf(TextRun("Subpunto nivel 2"))
                    ),
                    ParagraphBlock(
                        id = "p-list-3",
                        listType = ListStyleType.NUMBERED,
                        indentLevel = 0,
                        runs = listOf(TextRun("Paso uno"))
                    ),
                    complexTable,
                    inlineImg,
                    floatingImg
                )
            )

            // Cycle 1: Export -> Import
            val exportedBytes1 = docxService.exportToBytes(originalDoc)
            val backupFile = docxService.createOriginalBackup(exportedBytes1, "Contrato_Maestro.docx")
            assertNotNull("Mandatory original backup must be created", backupFile)
            assertTrue(backupFile!!.exists())
            assertArrayEquals("Original backup must be byte-for-byte identical", exportedBytes1, backupFile.readBytes())

            val imported1 = docxService.importFromInputStream(ByteArrayInputStream(exportedBytes1), "Contrato_Maestro.docx")
            assertTrue("Cycle 1 import must succeed: ${imported1.errorMessage}", imported1.isSuccess)
            val doc1 = imported1.document!!

            // Simulate user editing the imported doc: append bold text + modify a table cell
            val editedBlocks = doc1.blocks.map { block ->
                when (block) {
                    is ParagraphBlock -> if (block.plainText.contains("en negrita")) {
                        block.copy(runs = block.runs + TextRun(" editado", TextStyleFormat(isBold = true)))
                    } else block
                    is TableBlock -> block.copy(
                        rows = block.rows.mapIndexed { rIdx, row ->
                            if (rIdx == 1) {
                                row.copy(
                                    cells = row.cells.mapIndexed { cIdx, cell ->
                                        if (cIdx == 1) cell.copy(text = "Dato B2 Editado") else cell
                                    }
                                )
                            } else row
                        }
                    )
                    else -> block
                }
            }
            val editedDoc = doc1.copy(blocks = editedBlocks)

            // Cycle 2: Save edited doc -> Re-import again
            val exportedBytes2 = docxService.exportToBytes(editedDoc)
            val imported2 = docxService.importFromInputStream(ByteArrayInputStream(exportedBytes2), "Contrato_Maestro_editado.docx")
            assertTrue("Cycle 2 import must succeed: ${imported2.errorMessage}", imported2.isSuccess)
            val doc2 = imported2.document!!

            // Verify Lists did NOT lose type, level, or double-indent across 2 full cycles
            val paragraphs2 = doc2.blocks.filterIsInstance<ParagraphBlock>()
            val bullet0 = paragraphs2.firstOrNull { it.plainText.contains("Punto principal") }
            val bullet1 = paragraphs2.firstOrNull { it.plainText.contains("Subpunto nivel 2") }
            val num0 = paragraphs2.firstOrNull { it.plainText.contains("Paso uno") }
            assertNotNull(bullet0)
            assertNotNull(bullet1)
            assertNotNull(num0)
            assertEquals(ListStyleType.BULLET, bullet0!!.listType)
            assertEquals(0, bullet0.indentLevel)
            assertEquals(0f, bullet0.leftIndentDp, 0.1f)
            assertEquals(ListStyleType.BULLET, bullet1!!.listType)
            assertEquals(1, bullet1.indentLevel)
            assertEquals("Nested list must not accumulate extra leftIndentDp", 0f, bullet1.leftIndentDp, 0.1f)
            assertEquals(ListStyleType.NUMBERED, num0!!.listType)

            // Verify Edited Bold text survived
            val editedPara = paragraphs2.firstOrNull { it.plainText.contains("editado") }
            assertNotNull(editedPara)
            assertTrue(editedPara!!.runs.any { it.text.contains("editado") && it.format.isBold })

            // Verify Table merges, multiline text, header flags, borders, and column weights survived
            val table2 = doc2.blocks.filterIsInstance<TableBlock>().firstOrNull()
            assertNotNull(table2)
            table2!!
            assertEquals(3, table2.rows.size)
            assertTrue(table2.rows[0].isHeaderRow)
            assertFalse(table2.rows[1].isHeaderRow)
            assertEquals(2, table2.rows[0].cells[0].colSpan)
            assertEquals(2, table2.rows[1].cells[0].rowSpan)
            assertTrue(table2.rows[1].cells[0].text.contains("Línea 1\nLínea 2"))
            assertEquals("Dato B2 Editado", table2.rows[1].cells[1].text)
            assertEquals(TableBorderStyle.HORIZONTAL_ONLY, table2.borders.style)
            assertTrue("First column weight should remain wider than third column", table2.resolvedColumnWeights[0] > table2.resolvedColumnWeights[2] * 2f)

            // Verify Images survived with valid files and wrap settings
            val images2 = doc2.blocks.filterIsInstance<ImageBlock>()
            assertEquals(2, images2.size)
            images2.forEach { img ->
                val f = File(img.localFilePath)
                assertTrue("Extracted image file must exist: ${img.localFilePath}", f.exists() && f.length() > 50)
            }
            val reimportedInline = images2.firstOrNull { it.wrapMode == ImageWrapMode.IN_LINE }
            val reimportedFloat = images2.firstOrNull { it.wrapMode == ImageWrapMode.SQUARE }
            assertNotNull(reimportedInline)
            assertNotNull(reimportedFloat)
            assertEquals(16f, reimportedFloat!!.wrapMarginDp, 2f)
            assertEquals(0.25f, reimportedFloat.offsetXFraction, 0.05f)
            assertEquals(42f, reimportedFloat.offsetYDp, 3f)
        } finally {
            pngFile.delete()
        }
    }

    @Test
    fun docxWithChartsFootnotesAndEquationsEmitsPreventiveWarningsAndStillLoadsContent() = runTest {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun addEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addEntry(
                "word/document.xml",
                """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                            xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math">
                  <w:body>
                    <w:p><w:r><w:rPr><w:b/></w:rPr><w:t>Resumen Financiero</w:t></w:r></w:p>
                    <w:p><m:oMath><m:r><m:t>E=mc^2</m:t></m:r></m:oMath><w:r><w:t> con fórmula</w:t></w:r></w:p>
                  </w:body>
                </w:document>
                """.trimIndent()
            )
            addEntry("word/charts/chart1.xml", "<c:chartSpace/>")
            addEntry("word/footnotes.xml", "<w:footnotes/>")
        }

        val result = docxService.importFromInputStream(
            inputStream = ByteArrayInputStream(baos.toByteArray()),
            fileTitle = "Reporte_Avanzado.docx"
        )
        assertTrue("Import must recover compatible content gracefully", result.isSuccess)
        assertNotNull(result.document)
        val paragraphs = result.document!!.blocks.filterIsInstance<ParagraphBlock>()
        assertTrue(paragraphs.any { it.plainText.contains("Resumen Financiero") })
        assertTrue(
            "Should warn about charts",
            result.warnings.any { it.contains("gráficos", ignoreCase = true) }
        )
        assertTrue(
            "Should warn about footnotes",
            result.warnings.any { it.contains("notas al pie", ignoreCase = true) }
        )
    }
}
