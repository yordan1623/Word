package com.example.data.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.serializer.DocumentJsonMapper
import com.example.domain.model.DocumentModel
import com.example.domain.model.ImageBlock
import com.example.domain.repository.BackupDocumentSnapshot
import com.example.domain.repository.BackupRevisionSnapshot
import com.example.domain.repository.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class RestoreConflictReason {
    SAME_ID,
    SAME_TITLE
}

enum class RestoreConflictPolicy {
    SKIP_CONFLICTS,
    KEEP_BOTH_AS_COPY,
    OVERWRITE_EXISTING
}

data class StagedBackupEntry(
    val snapshot: BackupDocumentSnapshot,
    val conflictWithDocumentId: String? = null,
    val conflictWithDocumentTitle: String? = null,
    val conflictReason: RestoreConflictReason? = null
) {
    val hasConflict: Boolean get() = conflictWithDocumentId != null
}

data class StagedLibraryBackup(
    val createdAt: Long,
    val sourceLabel: String?,
    val entries: List<StagedBackupEntry>,
    val mediaBytesByKey: Map<String, ByteArray>
) {
    val totalCount: Int get() = entries.size
    val conflictEntries: List<StagedBackupEntry> get() = entries.filter { it.hasConflict }
    val newEntries: List<StagedBackupEntry> get() = entries.filter { !it.hasConflict }
    val hasConflicts: Boolean get() = conflictEntries.isNotEmpty()
}

data class BackupExportResult(
    val isSuccess: Boolean,
    val documentCount: Int = 0,
    val mediaCount: Int = 0,
    val fileName: String? = null,
    val errorMessage: String? = null
)

data class BackupInspectionResult(
    val staged: StagedLibraryBackup? = null,
    val errorMessage: String? = null
) {
    val isSuccess: Boolean get() = staged != null && errorMessage == null
}

data class BackupRestoreResult(
    val restoredNewCount: Int,
    val overwrittenCount: Int,
    val copiedCount: Int,
    val skippedCount: Int,
    val replacedDocumentIdMap: Map<String, String> = emptyMap(),
    val lastRestoredDocumentId: String? = null
) {
    val totalWrittenCount: Int get() = restoredNewCount + overwrittenCount + copiedCount
}

/**
 * Portable, offline ZIP backup & restore service for the entire WordStudio local library.
 *
 * - Exports all Room documents, pinned states, revision histories, and embedded image files
 *   into a single `.zip` archive via zero-permission Storage Access Framework (SAF).
 * - Inspects incoming backups read-only first to detect ID or title collisions so existing
 *   documents are NEVER overwritten without explicit user confirmation.
 */
class LibraryBackupService(private val context: Context) {

    companion object {
        const val BACKUP_MIME_TYPE = "application/zip"
        private const val FORMAT_VERSION = 1
        private const val MANIFEST_ENTRY = "backup_manifest.json"
        private const val MEDIA_PREFIX = "media/"
        private const val MEDIA_URI_SCHEME = "backup_media://"
        private const val MAX_UNZIPPED_BYTES = 48L * 1024L * 1024L // 48 MB zip-bomb safety cap
    }

    fun suggestedBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date(nowMillis))
        return "WordStudio_Respaldo_$stamp.zip"
    }

    suspend fun exportBackupToUri(
        uri: Uri,
        documents: List<BackupDocumentSnapshot>
    ): BackupExportResult = withContext(Dispatchers.IO) {
        if (documents.isEmpty()) {
            return@withContext BackupExportResult(
                isSuccess = false,
                errorMessage = "No hay documentos locales para respaldar."
            )
        }
        val outputStream = try {
            context.contentResolver.openOutputStream(uri, "wt")
                ?: context.contentResolver.openOutputStream(uri)
        } catch (ex: SecurityException) {
            return@withContext BackupExportResult(
                isSuccess = false,
                errorMessage = "No se pudo guardar la copia de seguridad: permiso de escritura denegado."
            )
        } catch (ex: Exception) {
            return@withContext BackupExportResult(
                isSuccess = false,
                errorMessage = "No se pudo crear el archivo de copia de seguridad."
            )
        } ?: return@withContext BackupExportResult(
            isSuccess = false,
            errorMessage = "No se pudo abrir la ubicación seleccionada para guardar la copia de seguridad."
        )

        val fileName = resolveDisplayName(uri) ?: suggestedBackupFileName()
        try {
            outputStream.use { out ->
                val inner = exportBackupToOutputStream(out, documents)
                inner.copy(fileName = fileName)
            }
        } catch (ex: Exception) {
            BackupExportResult(
                isSuccess = false,
                errorMessage = "Error al escribir la copia de seguridad (${ex.localizedMessage ?: "error de E/S"})."
            )
        }
    }

    suspend fun exportBackupToOutputStream(
        outputStream: OutputStream,
        documents: List<BackupDocumentSnapshot>
    ): BackupExportResult = withContext(Dispatchers.IO) {
        if (documents.isEmpty()) {
            return@withContext BackupExportResult(
                isSuccess = false,
                errorMessage = "No hay documentos locales para respaldar."
            )
        }

        // Collect unique embedded image files and remap localFilePath -> portable backup_media://<key>
        val sourcePathToMediaKey = LinkedHashMap<String, String>()
        val mediaKeyToFile = LinkedHashMap<String, File>()

        fun registerMediaPath(rawPath: String): String {
            if (rawPath.isBlank()) return rawPath
            sourcePathToMediaKey[rawPath]?.let { return "$MEDIA_URI_SCHEME$it" }
            val file = File(rawPath)
            if (!file.exists() || !file.isFile || !file.canRead() || file.length() <= 0L) {
                return rawPath
            }
            val safeExt = file.extension.lowercase(Locale.ROOT)
                .takeIf { it in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp") }
                ?: "jpg"
            val mediaKey = "img_${mediaKeyToFile.size + 1}.$safeExt"
            sourcePathToMediaKey[rawPath] = mediaKey
            mediaKeyToFile[mediaKey] = file
            return "$MEDIA_URI_SCHEME$mediaKey"
        }

        fun rewriteModelForExport(model: DocumentModel): DocumentModel {
            val rewrittenBlocks = model.blocks.map { block ->
                if (block is ImageBlock) {
                    block.copy(localFilePath = registerMediaPath(block.localFilePath))
                } else {
                    block
                }
            }
            return model.copy(blocks = rewrittenBlocks)
        }

        val docsJson = JSONArray()
        documents.forEach { snapshot ->
            val exportedModel = rewriteModelForExport(snapshot.document)
            val revsJson = JSONArray()
            snapshot.revisions.forEach { rev ->
                val rewrittenPayload = DocumentJsonMapper.fromJson(rev.payloadJson)
                    ?.let { revModel -> DocumentJsonMapper.toJson(rewriteModelForExport(revModel)) }
                    ?: rev.payloadJson
                revsJson.put(
                    JSONObject().apply {
                        put("id", rev.id)
                        put("label", rev.label)
                        put("wordCount", rev.wordCount)
                        put("payloadJson", rewrittenPayload)
                        put("createdAt", rev.createdAt)
                    }
                )
            }
            docsJson.put(
                JSONObject().apply {
                    put("id", exportedModel.id)
                    put("title", exportedModel.title)
                    put("isPinned", snapshot.isPinned)
                    put("createdAt", exportedModel.createdAt)
                    put("updatedAt", exportedModel.updatedAt)
                    put("documentJson", DocumentJsonMapper.toJson(exportedModel))
                    put("revisions", revsJson)
                }
            )
        }

        val manifest = JSONObject().apply {
            put("formatVersion", FORMAT_VERSION)
            put("appName", "WordStudio")
            put("createdAt", System.currentTimeMillis())
            put("documentCount", documents.size)
            put("mediaCount", mediaKeyToFile.size)
            put("documents", docsJson)
        }

        ZipOutputStream(outputStream).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            mediaKeyToFile.forEach { (mediaKey, file) ->
                zip.putNextEntry(ZipEntry("$MEDIA_PREFIX$mediaKey"))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }

        BackupExportResult(
            isSuccess = true,
            documentCount = documents.size,
            mediaCount = mediaKeyToFile.size
        )
    }

    suspend fun inspectBackupFromUri(
        uri: Uri,
        existingDocuments: List<BackupDocumentSnapshot>
    ): BackupInspectionResult = withContext(Dispatchers.IO) {
        val label = resolveDisplayName(uri)
        var openError: Throwable? = null
        val stream: InputStream? = try {
            context.contentResolver.openInputStream(uri)
        } catch (ex: Throwable) {
            openError = ex
            null
        } ?: if (uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.takeIf { it.isNotBlank() }?.let { path ->
                try {
                    File(path).inputStream()
                } catch (ex: Throwable) {
                    openError = ex
                    null
                }
            }
        } else {
            null
        }

        if (stream == null) {
            val message = when (openError) {
                is SecurityException ->
                    "No se pudo abrir la copia de seguridad: permiso de lectura denegado."
                is FileNotFoundException ->
                    "No se pudo abrir la copia de seguridad: el archivo no existe."
                else ->
                    "No se pudo abrir el archivo de copia de seguridad."
            }
            return@withContext BackupInspectionResult(errorMessage = message)
        }

        stream.use { input ->
            inspectBackupFromInputStream(
                inputStream = input,
                existingDocuments = existingDocuments,
                sourceLabel = label
            )
        }
    }

    suspend fun inspectBackupFromInputStream(
        inputStream: InputStream,
        existingDocuments: List<BackupDocumentSnapshot>,
        sourceLabel: String? = null
    ): BackupInspectionResult = withContext(Dispatchers.IO) {
        try {
            var manifestBytes: ByteArray? = null
            val mediaBytesByKey = LinkedHashMap<String, ByteArray>()
            var totalUnzipped = 0L

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val normalized = entry.name.replace('\\', '/').trimStart('/')
                        if (!normalized.contains("..")) {
                            val baos = ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            var read: Int
                            while (zis.read(buffer).also { read = it } != -1) {
                                totalUnzipped += read
                                if (totalUnzipped > MAX_UNZIPPED_BYTES) {
                                    return@withContext BackupInspectionResult(
                                        errorMessage = "La copia de seguridad excede el límite seguro de 48 MB."
                                    )
                                }
                                baos.write(buffer, 0, read)
                            }
                            when {
                                normalized == MANIFEST_ENTRY -> manifestBytes = baos.toByteArray()
                                normalized.startsWith(MEDIA_PREFIX) -> {
                                    val key = normalized.removePrefix(MEDIA_PREFIX)
                                    if (key.isNotBlank() && !key.contains('/')) {
                                        mediaBytesByKey[key] = baos.toByteArray()
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val rawManifest = manifestBytes
                ?: return@withContext BackupInspectionResult(
                    errorMessage = "El archivo seleccionado no es una copia de seguridad válida de WordStudio."
                )

            val manifestJson = JSONObject(rawManifest.toString(Charsets.UTF_8))
            val docsArray = manifestJson.optJSONArray("documents")
                ?: return@withContext BackupInspectionResult(
                    errorMessage = "La copia de seguridad no contiene lista de documentos."
                )

            val existingById = existingDocuments.associateBy { it.document.id }
            val existingByLowerTitle = existingDocuments.associateBy {
                it.document.title.trim().lowercase(Locale.ROOT)
            }

            val stagedEntries = mutableListOf<StagedBackupEntry>()
            for (i in 0 until docsArray.length()) {
                val obj = docsArray.optJSONObject(i) ?: continue
                val docJson = obj.optString("documentJson", "")
                val parsedDoc = DocumentJsonMapper.fromJson(docJson) ?: continue
                val isPinned = obj.optBoolean("isPinned", false)
                val revisions = mutableListOf<BackupRevisionSnapshot>()
                val revArr = obj.optJSONArray("revisions")
                if (revArr != null) {
                    for (r in 0 until revArr.length()) {
                        val rObj = revArr.optJSONObject(r) ?: continue
                        val payload = rObj.optString("payloadJson", "")
                        if (payload.isBlank()) continue
                        revisions.add(
                            BackupRevisionSnapshot(
                                id = rObj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                label = rObj.optString("label", "Instantánea restaurada"),
                                wordCount = rObj.optInt("wordCount", 0),
                                payloadJson = payload,
                                createdAt = rObj.optLong("createdAt", parsedDoc.updatedAt)
                            )
                        )
                    }
                }
                val snapshot = BackupDocumentSnapshot(
                    document = parsedDoc,
                    isPinned = isPinned,
                    revisions = revisions
                )

                val idMatch = existingById[parsedDoc.id]
                val titleMatch = existingByLowerTitle[parsedDoc.title.trim().lowercase(Locale.ROOT)]
                val conflictTarget = idMatch ?: titleMatch
                val conflictReason = when {
                    idMatch != null -> RestoreConflictReason.SAME_ID
                    titleMatch != null -> RestoreConflictReason.SAME_TITLE
                    else -> null
                }

                stagedEntries.add(
                    StagedBackupEntry(
                        snapshot = snapshot,
                        conflictWithDocumentId = conflictTarget?.document?.id,
                        conflictWithDocumentTitle = conflictTarget?.document?.title,
                        conflictReason = conflictReason
                    )
                )
            }

            if (stagedEntries.isEmpty()) {
                return@withContext BackupInspectionResult(
                    errorMessage = "La copia de seguridad no contiene documentos válidos para restaurar."
                )
            }

            BackupInspectionResult(
                staged = StagedLibraryBackup(
                    createdAt = manifestJson.optLong("createdAt", System.currentTimeMillis()),
                    sourceLabel = sourceLabel,
                    entries = stagedEntries,
                    mediaBytesByKey = mediaBytesByKey
                )
            )
        } catch (ex: Exception) {
            BackupInspectionResult(
                errorMessage = "No se pudo leer la copia de seguridad: el archivo está dañado o no es válido."
            )
        }
    }

    suspend fun commitStagedBackup(
        staged: StagedLibraryBackup,
        policy: RestoreConflictPolicy,
        existingDocuments: List<BackupDocumentSnapshot>,
        repository: DocumentRepository
    ): BackupRestoreResult = withContext(Dispatchers.IO) {
        val imagesDir = File(context.filesDir, "document_images").apply { mkdirs() }
        val extractedMediaPaths = mutableMapOf<String, String>()

        fun materializeMediaPath(rawPath: String): String {
            if (!rawPath.startsWith(MEDIA_URI_SCHEME)) return rawPath
            val key = rawPath.removePrefix(MEDIA_URI_SCHEME)
            extractedMediaPaths[key]?.let { return it }
            val bytes = staged.mediaBytesByKey[key] ?: return rawPath
            val ext = key.substringAfterLast('.', "jpg")
                .lowercase(Locale.ROOT)
                .takeIf { it in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp") }
                ?: "jpg"
            val dest = File(imagesDir, "restored_${UUID.randomUUID().toString().take(10)}.$ext")
            runCatching {
                FileOutputStream(dest).use { it.write(bytes) }
                extractedMediaPaths[key] = dest.absolutePath
            }
            return extractedMediaPaths[key] ?: rawPath
        }

        fun materializeModel(model: DocumentModel): DocumentModel {
            val restoredBlocks = model.blocks.map { block ->
                if (block is ImageBlock) {
                    block.copy(localFilePath = materializeMediaPath(block.localFilePath))
                } else {
                    block
                }
            }
            return model.copy(blocks = restoredBlocks)
        }

        fun materializeRevisions(
            revisions: List<BackupRevisionSnapshot>,
            regenerateIds: Boolean
        ): List<BackupRevisionSnapshot> {
            return revisions.map { rev ->
                val materializedPayload = DocumentJsonMapper.fromJson(rev.payloadJson)
                    ?.let { revModel -> DocumentJsonMapper.toJson(materializeModel(revModel)) }
                    ?: rev.payloadJson
                rev.copy(
                    id = if (regenerateIds) UUID.randomUUID().toString() else rev.id,
                    payloadJson = materializedPayload
                )
            }
        }

        val usedTitlesLower = existingDocuments
            .map { it.document.title.trim().lowercase(Locale.ROOT) }
            .toMutableSet()

        fun generateUniqueCopyTitle(originalTitle: String): String {
            val hasDocx = originalTitle.endsWith(".docx", ignoreCase = true)
            val base = if (hasDocx) originalTitle.dropLast(5) else originalTitle
            val suffix = if (hasDocx) ".docx" else ".docx"
            var candidate = "${base}_restaurado$suffix"
            var index = 2
            while (candidate.trim().lowercase(Locale.ROOT) in usedTitlesLower) {
                candidate = "${base}_restaurado_$index$suffix"
                index++
            }
            usedTitlesLower.add(candidate.trim().lowercase(Locale.ROOT))
            return candidate
        }

        var restoredNewCount = 0
        var overwrittenCount = 0
        var copiedCount = 0
        var skippedCount = 0
        val replacedIdMap = mutableMapOf<String, String>()
        var lastRestoredId: String? = null

        for (entry in staged.entries) {
            if (!entry.hasConflict) {
                val materializedDoc = materializeModel(entry.snapshot.document)
                val restoredSnapshot = entry.snapshot.copy(
                    document = materializedDoc,
                    revisions = materializeRevisions(entry.snapshot.revisions, regenerateIds = false)
                )
                repository.saveRestoredDocument(restoredSnapshot)
                usedTitlesLower.add(materializedDoc.title.trim().lowercase(Locale.ROOT))
                restoredNewCount++
                lastRestoredId = materializedDoc.id
                continue
            }

            when (policy) {
                RestoreConflictPolicy.SKIP_CONFLICTS -> {
                    skippedCount++
                }
                RestoreConflictPolicy.KEEP_BOTH_AS_COPY -> {
                    val newId = UUID.randomUUID().toString()
                    val copyTitle = generateUniqueCopyTitle(entry.snapshot.document.title)
                    val materializedDoc = materializeModel(entry.snapshot.document).copy(
                        id = newId,
                        title = copyTitle
                    )
                    val restoredSnapshot = entry.snapshot.copy(
                        document = materializedDoc,
                        revisions = materializeRevisions(entry.snapshot.revisions, regenerateIds = true)
                    )
                    repository.saveRestoredDocument(restoredSnapshot)
                    copiedCount++
                    lastRestoredId = materializedDoc.id
                }
                RestoreConflictPolicy.OVERWRITE_EXISTING -> {
                    val targetConflictId = entry.conflictWithDocumentId
                    val materializedDoc = materializeModel(entry.snapshot.document)
                    if (targetConflictId != null && targetConflictId != materializedDoc.id) {
                        repository.deleteDocument(targetConflictId)
                        replacedIdMap[targetConflictId] = materializedDoc.id
                    } else if (targetConflictId != null) {
                        replacedIdMap[targetConflictId] = materializedDoc.id
                    }
                    val restoredSnapshot = entry.snapshot.copy(
                        document = materializedDoc,
                        revisions = materializeRevisions(entry.snapshot.revisions, regenerateIds = false)
                    )
                    repository.saveRestoredDocument(restoredSnapshot)
                    overwrittenCount++
                    lastRestoredId = materializedDoc.id
                }
            }
        }

        BackupRestoreResult(
            restoredNewCount = restoredNewCount,
            overwrittenCount = overwrittenCount,
            copiedCount = copiedCount,
            skippedCount = skippedCount,
            replacedDocumentIdMap = replacedIdMap,
            lastRestoredDocumentId = lastRestoredId
        )
    }

    private fun resolveDisplayName(uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)?.substringAfterLast('/')?.trim()
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.trim()?.takeIf { it.isNotBlank() }
    }
}
