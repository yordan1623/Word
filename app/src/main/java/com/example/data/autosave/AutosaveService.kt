package com.example.data.autosave

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.serializer.DocumentJsonMapper
import com.example.domain.model.DocumentModel
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.TableBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Metadata entry for a temporary local recovery draft stored inside app-private autosave storage.
 */
data class AutosaveDraftEntry(
    val id: String,
    val title: String,
    val filePath: String,
    val lastModifiedIso: String,
    val lastModifiedEpochMs: Long,
    val unsaved: Boolean = true,
    val previewSnippet: String = "",
    val wordCount: Int = 0
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        (nowMs - lastModifiedEpochMs) >= AutosaveService.EXPIRATION_MS

    fun remainingMillis(nowMs: Long = System.currentTimeMillis()): Long =
        (AutosaveService.EXPIRATION_MS - (nowMs - lastModifiedEpochMs)).coerceAtLeast(0L)

    fun remainingLabelEs(nowMs: Long = System.currentTimeMillis()): String {
        val remaining = remainingMillis(nowMs)
        if (remaining <= 0L) return "Expirado"
        val totalMinutes = remaining / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L && minutes > 0L -> "Expira en $hours h $minutes min"
            hours > 0L -> "Expira en $hours h"
            minutes > 0L -> "Expira en $minutes min"
            else -> "Expira en < 1 min"
        }
    }

    fun savedTimeLabelEs(nowMs: Long = System.currentTimeMillis()): String {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val draftCal = Calendar.getInstance().apply { timeInMillis = lastModifiedEpochMs }
        val sameDay = nowCal.get(Calendar.YEAR) == draftCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == draftCal.get(Calendar.DAY_OF_YEAR)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return if (sameDay) {
            "Hoy, ${timeFmt.format(Date(lastModifiedEpochMs))}"
        } else {
            val dateFmt = SimpleDateFormat("dd/MM, HH:mm", Locale.getDefault())
            dateFmt.format(Date(lastModifiedEpochMs))
        }
    }
}

/**
 * Manages temporary local recovery drafts with a strict 24-hour retention policy.
 *
 * - Drafts are stored in private internal storage (`filesDir/autosave/`).
 * - An index (`autosave_index.json`) tracks id, title, file path, ISO-8601 timestamp, and unsaved status.
 * - Expired drafts (>= 24h old) are purged on startup, on app resume, and periodically via WorkManager.
 * - Manually saving a document clears its temporary recovery draft.
 */
class AutosaveService(
    private val context: Context,
    private val autosaveRootDir: File = File(context.filesDir, "autosave")
) {
    companion object {
        const val EXPIRATION_MS: Long = 24L * 60L * 60L * 1000L
        const val INDEX_FILE_NAME = "autosave_index.json"
        const val CLEANUP_WORK_NAME = "wordstudio_autosave_24h_cleanup"

        private val lock = Any()

        fun schedulePeriodicCleanup(context: Context) {
            runCatching {
                val request = PeriodicWorkRequestBuilder<AutosaveCleanupWorker>(
                    3L,
                    TimeUnit.HOURS
                ).build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    CLEANUP_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }
        }

        private fun formatIsoUtc(epochMs: Long): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date(epochMs))
        }
    }

    private fun ensureDir(): File {
        if (!autosaveRootDir.exists()) {
            autosaveRootDir.mkdirs()
        }
        return autosaveRootDir
    }

    private fun indexFile(): File = File(ensureDir(), INDEX_FILE_NAME)

    private fun draftFileForId(docId: String): File {
        val safeId = docId.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "draft" }
        return File(ensureDir(), "draft_$safeId.json")
    }

    suspend fun saveDraft(
        document: DocumentModel,
        nowMs: Long = System.currentTimeMillis()
    ): AutosaveDraftEntry = withContext(Dispatchers.IO) {
        synchronized(lock) {
            ensureDir()
            val targetFile = draftFileForId(document.id)
            val serialized = DocumentJsonMapper.toJson(document)
            writeAtomically(targetFile, serialized)

            val plainText = extractPlainText(document)
            val words = plainText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            val snippet = plainText.replace(Regex("\\s+"), " ").trim().take(120)

            val entry = AutosaveDraftEntry(
                id = document.id,
                title = document.title.ifBlank { "Sin título.docx" },
                filePath = targetFile.absolutePath,
                lastModifiedIso = formatIsoUtc(nowMs),
                lastModifiedEpochMs = nowMs,
                unsaved = true,
                previewSnippet = snippet,
                wordCount = words
            )

            val currentEntries = readIndexInternal()
                .filterNot { it.id == entry.id }
                .filterNot { it.isExpired(nowMs) }
                .toMutableList()
            currentEntries.add(0, entry)
            writeIndexInternal(currentEntries)
            entry
        }
    }

    suspend fun listActiveDrafts(
        nowMs: Long = System.currentTimeMillis()
    ): List<AutosaveDraftEntry> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            purgeExpiredDraftsInternal(nowMs)
            readIndexInternal()
                .filter { !it.isExpired(nowMs) && File(it.filePath).exists() }
                .sortedByDescending { it.lastModifiedEpochMs }
        }
    }

    suspend fun loadDraftDocument(
        draftId: String,
        nowMs: Long = System.currentTimeMillis()
    ): DocumentModel? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            purgeExpiredDraftsInternal(nowMs)
            val entry = readIndexInternal().firstOrNull { it.id == draftId } ?: return@synchronized null
            if (entry.isExpired(nowMs)) {
                deleteDraftInternal(draftId)
                return@synchronized null
            }
            val file = File(entry.filePath)
            if (!file.exists() || !file.canRead()) {
                deleteDraftInternal(draftId)
                return@synchronized null
            }
            val json = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return@synchronized null
            DocumentJsonMapper.fromJson(json)
        }
    }

    suspend fun markSavedAndRemoveDraft(documentId: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            deleteDraftInternal(documentId)
        }
    }

    suspend fun deleteDraft(documentId: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            deleteDraftInternal(documentId)
        }
    }

    suspend fun purgeExpiredDrafts(
        nowMs: Long = System.currentTimeMillis()
    ): Int = withContext(Dispatchers.IO) {
        synchronized(lock) {
            purgeExpiredDraftsInternal(nowMs)
        }
    }

    private fun deleteDraftInternal(documentId: String) {
        val entries = readIndexInternal()
        val removed = entries.filter { it.id == documentId }
        removed.forEach { entry ->
            runCatching { File(entry.filePath).delete() }
        }
        runCatching { draftFileForId(documentId).delete() }
        val remaining = entries.filterNot { it.id == documentId }
        if (remaining.size != entries.size) {
            writeIndexInternal(remaining)
        }
    }

    private fun purgeExpiredDraftsInternal(nowMs: Long): Int {
        ensureDir()
        val entries = readIndexInternal()
        val active = mutableListOf<AutosaveDraftEntry>()
        var purgedCount = 0

        for (entry in entries) {
            val draftFile = File(entry.filePath)
            if (entry.isExpired(nowMs) || !draftFile.exists()) {
                runCatching { draftFile.delete() }
                purgedCount++
            } else {
                active.add(entry)
            }
        }

        if (purgedCount > 0) {
            writeIndexInternal(active)
        }

        // Clean up any orphaned draft files older than 24h not referenced by the index
        val activePaths = active.map { File(it.filePath).absolutePath }.toSet()
        autosaveRootDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name != INDEX_FILE_NAME && file.absolutePath !in activePaths) {
                val ageMs = nowMs - file.lastModified()
                if (ageMs >= EXPIRATION_MS || file.name.endsWith(".tmp")) {
                    if (runCatching { file.delete() }.getOrDefault(false)) {
                        purgedCount++
                    }
                }
            }
        }
        return purgedCount
    }

    private fun readIndexInternal(): List<AutosaveDraftEntry> {
        val file = indexFile()
        if (!file.exists() || !file.canRead()) return emptyList()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val root = JSONObject(raw)
            val arr = root.optJSONArray("borradores") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val path = obj.optString("rutaArchivo", "").trim()
                    if (id.isEmpty() || path.isEmpty()) continue
                    add(
                        AutosaveDraftEntry(
                            id = id,
                            title = obj.optString("titulo", "Sin título.docx"),
                            filePath = path,
                            lastModifiedIso = obj.optString("ultimaModificacion", ""),
                            lastModifiedEpochMs = obj.optLong("ultimaModificacionEpochMs", 0L),
                            unsaved = obj.optBoolean("sinGuardar", true),
                            previewSnippet = obj.optString("previewSnippet", ""),
                            wordCount = obj.optInt("wordCount", 0)
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun writeIndexInternal(entries: List<AutosaveDraftEntry>) {
        val arr = JSONArray()
        for (entry in entries) {
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("titulo", entry.title)
                    put("rutaArchivo", entry.filePath)
                    put("ultimaModificacion", entry.lastModifiedIso)
                    put("ultimaModificacionEpochMs", entry.lastModifiedEpochMs)
                    put("sinGuardar", entry.unsaved)
                    put("previewSnippet", entry.previewSnippet)
                    put("wordCount", entry.wordCount)
                }
            )
        }
        val root = JSONObject().apply {
            put("version", 1)
            put("vigenciaHoras", 24)
            put("borradores", arr)
        }
        writeAtomically(indexFile(), root.toString(2))
    }

    private fun writeAtomically(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            runCatching { tmp.delete() }
        }
    }

    private fun extractPlainText(document: DocumentModel): String {
        val sb = StringBuilder()
        for (block in document.blocks) {
            when (block) {
                is ParagraphBlock -> {
                    val text = block.runs.joinToString("") { it.text }.trim()
                    if (text.isNotEmpty()) {
                        if (sb.isNotEmpty()) sb.append(' ')
                        sb.append(text)
                    }
                }
                is TableBlock -> {
                    block.rows.forEach { row ->
                        row.cells.forEach { cell ->
                            val t = cell.text.trim()
                            if (t.isNotEmpty()) {
                                if (sb.isNotEmpty()) sb.append(' ')
                                sb.append(t)
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        return sb.toString()
    }
}

/**
 * Periodic Android WorkManager worker that cleans up expired (>24h) recovery drafts
 * even when the user does not reopen WordStudio.
 */
class AutosaveCleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            val service = AutosaveService(applicationContext)
            service.purgeExpiredDrafts()
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}
