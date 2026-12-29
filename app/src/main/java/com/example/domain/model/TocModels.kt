package com.example.domain.model

import java.util.UUID

enum class TocLeaderStyle(val labelEs: String, val previewChars: String) {
    DOTS("Puntos (......)", "............"),
    DASHES("Guiones (------)", "------------"),
    NONE("Ninguno", "            ")
}

/**
 * Represents a single navigable entry in an automatic Table of Contents.
 * [id] acts as the stable anchor ID pointing to the target heading [ParagraphBlock.id].
 */
data class TocEntry(
    val id: String,
    val title: String,
    val level: Int,
    val pageNumber: Int,
    val blockIndex: Int
)

/**
 * Special non-editable document block representing an automatic Table of Contents (tocBlock).
 * Persisted in document JSON and compatible with Undo/Redo, print pagination, DOCX, and PDF export.
 */
data class TableOfContentsBlock(
    override val id: String = UUID.randomUUID().toString(),
    val title: String = "Tabla de contenido",
    val maxLevel: Int = 3,
    val includeSubtitle: Boolean = false,
    val leaderStyle: TocLeaderStyle = TocLeaderStyle.DOTS,
    val entries: List<TocEntry> = emptyList(),
    val isOutdated: Boolean = false,
    val lastUpdatedAt: Long = System.currentTimeMillis()
) : DocumentBlock
