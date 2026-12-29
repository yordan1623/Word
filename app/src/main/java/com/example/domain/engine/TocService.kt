package com.example.domain.engine

import com.example.domain.model.DocumentModel
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableOfContentsBlock
import com.example.domain.model.TocEntry
import com.example.domain.model.TocLeaderStyle
import com.example.domain.model.ViewLayoutMode
import java.util.UUID

/**
 * Pure domain service for automatic Table of Contents extraction, heading hierarchy resolution,
 * real paginated page-number calculation, and reactive staleness detection.
 */
object TocService {

    /**
     * Maps paragraph styles from Inicio > Estilos y Párrafo to TOC hierarchy levels (1..5).
     * Ignores NORMAL and QUOTE; ignores SUBTITLE by default unless [includeSubtitle] is enabled.
     */
    fun resolveHeadingLevel(
        styleType: ParagraphStyleType,
        includeSubtitle: Boolean = false
    ): Int? = when (styleType) {
        ParagraphStyleType.HEADING_1 -> 1
        ParagraphStyleType.HEADING_2 -> 2
        ParagraphStyleType.HEADING_3 -> 3
        ParagraphStyleType.HEADING_4 -> 4
        ParagraphStyleType.HEADING_5 -> 5
        ParagraphStyleType.SUBTITLE -> if (includeSubtitle) 2 else null
        ParagraphStyleType.NORMAL,
        ParagraphStyleType.QUOTE -> null
    }

    /**
     * Scans all blocks in [document] and builds ordered [TocEntry] items with real page numbers
     * computed via [PaginationEngine] (respecting manual page breaks, paper size, margins,
     * tables, images, and existing TOC blocks).
     *
     * Optional [measuredPageOverrides] allows live post-layout page coordinates from the canvas
     * to refine page assignments when dynamic rendering wraps differently.
     */
    fun extractEntries(
        document: DocumentModel,
        maxLevel: Int = 3,
        includeSubtitle: Boolean = false,
        measuredPageOverrides: Map<String, Int> = emptyMap()
    ): List<TocEntry> {
        val clampedMax = maxLevel.coerceIn(1, 5)
        val printPages = PaginationEngine.paginate(document, ViewLayoutMode.PRINT_LAYOUT)
        val blockIdToPage = HashMap<String, Int>(document.blocks.size)
        for (page in printPages) {
            for (block in page.blocks) {
                blockIdToPage[block.id] = page.pageNumber
            }
        }

        val entries = mutableListOf<TocEntry>()
        document.blocks.forEachIndexed { index, block ->
            if (block is ParagraphBlock) {
                val level = resolveHeadingLevel(block.styleType, includeSubtitle) ?: return@forEachIndexed
                if (level > clampedMax) return@forEachIndexed

                val cleanedTitle = block.plainText.trim().replace(Regex("\\s+"), " ")
                if (cleanedTitle.isEmpty()) return@forEachIndexed

                val realPage = (measuredPageOverrides[block.id] ?: blockIdToPage[block.id] ?: 1)
                    .coerceAtLeast(1)

                entries += TocEntry(
                    id = block.id,
                    title = cleanedTitle,
                    level = level,
                    pageNumber = realPage,
                    blockIndex = index
                )
            }
        }
        return entries
    }

    /**
     * Builds or updates a [TableOfContentsBlock] using two-pass pagination convergence so that
     * page numbers reflect the exact layout AFTER the TOC block itself occupies space on the page.
     */
    fun buildConvergedTocBlock(
        document: DocumentModel,
        insertIndex: Int,
        existingTocId: String? = null,
        title: String = "Tabla de contenido",
        maxLevel: Int = 3,
        includeSubtitle: Boolean = false,
        leaderStyle: TocLeaderStyle = TocLeaderStyle.DOTS,
        measuredPageOverrides: Map<String, Int> = emptyMap()
    ): TableOfContentsBlock {
        val clampedMax = maxLevel.coerceIn(1, 5)
        val tocId = existingTocId ?: UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        // Pass 1: estimate entries from current document
        val initialEntries = extractEntries(
            document = document,
            maxLevel = clampedMax,
            includeSubtitle = includeSubtitle,
            measuredPageOverrides = measuredPageOverrides
        )
        val draftToc = TableOfContentsBlock(
            id = tocId,
            title = title,
            maxLevel = clampedMax,
            includeSubtitle = includeSubtitle,
            leaderStyle = leaderStyle,
            entries = initialEntries,
            isOutdated = false,
            lastUpdatedAt = now
        )

        // Pass 2: simulate document with draft TOC placed so pagination accounts for TOC height
        val simulatedDoc = placeOrReplaceToc(document, draftToc, insertIndex)
        val convergedEntries = extractEntries(
            document = simulatedDoc,
            maxLevel = clampedMax,
            includeSubtitle = includeSubtitle,
            measuredPageOverrides = measuredPageOverrides
        )

        return draftToc.copy(entries = convergedEntries, isOutdated = false, lastUpdatedAt = now)
    }

    /**
     * Inserts a new TOC block (or replaces an existing TOC block) at [insertIndex] with converged page numbers.
     */
    fun insertOrReplaceToc(
        document: DocumentModel,
        insertIndex: Int = 0,
        maxLevel: Int = 3,
        includeSubtitle: Boolean = false,
        leaderStyle: TocLeaderStyle = TocLeaderStyle.DOTS,
        title: String = "Tabla de contenido",
        measuredPageOverrides: Map<String, Int> = emptyMap()
    ): DocumentModel {
        val existingIdx = document.blocks.indexOfFirst { it is TableOfContentsBlock }
        val existingToc = if (existingIdx >= 0) document.blocks[existingIdx] as TableOfContentsBlock else null
        val targetIndex = if (existingIdx >= 0) existingIdx else insertIndex.coerceIn(0, document.blocks.size)

        val built = buildConvergedTocBlock(
            document = document,
            insertIndex = targetIndex,
            existingTocId = existingToc?.id,
            title = title.ifBlank { existingToc?.title ?: "Tabla de contenido" },
            maxLevel = maxLevel,
            includeSubtitle = includeSubtitle,
            leaderStyle = leaderStyle,
            measuredPageOverrides = measuredPageOverrides
        )
        return placeOrReplaceToc(document, built, targetIndex)
    }

    /**
     * Recalculates texts, hierarchy levels, block indices, and exact page numbers for every
     * [TableOfContentsBlock] in [document].
     */
    fun refreshAllTocBlocks(
        document: DocumentModel,
        measuredPageOverrides: Map<String, Int> = emptyMap()
    ): DocumentModel {
        if (document.blocks.none { it is TableOfContentsBlock }) return document

        var updatedDoc = document
        val tocIds = document.blocks.filterIsInstance<TableOfContentsBlock>().map { it.id }
        for (tocId in tocIds) {
            val idx = updatedDoc.blocks.indexOfFirst { it.id == tocId }
            if (idx < 0) continue
            val currentToc = updatedDoc.blocks[idx] as? TableOfContentsBlock ?: continue
            val refreshed = buildConvergedTocBlock(
                document = updatedDoc,
                insertIndex = idx,
                existingTocId = currentToc.id,
                title = currentToc.title,
                maxLevel = currentToc.maxLevel,
                includeSubtitle = currentToc.includeSubtitle,
                leaderStyle = currentToc.leaderStyle,
                measuredPageOverrides = measuredPageOverrides
            )
            updatedDoc = updatedDoc.copy(
                blocks = updatedDoc.blocks.map { if (it.id == tocId) refreshed else it }
            )
        }
        return updatedDoc
    }

    /**
     * Checks each [TableOfContentsBlock] against the current headings and pagination of [document],
     * setting [TableOfContentsBlock.isOutdated] = true whenever any title, level, order, or page number changed.
     */
    fun evaluateOutdatedState(
        document: DocumentModel,
        measuredPageOverrides: Map<String, Int> = emptyMap()
    ): DocumentModel {
        if (document.blocks.none { it is TableOfContentsBlock }) return document

        var changed = false
        val updatedBlocks = document.blocks.map { block ->
            if (block is TableOfContentsBlock) {
                val expected = extractEntries(
                    document = document,
                    maxLevel = block.maxLevel,
                    includeSubtitle = block.includeSubtitle,
                    measuredPageOverrides = measuredPageOverrides
                )
                val outdated = expected != block.entries
                if (outdated != block.isOutdated) {
                    changed = true
                    block.copy(isOutdated = outdated)
                } else {
                    block
                }
            } else {
                block
            }
        }
        return if (changed) document.copy(blocks = updatedBlocks) else document
    }

    fun removeAllTocBlocks(document: DocumentModel): DocumentModel {
        if (document.blocks.none { it is TableOfContentsBlock }) return document
        return document.copy(blocks = document.blocks.filterNot { it is TableOfContentsBlock })
    }

    fun removeTocBlock(document: DocumentModel, tocBlockId: String): DocumentModel {
        return document.copy(blocks = document.blocks.filterNot { it.id == tocBlockId })
    }

    fun findFirstTocBlock(document: DocumentModel): TableOfContentsBlock? {
        return document.blocks.filterIsInstance<TableOfContentsBlock>().firstOrNull()
    }

    private fun placeOrReplaceToc(
        document: DocumentModel,
        tocBlock: TableOfContentsBlock,
        insertIndex: Int
    ): DocumentModel {
        val existingIdx = document.blocks.indexOfFirst { it.id == tocBlock.id }
        val mutable = document.blocks.toMutableList()
        if (existingIdx >= 0) {
            mutable[existingIdx] = tocBlock
        } else {
            val safeIdx = insertIndex.coerceIn(0, mutable.size)
            mutable.add(safeIdx, tocBlock)
        }
        return document.copy(blocks = mutable)
    }
}
