package com.example.domain.engine

import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentBlock
import com.example.domain.model.DocumentModel
import com.example.domain.model.DocumentPage
import com.example.domain.model.ImageBlock
import com.example.domain.model.ListStyleType
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.PageOrientation
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.TableBlock
import com.example.domain.model.TableOfContentsBlock
import com.example.domain.model.ViewLayoutMode
import kotlin.math.ceil
import kotlin.math.max

/**
 * Pure domain pagination and vertical flow layout engine.
 * Partitions document blocks into discrete printable sheets or continuous flow
 * according to page size, margins, orientation, and explicit page breaks.
 */
object PaginationEngine {

    fun paginate(
        document: DocumentModel,
        viewMode: ViewLayoutMode
    ): List<DocumentPage> {
        if (viewMode == ViewLayoutMode.CONTINUOUS_FLOW) {
            val flowingBlocks = document.blocks.filterNot { it is PageBreakBlock }
            return listOf(
                DocumentPage(
                    pageNumber = 1,
                    totalPages = 1,
                    blocks = flowingBlocks
                )
            )
        }

        val setup = document.pageSetup
        // Compute vertical budget and page geometry directly from exact physical paper size (pt) and margins
        val verticalBudget = setup.usableHeightPt.coerceAtLeast(180f)
        val pageWidthPt = setup.effectiveWidthPt
        val leftMarginPt = setup.resolvedLeftMarginPt
        val rightMarginPt = setup.resolvedRightMarginPt

        val pages = mutableListOf<MutableList<DocumentBlock>>()
        var currentPage = mutableListOf<DocumentBlock>()
        var usedHeight = 0f

        for (block in document.blocks) {
            if (block is PageBreakBlock) {
                pages.add(currentPage)
                currentPage = mutableListOf()
                usedHeight = 0f
                continue
            }

            val blockHeight = estimateBlockHeightDp(
                block = block,
                pageWidthPt = pageWidthPt,
                leftMarginPt = leftMarginPt,
                rightMarginPt = rightMarginPt
            )
            if (currentPage.isNotEmpty() && usedHeight + blockHeight > verticalBudget) {
                pages.add(currentPage)
                currentPage = mutableListOf()
                usedHeight = 0f
            }

            currentPage.add(block)
            usedHeight += blockHeight
        }

        if (currentPage.isNotEmpty() || pages.isEmpty()) {
            pages.add(currentPage)
        }

        val total = pages.size
        return pages.mapIndexed { index, blocks ->
            DocumentPage(
                pageNumber = index + 1,
                totalPages = total,
                blocks = blocks
            )
        }
    }

    private fun estimateBlockHeightDp(
        block: DocumentBlock,
        pageWidthPt: Float,
        leftMarginPt: Float,
        rightMarginPt: Float
    ): Float {
        return when (block) {
            is ParagraphBlock -> {
                val layoutMetrics = ParagraphLayoutEngine.resolveLayout(
                    paragraph = block,
                    pageWidth = pageWidthPt,
                    leftMargin = leftMarginPt,
                    rightMargin = rightMarginPt
                )
                ParagraphLayoutEngine.estimateParagraphHeightDp(block, layoutMetrics) + 4f
            }
            is TableBlock -> {
                val captionHeight = if (block.caption.isNotBlank()) 28f else 0f
                val rowsHeight = block.rows.sumOf { row ->
                    val maxCellLen = row.cells.maxOfOrNull { it.text.length } ?: 1
                    val approxLines = max(1, ceil(maxCellLen / 14.0).toInt())
                    (approxLines * 20 + 18)
                }.toFloat()
                captionHeight + rowsHeight + 18f
            }
            is DividerBlock -> 20f
            is ImageBlock -> if (block.wrapMode.isFloating) 0f else (block.heightDp + 22f)
            is TableOfContentsBlock -> 54f + (block.entries.size.coerceAtLeast(1) * 24f) + 20f
            is PageBreakBlock -> 0f
        }
    }
}
