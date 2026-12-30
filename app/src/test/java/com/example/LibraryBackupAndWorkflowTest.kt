package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.LibraryBackupService
import com.example.data.backup.RestoreConflictPolicy
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.domain.model.DocumentModel
import com.example.domain.model.ImageBlock
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.TextRun
import com.example.domain.model.TextStyleFormat
import com.example.presentation.state.EditorDialog
import com.example.presentation.viewmodel.EditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LibraryBackupAndWorkflowTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var db: WordDatabase
    private lateinit var backupService: LibraryBackupService
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, WordDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        backupService = LibraryBackupService(context)
        tempDir = File(context.cacheDir, "library_backup_tests_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
        Dispatchers.resetMain()
    }

    private fun waitUntil(maxAttempts: Int = 80, condition: () -> Boolean) {
        repeat(maxAttempts) {
            testDispatcher.scheduler.advanceUntilIdle()
            if (condition()) return
            Thread.sleep(10)
        }
    }

    @Test
    fun githubWorkflowUsesSingleWorkflowDecodingFixedKeystoreWithoutKeytool() {
        val projectRoot = generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, ".github/workflows").isDirectory }
        assertNotNull("Expected repository root containing .github/workflows", projectRoot)

        val workflowsDir = File(projectRoot!!, ".github/workflows")
        val workflowFiles = workflowsDir.listFiles { file -> file.isFile }?.toList().orEmpty()
        assertEquals("Must leave exactly one GitHub workflow", 1, workflowFiles.size)

        val workflowContent = workflowFiles.first().readText()
        assertFalse(
            "Workflow must not generate a random keystore with keytool -genkeypair",
            workflowContent.contains("keytool -genkeypair")
        )
        assertTrue(
            "Workflow must decode debug.keystore.base64 to debug.keystore",
            workflowContent.contains("debug.keystore.base64") && workflowContent.contains("base64 --decode > debug.keystore")
        )
        assertTrue(
            "Workflow must fail compilation if debug.keystore.base64 is missing",
            workflowContent.contains("exit 1")
        )

        val base64Keystore = File(projectRoot, "debug.keystore.base64")
        assertTrue("debug.keystore.base64 must exist at repository root", base64Keystore.isFile && base64Keystore.length() > 0L)
    }

    @Test
    fun fullBackupAndRestorePreservesDocumentsRevisionsPinnedStateAndEmbeddedImages() = runTest(testDispatcher) {
        val sourceRepo = LocalDocumentRepository(db.documentDao(), db.revisionDao())

        val fakeImageBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)
        val sourceImageFile = File(tempDir, "diagrama.png").apply { writeBytes(fakeImageBytes) }

        val docA = DocumentModel(
            id = "doc-tesis-1",
            title = "Tesis_Final.docx",
            blocks = listOf(
                ParagraphBlock(id = "p1", runs = listOf(TextRun("Capítulo 1: Introducción", TextStyleFormat(isBold = true)))),
                ImageBlock(id = "img1", localFilePath = sourceImageFile.absolutePath)
            )
        )
        sourceRepo.saveDocument(docA)
        sourceRepo.togglePin(docA.id, true)
        sourceRepo.saveRevisionSnapshot(docA, "Revisión previa")

        val exportedBytes = ByteArrayOutputStream().use { out ->
            val exportRes = backupService.exportBackupToOutputStream(out, sourceRepo.getAllDocumentsForBackup())
            assertTrue(exportRes.isSuccess)
            assertEquals(1, exportRes.documentCount)
            assertEquals(1, exportRes.mediaCount)
            out.toByteArray()
        }

        // Restore into a completely fresh Room database
        val freshDb = Room.inMemoryDatabaseBuilder(context, WordDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val freshRepo = LocalDocumentRepository(freshDb.documentDao(), freshDb.revisionDao())
            val inspection = backupService.inspectBackupFromInputStream(
                inputStream = ByteArrayInputStream(exportedBytes),
                existingDocuments = freshRepo.getAllDocumentsForBackup(),
                sourceLabel = "WordStudio_Respaldo.zip"
            )
            assertTrue(inspection.isSuccess)
            val staged = inspection.staged!!
            assertFalse(staged.hasConflicts)

            val restoreRes = backupService.commitStagedBackup(
                staged = staged,
                policy = RestoreConflictPolicy.SKIP_CONFLICTS,
                existingDocuments = freshRepo.getAllDocumentsForBackup(),
                repository = freshRepo
            )
            assertEquals(1, restoreRes.restoredNewCount)

            val restoredAll = freshRepo.getAllDocumentsForBackup()
            assertEquals(1, restoredAll.size)
            val restored = restoredAll.first()
            assertEquals("Tesis_Final.docx", restored.document.title)
            assertTrue(restored.isPinned)
            assertEquals(1, restored.revisions.size)
            assertEquals("Revisión previa", restored.revisions.first().label)

            val restoredImageBlock = restored.document.blocks.filterIsInstance<ImageBlock>().first()
            val restoredImageFile = File(restoredImageBlock.localFilePath)
            assertTrue("Embedded image must be materialized on restore", restoredImageFile.exists())
            assertArrayEquals(fakeImageBytes, restoredImageFile.readBytes())
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun restoreNeverOverwritesConflictingDocumentsWithoutExplicitUserConfirmation() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())

        // Create a backup file containing 2 docs: "Contrato.docx" (will conflict) and "Anexo.docx" (new)
        val backupDocConflict = DocumentModel(
            id = "doc-contrato",
            title = "Contrato.docx",
            blocks = listOf(ParagraphBlock(id = "p-old", runs = listOf(TextRun("Versión desde copia de seguridad"))))
        )
        val backupDocNew = DocumentModel(
            id = "doc-anexo",
            title = "Anexo.docx",
            blocks = listOf(ParagraphBlock(id = "p-new", runs = listOf(TextRun("Anexo exclusivo del respaldo"))))
        )
        val backupZipFile = File(tempDir, "respaldo_prueba.zip")
        backupZipFile.outputStream().use { out ->
            val exportRes = backupService.exportBackupToOutputStream(
                out,
                listOf(
                    com.example.domain.repository.BackupDocumentSnapshot(backupDocConflict, isPinned = false),
                    com.example.domain.repository.BackupDocumentSnapshot(backupDocNew, isPinned = false)
                )
            )
            assertTrue(exportRes.isSuccess)
        }

        // Seed Room with a newer local version of "Contrato.docx"
        val localDoc = DocumentModel(
            id = "doc-contrato",
            title = "Contrato.docx",
            blocks = listOf(ParagraphBlock(id = "p-local", runs = listOf(TextRun("Versión local actual"))))
        )
        repo.saveDocument(localDoc)

        val vm = EditorViewModel(repository = repo, backupService = backupService)
        waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.document.id == "doc-contrato" }

        // 1. Inspect backup via ViewModel -> MUST open RestoreBackupConfirmation without touching Room
        vm.inspectBackupFromUri(Uri.fromFile(backupZipFile))
        waitUntil { vm.uiState.value.activeDialog is EditorDialog.RestoreBackupConfirmation }

        val dialog = vm.uiState.value.activeDialog as EditorDialog.RestoreBackupConfirmation
        assertEquals(2, dialog.totalDocuments)
        assertEquals(1, dialog.newDocumentCount)
        assertEquals(listOf("Contrato.docx"), dialog.conflictingTitles)

        // Confirm Room still has the untouched local text and did NOT write "Anexo.docx" yet
        assertEquals(
            "Versión local actual",
            (repo.getDocumentById("doc-contrato")!!.blocks.first() as ParagraphBlock).plainText
        )
        assertEquals(null, repo.getDocumentById("doc-anexo"))

        // 2. Cancel -> nothing changed
        vm.cancelPendingBackupRestore()
        assertEquals(EditorDialog.None, vm.uiState.value.activeDialog)
        assertEquals(null, repo.getDocumentById("doc-anexo"))

        // 3. Re-inspect and confirm SKIP_CONFLICTS -> restores new doc, preserves existing doc untouched
        vm.inspectBackupFromUri(Uri.fromFile(backupZipFile))
        waitUntil { vm.uiState.value.activeDialog is EditorDialog.RestoreBackupConfirmation }
        vm.confirmRestoreBackup(RestoreConflictPolicy.SKIP_CONFLICTS)
        waitUntil { !vm.uiState.value.isBusyFileOperation && vm.uiState.value.statusToast != null }

        assertNotNull("Non-conflicting document should be restored", repo.getDocumentById("doc-anexo"))
        assertEquals(
            "Existing conflicting document must NOT be overwritten when skipping conflicts",
            "Versión local actual",
            (repo.getDocumentById("doc-contrato")!!.blocks.first() as ParagraphBlock).plainText
        )

        // 4. Re-inspect and confirm KEEP_BOTH_AS_COPY -> keeps existing doc AND adds copy with _restaurado
        vm.consumeToast()
        vm.inspectBackupFromUri(Uri.fromFile(backupZipFile))
        waitUntil { vm.uiState.value.activeDialog is EditorDialog.RestoreBackupConfirmation }
        vm.confirmRestoreBackup(RestoreConflictPolicy.KEEP_BOTH_AS_COPY)
        waitUntil { !vm.uiState.value.isBusyFileOperation && vm.uiState.value.statusToast != null }

        val allAfterCopy = repo.getAllDocumentsForBackup()
        assertTrue(
            "Should contain Contrato_restaurado.docx copy",
            allAfterCopy.any { it.document.title == "Contrato_restaurado.docx" }
        )
        assertEquals(
            "Original Contrato.docx must still remain untouched",
            "Versión local actual",
            (repo.getDocumentById("doc-contrato")!!.blocks.first() as ParagraphBlock).plainText
        )

        // 5. Re-inspect and explicitly confirm OVERWRITE_EXISTING -> replaces active document & refreshes UI
        vm.consumeToast()
        val activePara = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first()
        vm.onParagraphTextChanged(activePara.id, "Edición temporal", TextRange(16))
        vm.inspectBackupFromUri(Uri.fromFile(backupZipFile))
        waitUntil { vm.uiState.value.activeDialog is EditorDialog.RestoreBackupConfirmation }
        vm.confirmRestoreBackup(RestoreConflictPolicy.OVERWRITE_EXISTING)
        waitUntil { !vm.uiState.value.isBusyFileOperation && vm.uiState.value.statusToast != null }

        assertEquals(
            "Confirmed overwrite must update Room document",
            "Versión desde copia de seguridad",
            (repo.getDocumentById("doc-contrato")!!.blocks.first() as ParagraphBlock).plainText
        )
        assertEquals(
            "Confirmed overwrite must refresh active document in editor",
            "Versión desde copia de seguridad",
            (vm.uiState.value.document.blocks.first() as ParagraphBlock).plainText
        )
    }

    @Test
    fun corruptBackupShowsClearSpanishErrorMessage() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(repository = repo, backupService = backupService)
        waitUntil { !vm.uiState.value.isLoading }

        val invalidFile = File(tempDir, "invalido.zip").apply { writeText("no es un respaldo") }
        vm.inspectBackupFromUri(Uri.fromFile(invalidFile))
        waitUntil { !vm.uiState.value.isBusyFileOperation && vm.uiState.value.statusToast != null }

        val toast = vm.uiState.value.statusToast
        assertNotNull(toast)
        assertTrue(
            "Expected clear error message for invalid backup, got: $toast",
            toast!!.contains("copia de seguridad", ignoreCase = true)
        )
        assertEquals(EditorDialog.None, vm.uiState.value.activeDialog)
    }
}
