package com.example.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.docx.DocxService
import com.example.data.pdf.DocumentPdfExporter
import com.example.data.pdf.PdfExportOptions
import com.example.domain.model.DocumentModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportDocumentFormat(
    val extension: String,
    val mimeType: String,
    val labelEs: String
) {
    DOCX("docx", DocxService.DOCX_MIME_TYPE, "Word (.docx)"),
    PDF("pdf", "application/pdf", "PDF (.pdf)")
}

data class SavedFolderInfo(
    val treeUriString: String,
    val displayName: String
)

sealed interface FolderSaveResult {
    data class Success(
        val fileName: String,
        val folderDisplayName: String,
        val documentUriString: String,
        val backupFileName: String? = null
    ) : FolderSaveResult

    data class NeedsFolderSelection(val reason: String) : FolderSaveResult

    data class Error(val message: String) : FolderSaveResult
}

/**
 * Manages local folder selection and document saving via Android Storage Access Framework (SAF).
 *
 * Uses zero-permission `ACTION_OPEN_DOCUMENT_TREE` URIs with persisted read/write grants,
 * validates folder accessibility before every write, and writes valid `.docx` or `.pdf` files.
 */
class StorageFolderService(
    private val context: Context,
    private val docxService: DocxService
) {
    companion object {
        private const val PREFS_NAME = "wordstudio_storage_folder"
        private const val KEY_TREE_URI = "tree_uri"
        private const val KEY_DISPLAY_NAME = "folder_display_name"
    }

    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun persistSelectedFolder(treeUri: Uri): SavedFolderInfo? {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        val displayName = resolveFolderDisplayName(treeUri)
        val info = SavedFolderInfo(
            treeUriString = treeUri.toString(),
            displayName = displayName
        )
        prefs.edit()
            .putString(KEY_TREE_URI, info.treeUriString)
            .putString(KEY_DISPLAY_NAME, info.displayName)
            .apply()
        return info
    }

    fun getSavedFolder(): SavedFolderInfo? {
        val uriStr = prefs.getString(KEY_TREE_URI, null)?.trim().orEmpty()
        if (uriStr.isEmpty()) return null
        val displayName = prefs.getString(KEY_DISPLAY_NAME, null)?.trim().orEmpty()
            .ifEmpty { "Carpeta local" }
        return SavedFolderInfo(treeUriString = uriStr, displayName = displayName)
    }

    fun clearSavedFolder() {
        prefs.edit().remove(KEY_TREE_URI).remove(KEY_DISPLAY_NAME).apply()
    }

    fun hasValidFolderAccess(): Boolean {
        val folder = getSavedFolder() ?: return false
        val treeUri = runCatching { Uri.parse(folder.treeUriString) }.getOrNull() ?: return false
        return isTreeUriAccessible(treeUri)
    }

    fun getValidSavedFolder(): SavedFolderInfo? {
        val folder = getSavedFolder() ?: return null
        val treeUri = runCatching { Uri.parse(folder.treeUriString) }.getOrNull() ?: return null
        return if (isTreeUriAccessible(treeUri)) folder else null
    }

    suspend fun saveDocumentToFolder(
        fileNameInput: String,
        format: ExportDocumentFormat,
        document: DocumentModel
    ): FolderSaveResult = withContext(Dispatchers.IO) {
        val folder = getSavedFolder()
            ?: return@withContext FolderSaveResult.NeedsFolderSelection(
                "Selecciona una carpeta de destino para guardar el documento."
            )

        val treeUri = runCatching { Uri.parse(folder.treeUriString) }.getOrNull()
            ?: return@withContext FolderSaveResult.NeedsFolderSelection(
                "La carpeta guardada no es válida. Elige una nueva carpeta de destino."
            )

        if (!isTreeUriAccessible(treeUri)) {
            return@withContext FolderSaveResult.NeedsFolderSelection(
                "La carpeta anterior ya no está disponible o perdió permisos. Selecciona otra carpeta."
            )
        }

        val finalFileName = normalizeFileName(fileNameInput, format)

        try {
            val resolver = context.contentResolver
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)

            val existingChildUri = findExistingFileInFolder(treeUri, treeDocId, finalFileName)
            var createdBackupName: String? = null

            // Mandatory non-destructive safeguard: if saving a .docx over an existing file,
            // preserve an intact byte-for-byte backup copy in the same folder first.
            if (existingChildUri != null && format == ExportDocumentFormat.DOCX) {
                createdBackupName = createSiblingBackupCopy(
                    resolver = resolver,
                    parentDocUri = parentDocUri,
                    sourceUri = existingChildUri,
                    originalFileName = finalFileName,
                    mimeType = format.mimeType
                )
            }

            val targetDocUri = existingChildUri
                ?: DocumentsContract.createDocument(
                    resolver,
                    parentDocUri,
                    format.mimeType,
                    finalFileName
                )
                ?: return@withContext FolderSaveResult.Error(
                    "No se pudo crear el archivo \"$finalFileName\" en ${folder.displayName}."
                )

            val outputStream = resolver.openOutputStream(targetDocUri, "wt")
                ?: resolver.openOutputStream(targetDocUri)
                ?: return@withContext FolderSaveResult.Error(
                    "No se pudo abrir flujo de escritura para \"$finalFileName\"."
                )

            outputStream.use { out ->
                when (format) {
                    ExportDocumentFormat.DOCX -> {
                        docxService.exportToOutputStream(document, out)
                    }
                    ExportDocumentFormat.PDF -> {
                        val generated = DocumentPdfExporter.generatePdf(
                            context = context,
                            document = document,
                            options = PdfExportOptions()
                        )
                        FileInputStream(generated.file).use { input ->
                            input.copyTo(out)
                        }
                    }
                }
                out.flush()
            }

            FolderSaveResult.Success(
                fileName = finalFileName,
                folderDisplayName = folder.displayName,
                documentUriString = targetDocUri.toString(),
                backupFileName = createdBackupName
            )
        } catch (_: SecurityException) {
            FolderSaveResult.NeedsFolderSelection(
                "Se revocó el permiso de escritura en ${folder.displayName}. Selecciona una carpeta."
            )
        } catch (t: Throwable) {
            FolderSaveResult.Error(
                "Error al guardar el archivo: ${t.localizedMessage ?: "error inesperado"}"
            )
        }
    }

    private fun isTreeUriAccessible(treeUri: Uri): Boolean {
        return runCatching {
            val resolver = context.contentResolver
            val hasGrant = resolver.persistedUriPermissions.any { perm ->
                perm.uri == treeUri && perm.isWritePermission
            }
            if (!hasGrant) return@runCatching false

            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            resolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        }.getOrDefault(false)
    }

    private fun findExistingFileInFolder(
        treeUri: Uri,
        treeDocId: String,
        targetName: String
    ): Uri? {
        return runCatching {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                    if (
                        docId != null &&
                        name != null &&
                        name.equals(targetName, ignoreCase = true) &&
                        mime != DocumentsContract.Document.MIME_TYPE_DIR
                    ) {
                        return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun resolveFolderDisplayName(treeUri: Uri): String {
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        val readableFromId = treeDocId?.let { id ->
            val colonIdx = id.indexOf(':')
            if (colonIdx >= 0 && colonIdx + 1 < id.length) {
                val volume = id.substring(0, colonIdx)
                val relPath = id.substring(colonIdx + 1).trim('/')
                when {
                    relPath.isEmpty() && volume.equals("primary", ignoreCase = true) ->
                        "Almacenamiento interno"
                    relPath.isNotEmpty() && volume.equals("primary", ignoreCase = true) ->
                        relPath
                    relPath.isNotEmpty() -> "$volume/$relPath"
                    else -> volume
                }
            } else {
                id.takeIf { it.isNotBlank() }
            }
        }
        if (!readableFromId.isNullOrBlank()) return readableFromId

        val queriedName = runCatching {
            val docId = treeDocId ?: return@runCatching null
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()

        return queriedName?.takeIf { it.isNotBlank() }
            ?: treeUri.lastPathSegment?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
            ?: "Carpeta local"
    }

    private fun createSiblingBackupCopy(
        resolver: android.content.ContentResolver,
        parentDocUri: Uri,
        sourceUri: Uri,
        originalFileName: String,
        mimeType: String
    ): String? {
        return runCatching {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
            val base = originalFileName
                .removeSuffixIgnoringCase(".docx")
                .trim()
                .ifBlank { "Documento" }
            val backupName = "${base}_respaldo_${timestamp}.docx"
            val backupUri = DocumentsContract.createDocument(
                resolver,
                parentDocUri,
                mimeType,
                backupName
            ) ?: return@runCatching null

            resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(backupUri)?.use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            backupName
        }.getOrNull()
    }

    fun normalizeFileName(rawName: String, format: ExportDocumentFormat): String {
        val cleaned = rawName
            .trim()
            .replace(Regex("[/\\\\:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
        val withoutKnownExt = cleaned
            .removeSuffixIgnoringCase(".docx")
            .removeSuffixIgnoringCase(".pdf")
            .trim()
            .ifBlank { "Documento" }
        return "$withoutKnownExt.${format.extension}"
    }

    private fun String.removeSuffixIgnoringCase(suffix: String): String {
        return if (this.lowercase(Locale.ROOT).endsWith(suffix.lowercase(Locale.ROOT))) {
            this.dropLast(suffix.length)
        } else {
            this
        }
    }
}
