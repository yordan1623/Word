package com.example.domain.engine

import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentBlock
import com.example.domain.model.DocumentModel
import com.example.domain.model.DocumentPage
import com.example.domain.model.ListStyleType
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.PageOrientation
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.TableBlock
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
        val totalVerticalMargins = setup.resolvedTopMarginDp + setup.resolvedBottomMarginDp
        val verticalBudget = when (setup.orientation) {
            PageOrientation.PORTRAIT -> setup.pageSize.contentHeightBudgetDp - (totalVerticalMargins * 0.8f)
            PageOrientation.LANDSCAPE -> (setup.pageSize.contentHeightBudgetDp * 0.72f) - (totalVerticalMargins * 0.65f)
        }.coerceAtLeast(220f)

        val avgHorizontalMargin = (setup.resolvedLeftMarginDp + setup.resolvedRightMarginDp) / 2f
        val charsPerLine = computeCharsPerLine(
            horizontalMarginDp = avgHorizontalMargin,
            orientation = setup.orientation
        )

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

            val blockHeight = estimateBlockHeightDp(block, charsPerLine)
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

    private fun computeCharsPerLine(
        horizontalMarginDp: Float,
        orientation: PageOrientation
    ): Float {
        val baseWidthChars = if (orientation == PageOrientation.LANDSCAPE) 66f else 48f
        val marginPenalty = (horizontalMarginDp - 14f) * 0.35f
        return (baseWidthChars - marginPenalty).coerceAtLeast(28f)
    }

    private fun estimateBlockHeightDp(block: DocumentBlock, baseCharsPerLine: Float): Float {
        return when (block) {
            is ParagraphBlock -> {
                val maxFontPt = block.runs.maxOfOrNull { it.format.fontSizePt } ?: 12f
                val fontScale = (maxFontPt / 12f).coerceIn(0.75f, 2.6f)
                val customIndentPenalty = ((block.leftIndentDp + block.rightIndentDp) / 7f).coerceAtLeast(0f)
                val indentPenalty = block.indentLevel * 4f + customIndentPenalty + if (block.listType != ListStyleType.NONE) 3f else 0f
                val effectiveCharsPerLine = max(14f, (baseCharsPerLine / fontScale) - indentPenalty)
                val textLen = max(1, block.plainText.length)
                val explicitNewlines = block.plainText.count { it == '\n' }
                val lines = max(1, ceil(textLen / effectiveCharsPerLine).toInt() + explicitNewlines)
                val lineHeightDp = maxFontPt * 1.38f * block.lineSpacing
                (lines * lineHeightDp) + block.spaceBeforeDp + block.spaceAfterDp + 4f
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
            is PageBreakBlock -> 0f
        }
    }
}
