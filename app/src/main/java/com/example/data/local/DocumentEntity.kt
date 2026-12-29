package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "documents",
    indices = [
        Index(value = ["isPinned", "updatedAt"]),
        Index(value = ["title"])
    ]
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val language: String,
    val previewSnippet: String,
    val wordCount: Int,
    val pageCount: Int = 1,
    val tableCount: Int = 0,
    val isPinned: Boolean = false,
    val schemaVersion: Int = 3,
    @ColumnInfo(defaultValue = "NONE") val academicFormat: String = "NONE",
    val payloadJson: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "document_revisions",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["documentId", "createdAt"])
    ]
)
data class DocumentRevisionEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val label: String,
    val wordCount: Int,
    val payloadJson: String,
    val createdAt: Long
)
