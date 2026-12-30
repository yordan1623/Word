package com.example.domain.repository

import com.example.domain.model.DocumentModel
import com.example.domain.model.DocumentRevisionSummary
import com.example.domain.model.DocumentSummary
import kotlinx.coroutines.flow.Flow

data class BackupRevisionSnapshot(
    val id: String,
    val label: String,
    val wordCount: Int,
    val payloadJson: String,
    val createdAt: Long
)

data class BackupDocumentSnapshot(
    val document: DocumentModel,
    val isPinned: Boolean,
    val revisions: List<BackupRevisionSnapshot> = emptyList()
)

/**
 * Clean Architecture contract for persistent local Room document & revision storage.
 */
interface DocumentRepository {
    fun observeDocumentSummaries(): Flow<List<DocumentSummary>>
    fun searchDocumentSummaries(query: String): Flow<List<DocumentSummary>>
    suspend fun getDocumentById(id: String): DocumentModel?
    suspend fun saveDocument(document: DocumentModel)
    suspend fun togglePin(id: String, pinned: Boolean)
    suspend fun deleteDocument(id: String)
    suspend fun ensureDefaultDocument(): DocumentModel
    suspend fun createBlankDocument(title: String): DocumentModel
    suspend fun createTemplateDocument(title: String): DocumentModel

    // Local version history snapshots stored relationally in Room
    fun observeRevisions(documentId: String): Flow<List<DocumentRevisionSummary>>
    suspend fun saveRevisionSnapshot(document: DocumentModel, label: String)
    suspend fun restoreRevision(revisionId: String): DocumentModel?

    // Full library backup & restore support
    suspend fun getAllDocumentsForBackup(): List<BackupDocumentSnapshot>
    suspend fun saveRestoredDocument(snapshot: BackupDocumentSnapshot)
}
