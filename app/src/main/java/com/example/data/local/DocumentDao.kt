package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query(
        """
        SELECT * FROM documents
        WHERE title LIKE '%' || :query || '%' OR previewSnippet LIKE '%' || :query || '%'
        ORDER BY isPinned DESC, updatedAt DESC
        """
    )
    fun searchDocuments(query: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAll(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DocumentEntity?

    @Query("SELECT * FROM documents ORDER BY isPinned DESC, updatedAt DESC LIMIT 1")
    suspend fun getMostRecent(): DocumentEntity?

    @Upsert
    suspend fun upsert(entity: DocumentEntity)

    @Query("UPDATE documents SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM documents")
    suspend fun count(): Int
}

@Dao
interface DocumentRevisionDao {
    @Query("SELECT * FROM document_revisions WHERE documentId = :documentId ORDER BY createdAt DESC")
    fun observeRevisions(documentId: String): Flow<List<DocumentRevisionEntity>>

    @Query("SELECT * FROM document_revisions WHERE documentId = :documentId ORDER BY createdAt DESC")
    suspend fun getRevisionsForDocument(documentId: String): List<DocumentRevisionEntity>

    @Query("SELECT * FROM document_revisions WHERE id = :revisionId LIMIT 1")
    suspend fun getById(revisionId: String): DocumentRevisionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(revision: DocumentRevisionEntity)

    @Query(
        """
        DELETE FROM document_revisions
        WHERE documentId = :documentId
        AND id NOT IN (
            SELECT id FROM document_revisions
            WHERE documentId = :documentId
            ORDER BY createdAt DESC
            LIMIT :keepCount
        )
        """
    )
    suspend fun pruneOldRevisions(documentId: String, keepCount: Int = 15)
}
