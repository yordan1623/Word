package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.docx.DocxService
import com.example.data.local.WordDatabase
import com.example.data.repository.LocalDocumentRepository
import com.example.domain.model.DocumentModel
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.TextRun
import com.example.domain.model.TextStyleFormat
import com.example.presentation.state.AppScreen
import com.example.presentation.state.SaveStatus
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
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpenWithDocxAndDeleteConfirmTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var db: WordDatabase
    private lateinit var docxService: DocxService
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, WordDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        docxService = DocxService(context)
        tempDir = File(context.cacheDir, "open_with_docx_tests_${System.nanoTime()}").apply { mkdirs() }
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

    private fun waitForEditorReady(vm: EditorViewModel) {
        waitUntil { !vm.uiState.value.isLoading && vm.uiState.value.document.blocks.isNotEmpty() }
    }

    private suspend fun createSampleDocxFile(fileName: String, bodyText: String): File {
        val model = DocumentModel(
            id = "src-${System.nanoTime()}",
            title = fileName,
            blocks = listOf(
                ParagraphBlock(
                    id = "p1",
                    runs = listOf(TextRun(bodyText, TextStyleFormat()))
                )
            )
        )
        val bytes = docxService.exportToBytes(model)
        val file = File(tempDir, fileName)
        file.writeBytes(bytes)
        return file
    }

    @Test
    fun manifestConfiguresSingleTaskLauncherAndDocxOpenWithFilter() {
        val pm = context.packageManager

        val activityInfo = pm.getActivityInfo(
            android.content.ComponentName(context, MainActivity::class.java),
            0
        )
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, activityInfo.launchMode)

        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(context.packageName)
        }
        val launcherMatches = pm.queryIntentActivities(launcherIntent, 0)
        assertTrue(
            "MainActivity must retain MAIN/LAUNCHER intent-filter",
            launcherMatches.any { it.activityInfo.name == MainActivity::class.java.name }
        )

        val contentDocxIntent = Intent(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setDataAndType(
                Uri.parse("content://com.example.provider/documents/Contrato.docx"),
                DocxService.DOCX_MIME_TYPE
            )
        }
        val contentMatches = pm.queryIntentActivities(contentDocxIntent, 0)
        assertTrue(
            "MainActivity must resolve ACTION_VIEW for content:// .docx URIs",
            contentMatches.any { it.activityInfo.name == MainActivity::class.java.name }
        )

        val fileDocxIntent = Intent(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setDataAndType(
                Uri.fromFile(File(tempDir, "Informe.docx")),
                DocxService.DOCX_MIME_TYPE
            )
        }
        val fileMatches = pm.queryIntentActivities(fileDocxIntent, 0)
        assertTrue(
            "MainActivity must resolve ACTION_VIEW for file:// .docx URIs",
            fileMatches.any { it.activityInfo.name == MainActivity::class.java.name }
        )
    }

    @Test
    fun importDocxSavesPendingChangesPreservesOriginalNameAndNeverOverwritesSourceFile() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(repository = repo, docxService = docxService)
        waitForEditorReady(vm)

        // Make an unsaved edit to the active document before importing an external .docx
        val originalDocId = vm.uiState.value.document.id
        val firstPara = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first()
        val pendingEditText = "Cambio pendiente que no debe perderse antes de abrir Word externo"
        vm.onParagraphTextChanged(firstPara.id, pendingEditText, TextRange(pendingEditText.length))
        assertEquals(SaveStatus.UNSAVED, vm.uiState.value.saveStatus)

        // Create external .docx file on disk
        val externalFile = createSampleDocxFile(
            fileName = "Contrato_Final_2026.docx",
            bodyText = "Cláusula primera del contrato externo."
        )
        val originalBytes = externalFile.readBytes()

        // Import external file immediately (before the 1.1s autosave timer fires)
        vm.importDocxFromUri(Uri.fromFile(externalFile))
        waitUntil {
            !vm.uiState.value.isBusyFileOperation &&
                vm.uiState.value.document.title == "Contrato_Final_2026.docx"
        }

        // 1. Previous document's unsaved edits must have been persisted to Room
        val savedPrevDoc = repo.getDocumentById(originalDocId)
        assertNotNull("Previous document must exist in Room", savedPrevDoc)
        val savedPrevText = savedPrevDoc!!.blocks
            .filterIsInstance<ParagraphBlock>()
            .joinToString("\n") { it.plainText }
        assertTrue(
            "Pending unsaved edit should be persisted before external import",
            savedPrevText.contains(pendingEditText)
        )

        // 2. Original filename must be preserved and editor screen active
        assertEquals(AppScreen.EDITOR, vm.uiState.value.currentScreen)
        assertEquals("Contrato_Final_2026.docx", vm.uiState.value.document.title)
        assertEquals("Contrato_Final_2026.docx", vm.uiState.value.importedSourceFileName)

        // 3. Editing and saving the imported copy must NEVER overwrite the original received file
        val importedPara = vm.uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().first()
        vm.onParagraphTextChanged(importedPara.id, "Edición local en WordStudio", TextRange(26))
        vm.saveNow()
        waitUntil { vm.uiState.value.saveStatus == SaveStatus.SAVED }

        assertArrayEquals(
            "External source .docx file must never be overwritten",
            originalBytes,
            externalFile.readBytes()
        )
    }

    @Test
    fun unreadableOrCorruptDocxShowsClearErrorWithoutLosingCurrentDocument() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val vm = EditorViewModel(repository = repo, docxService = docxService)
        waitForEditorReady(vm)
        val activeDocId = vm.uiState.value.document.id

        // Case 1: Missing file URI
        val missingFile = File(tempDir, "Inexistente.docx")
        vm.importDocxFromUri(Uri.fromFile(missingFile))
        waitUntil { !vm.uiState.value.isBusyFileOperation && vm.uiState.value.statusToast != null }
        val missingToast = vm.uiState.value.statusToast
        assertNotNull(missingToast)
        assertTrue(
            "Expected clear Spanish error for missing file, got: $missingToast",
            missingToast!!.contains("No se pudo abrir", ignoreCase = true)
        )
        assertEquals(activeDocId, vm.uiState.value.document.id)
        vm.consumeToast()

        // Case 2: Corrupt non-ZIP file with .docx extension
        val corruptFile = File(tempDir, "Danado.docx").apply {
            writeText("esto no es un archivo zip ni OOXML valido")
        }
        vm.importDocxFromUri(Uri.fromFile(corruptFile))
        waitUntil { !vm.uiState.value.isBusyFileOperation && vm.uiState.value.statusToast != null }
        val corruptToast = vm.uiState.value.statusToast
        assertNotNull(corruptToast)
        assertTrue(
            "Expected clear Spanish error for invalid .docx, got: $corruptToast",
            corruptToast!!.contains(".docx", ignoreCase = true) ||
                corruptToast.contains("válido", ignoreCase = true)
        )
        assertEquals(activeDocId, vm.uiState.value.document.id)
    }

    @Test
    fun intentResolutionHandlesOnCreateOnNewIntentAndPreventsDuplicateImportOnRecreation() {
        val firstUri = Uri.fromFile(File(tempDir, "Informe_Inicial.docx"))
        val secondUri = Uri.fromFile(File(tempDir, "Memorando_Nuevo.docx"))

        // 1. Fresh onCreate (savedInstanceState == null) imports once and marks intent consumed
        val launchIntent = Intent(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setDataAndType(firstUri, DocxService.DOCX_MIME_TYPE)
        }
        val firstDecision = MainActivity.resolveExternalDocxIntent(
            incomingIntent = launchIntent,
            isActivityRecreated = false
        )
        assertEquals(MainActivity.ExternalDocxIntentDecision.Import(firstUri), firstDecision)
        assertTrue(launchIntent.getBooleanExtra(MainActivity.EXTRA_DOCX_INTENT_HANDLED, false))

        // 2. Activity recreation (savedInstanceState != null) must NOT import again
        val recreatedDecision = MainActivity.resolveExternalDocxIntent(
            incomingIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(firstUri, DocxService.DOCX_MIME_TYPE)
            },
            isActivityRecreated = true
        )
        assertEquals(MainActivity.ExternalDocxIntentDecision.Ignore, recreatedDecision)

        // 3. Re-dispatching the already-handled launch intent must NOT import again
        val duplicateDispatchDecision = MainActivity.resolveExternalDocxIntent(
            incomingIntent = launchIntent,
            isActivityRecreated = false
        )
        assertEquals(MainActivity.ExternalDocxIntentDecision.Ignore, duplicateDispatchDecision)

        // 4. Relaunch from Android Recents history must NOT import again
        val historyIntent = Intent(Intent.ACTION_VIEW).apply {
            addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
            setDataAndType(secondUri, DocxService.DOCX_MIME_TYPE)
        }
        assertEquals(
            MainActivity.ExternalDocxIntentDecision.Ignore,
            MainActivity.resolveExternalDocxIntent(historyIntent, isActivityRecreated = false)
        )

        // 5. Genuine new intent delivered via onNewIntent MUST import the new file
        val newIntent = Intent(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setDataAndType(secondUri, DocxService.DOCX_MIME_TYPE)
        }
        assertEquals(
            MainActivity.ExternalDocxIntentDecision.Import(secondUri),
            MainActivity.resolveExternalDocxIntent(newIntent, isActivityRecreated = false)
        )

        // 6. ACTION_VIEW without URI reports InvalidUri so user gets a clear error message
        val emptyViewIntent = Intent(Intent.ACTION_VIEW)
        assertEquals(
            MainActivity.ExternalDocxIntentDecision.InvalidUri,
            MainActivity.resolveExternalDocxIntent(emptyViewIntent, isActivityRecreated = false)
        )

        // 7. Standard launcher intent is ignored
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        assertEquals(
            MainActivity.ExternalDocxIntentDecision.Ignore,
            MainActivity.resolveExternalDocxIntent(mainIntent, isActivityRecreated = false)
        )
    }

    @Test
    fun coldStartExternalDocxImportIsNotOverwrittenByInitialDocumentLoad() = runTest(testDispatcher) {
        val repo = LocalDocumentRepository(db.documentDao(), db.revisionDao())
        val externalFile = createSampleDocxFile(
            fileName = "Solicitud_Externa.docx",
            bodyText = "Documento abierto directamente desde Abrir con."
        )

        // Immediately invoke importDocxFromUri right after ViewModel creation (simulating MainActivity.onCreate)
        val vm = EditorViewModel(repository = repo, docxService = docxService)
        vm.importDocxFromUri(Uri.fromFile(externalFile))

        waitUntil(maxAttempts = 100) {
            !vm.uiState.value.isLoading &&
                !vm.uiState.value.isBusyFileOperation &&
                vm.uiState.value.document.title == "Solicitud_Externa.docx"
        }

        // Let any remaining background coroutines settle and verify external document remains active
        Thread.sleep(50)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Solicitud_Externa.docx", vm.uiState.value.document.title)
        assertEquals(AppScreen.EDITOR, vm.uiState.value.currentScreen)
        assertFalse(vm.uiState.value.isLoading)
    }
}
