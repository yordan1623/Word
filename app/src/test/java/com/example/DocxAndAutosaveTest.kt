package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.autosave.AutosaveService
import com.example.data.docx.DocxService
import com.example.data.storage.ExportDocumentFormat
import com.example.data.storage.FolderSaveResult
import com.example.data.storage.StorageFolderService
import com.example.domain.engine.TableEngine
import com.example.domain.model.DocumentModel
import com.example.domain.model.ListStyleType
import com.example.domain.model.MarginPreset
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSetup
import com.example.domain.model.PageSizePreset
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableBlock
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.domain.model.TextStyleFormat
import kotlinx.coroutines.test.runTest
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
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocxAndAutosaveTest {

    private lateinit var context: Context
    private lateinit var docxService: DocxService

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        docxService = DocxService(context)
    }

    @Test
    fun docxServiceExportsAndReimportsRichDocumentWithTablesListsAndPageSetup() = runTest {
        val baseTable = TableEngine.createTable(
            rowCount = 2,
            colCount = 3,
            caption = "",
            includeHeader = true,
            bandedRows = false
        ).let { tbl ->
            val withText = tbl.copy(
                rows = tbl.rows.mapIndexed { rIdx, row ->
                    row.copy(
                        cells = row.cells.mapIndexed { cIdx, cell ->
                            cell.copy(text = "R${rIdx + 1}C${cIdx + 1}")
                        }
                    )
                }
            )
            TableEngine.mergeRange(
                withText,
                withText.rows[0].cells[0].id,
                withText.rows[0].cells[1].id
            )
        }

        val sourceDoc = DocumentModel(
            id = "doc-ooxml-roundtrip",
            title = "Informe_Ejecutivo.docx",
            pageSetup = PageSetup(
                pageSize = PageSizePreset.LETTER,
                orientation = PageOrientation.LANDSCAPE,
                marginPreset = MarginPreset.NORMAL
            ),
            blocks = listOf(
                ParagraphBlock(
                    id = "p-title",
                    styleType = ParagraphStyleType.HEADING_1,
                    alignment = TextAlignment.CENTER,
                    runs = listOf(
                        TextRun(
                            text = "Plan Estratégico",
                            format = TextStyleFormat(fontSizePt = 18f, isBold = true)
                        )
                    )
                ),
                ParagraphBlock(
                    id = "p-body",
                    alignment = TextAlignment.LEFT,
                    runs = listOf(
                        TextRun("Normal "),
                        TextRun("Negrita", TextStyleFormat(isBold = true)),
                        TextRun(" "),
                        TextRun("Cursiva", TextStyleFormat(isItalic = true)),
                        TextRun(" "),
                        TextRun("Subrayado", TextStyleFormat(isUnderline = true))
                    )
                ),
                ParagraphBlock(
                    id = "p-bullet",
                    listType = ListStyleType.BULLET,
                    runs = listOf(TextRun("Elemento con viñeta"))
                ),
                ParagraphBlock(
                    id = "p-num",
                    listType = ListStyleType.NUMBERED,
                    runs = listOf(TextRun("Elemento numerado"))
                ),
                baseTable
            )
        )

        val docxBytes = docxService.exportToBytes(sourceDoc)
        assertTrue("Exported .docx should be non-empty", docxBytes.size > 500)

        // Verify required OOXML package parts exist in the generated ZIP
        val zipEntries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(docxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                zipEntries.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertTrue(zipEntries.contains("[Content_Types].xml"))
        assertTrue(zipEntries.contains("_rels/.rels"))
        assertTrue(zipEntries.contains("word/document.xml"))
        assertTrue(zipEntries.contains("word/styles.xml"))
        assertTrue(zipEntries.contains("word/numbering.xml"))
        assertTrue(zipEntries.contains("word/_rels/document.xml.rels"))

        // Re-import the exported .docx and verify structure & formatting fidelity
        val imported = docxService.importFromInputStream(
            inputStream = ByteArrayInputStream(docxBytes),
            fileTitle = "Informe_Ejecutivo.docx"
        )
        assertTrue("Import should succeed: ${imported.errorMessage}", imported.isSuccess)
        val doc = imported.document
        assertNotNull(doc)
        doc!!

        assertEquals(PageSizePreset.LETTER, doc.pageSetup.pageSize)
        assertEquals(PageOrientation.LANDSCAPE, doc.pageSetup.orientation)

        val paragraphs = doc.blocks.filterIsInstance<ParagraphBlock>()
        assertTrue(paragraphs.any { it.plainText.contains("Plan Estratégico") && it.alignment == TextAlignment.CENTER })

        val richPara = paragraphs.firstOrNull { it.plainText.contains("Negrita") }
        assertNotNull(richPara)
        assertTrue(richPara!!.runs.any { it.text.contains("Negrita") && it.format.isBold })
        assertTrue(richPara.runs.any { it.text.contains("Cursiva") && it.format.isItalic })
        assertTrue(richPara.runs.any { it.text.contains("Subrayado") && it.format.isUnderline })

        assertTrue(paragraphs.any { it.listType == ListStyleType.BULLET && it.plainText.contains("viñeta") })
        assertTrue(paragraphs.any { it.listType == ListStyleType.NUMBERED && it.plainText.contains("numerado") })

        val importedTable = doc.blocks.filterIsInstance<TableBlock>().firstOrNull()
        assertNotNull(importedTable)
        assertEquals(2, importedTable!!.rows.size)
        assertEquals(2, importedTable.rows[0].cells[0].colSpan)
    }

    @Test
    fun docxServiceHandlesCorruptFileGracefullyWithoutCrashing() = runTest {
        val corruptBytes = "NOT_A_VALID_ZIP_OR_DOCX_ARCHIVE".toByteArray(Charsets.UTF_8)
        val result = docxService.importFromInputStream(
            inputStream = ByteArrayInputStream(corruptBytes),
            fileTitle = "danado.docx"
        )
        assertFalse(result.isSuccess)
        assertNull(result.document)
        assertNotNull(result.errorMessage)
        assertTrue(result.errorMessage!!.isNotBlank())
    }

    @Test
    fun autosaveServicePersistsMetadataPurgesAfter24HoursAndRemovesOnManualSave() = runTest {
        val tempDir = File(context.cacheDir, "autosave_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val service = AutosaveService(context, autosaveRootDir = tempDir)
            val t0 = 1_700_000_000_000L
            val hourMs = 60L * 60L * 1000L

            val oldDoc = DocumentModel(
                id = "doc-old",
                title = "Borrador_Antiguo.docx",
                blocks = listOf(ParagraphBlock(id = "p1", runs = listOf(TextRun("Contenido antiguo"))))
            )
            val recentDoc = DocumentModel(
                id = "doc-recent",
                title = "Borrador_Reciente.docx",
                blocks = listOf(ParagraphBlock(id = "p2", runs = listOf(TextRun("Contenido reciente"))))
            )

            val oldEntry = service.saveDraft(oldDoc, nowMs = t0)
            service.saveDraft(recentDoc, nowMs = t0 + 20L * hourMs)

            assertTrue(File(oldEntry.filePath).exists())
            assertTrue(oldEntry.unsaved)
            assertTrue(oldEntry.lastModifiedIso.endsWith("Z"))

            // At t0 + 21h both drafts are active; oldDoc expires in 3 h
            val activeAt21h = service.listActiveDrafts(nowMs = t0 + 21L * hourMs)
            assertEquals(2, activeAt21h.size)
            val oldMeta = activeAt21h.first { it.id == "doc-old" }
            assertEquals("Expira en 3 h", oldMeta.remainingLabelEs(nowMs = t0 + 21L * hourMs))

            // At t0 + 24h + 1s, oldDoc MUST be purged (index + file), while recentDoc remains valid
            val purged = service.purgeExpiredDrafts(nowMs = t0 + 24L * hourMs + 1_000L)
            assertTrue(purged >= 1)
            assertFalse(File(oldEntry.filePath).exists())

            val activeAfterPurge = service.listActiveDrafts(nowMs = t0 + 24L * hourMs + 1_000L)
            assertEquals(1, activeAfterPurge.size)
            assertEquals("doc-recent", activeAfterPurge.first().id)

            // Recovering recentDoc reconstructs exact document content
            val recovered = service.loadDraftDocument("doc-recent", nowMs = t0 + 24L * hourMs + 1_000L)
            assertNotNull(recovered)
            assertEquals("Borrador_Reciente.docx", recovered!!.title)
            assertEquals(
                "Contenido reciente",
                recovered.blocks.filterIsInstance<ParagraphBlock>().first().plainText
            )

            // Manual save removes temporary recovery draft immediately
            service.markSavedAndRemoveDraft("doc-recent")
            assertTrue(service.listActiveDrafts(nowMs = t0 + 24L * hourMs + 2_000L).isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun storageFolderServiceNormalizesNamesAndPromptsWhenNoFolderConfigured() = runTest {
        val folderService = StorageFolderService(context, docxService)
        folderService.clearSavedFolder()

        assertEquals(
            "Informe Q4.pdf",
            folderService.normalizeFileName("Informe Q4.docx", ExportDocumentFormat.PDF)
        )
        assertEquals(
            "Mi_Doc_1.docx",
            folderService.normalizeFileName("Mi:Doc/1", ExportDocumentFormat.DOCX)
        )
        assertFalse(folderService.hasValidFolderAccess())

        val result = folderService.saveDocumentToFolder(
            fileNameInput = "Prueba",
            format = ExportDocumentFormat.DOCX,
            document = DocumentModel(title = "Prueba.docx")
        )
        assertTrue(result is FolderSaveResult.NeedsFolderSelection)
    }
}
