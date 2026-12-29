package com.example.domain.engine

import com.example.domain.model.ListStyleType
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TextAlignment
import kotlin.math.ceil

/**
 * Resolved horizontal layout geometry for a single paragraph within the page coordinate frame.
 * Guarantees that line measurement, word wrapping, cursor placement, placeholder alignment,
 * interactive canvas rendering, and PDF export all operate on the exact same real usable width.
 */
data class ParagraphLayoutMetrics(
    /** Base usable width: pageWidth - leftMargin - rightMargin - rightIndent (- extraWrapRight). */
    val availableWidth: Float,
    /** Horizontal start inset inside the page's left-margin area. */
    val startOffset: Float,
    /** Horizontal end inset inside the page's right-margin area (rightIndent + extraWrapRight). */
    val endPadding: Float,
    /** Exact box width allocated to the paragraph row content (availableWidth - startOffset). */
    val contentBoxWidth: Float,
    /** Exact text measurement & wrapping width after subtracting quote/list prefix decorations. */
    val textWrapWidth: Float,
    /** First-line indent (always 0f for CENTER and RIGHT so alignment stays centered/right-flush). */
    val firstLineIndent: Float,
    /** Hanging / rest-line indent (always 0f for CENTER and RIGHT). */
    val restLineIndent: Float,
    /** Active paragraph alignment. */
    val alignment: TextAlignment
) {
    /** Exact horizontal center X inside the page's margin-padded writing coordinate space. */
    val horizontalCenterX: Float
        get() = startOffset + (contentBoxWidth / 2f)

    /** Exact right edge X inside the page's margin-padded writing coordinate space. */
    val rightEdgeX: Float
        get() = startOffset + contentBoxWidth
}

/**
 * Single source of truth for computing paragraph available line width and per-alignment
 * horizontal geometry across WordStudio (Canvas Editor, Pagination, Reading Mode, and PDF Export).
 */
object ParagraphLayoutEngine {

    const val MIN_USABLE_WIDTH = 80f
    const val INDENT_STEP_DP = 18f
    const val QUOTE_PREFIX_WIDTH_DP = 11f
    const val LIST_MARKER_PREFIX_WIDTH_DP = 18f

    /**
     * Single canonical helper for computing the real usable line width of a paragraph:
     *   anchoDisponible = anchoPagina - margenIzquierdo - margenDerecho - sangriaDerecha
     *
     * Left indentation is intentionally excluded from this base calculation so switching
     * between Left, Center, Right, and Justify never shifts or clips the available line
     * width using default or residual left indentation.
     */
    fun calculateAvailableWidth(
        pageWidth: Float,
        leftMargin: Float,
        rightMargin: Float,
        rightIndent: Float = 0f,
        extraWrapRight: Float = 0f
    ): Float {
        val rawWidth = pageWidth -
            leftMargin.coerceAtLeast(0f) -
            rightMargin.coerceAtLeast(0f) -
            rightIndent.coerceAtLeast(0f) -
            extraWrapRight.coerceAtLeast(0f)
        return rawWidth.coerceAtLeast(MIN_USABLE_WIDTH)
    }

    /**
     * Computes exact prefix decoration width (quote accent bar and/or list marker)
     * in unscaled logical units so text measurement and rendering widths match identically.
     */
    fun computePrefixWidth(paragraph: ParagraphBlock): Float {
        var prefix = 0f
        if (paragraph.styleType == ParagraphStyleType.QUOTE) {
            prefix += QUOTE_PREFIX_WIDTH_DP
        }
        if (paragraph.listType != ListStyleType.NONE) {
            prefix += LIST_MARKER_PREFIX_WIDTH_DP
        }
        return prefix
    }

    /**
     * Resolves alignment-aware horizontal layout geometry from the page dimensions, margins,
     * explicit paragraph indents, and optional floating-image wrap insets.
     *
     * Per-alignment rules:
     * - LEFT: aligns to start edge of the usable area (left margin or explicit left indent,
     *   compensating hanging indents cleanly without accumulation or right-edge overflow).
     * - CENTER: centers every line, placeholder, and cursor relative to the exact center of
     *   availableWidth without shifting off-center due to left or first-line indentation.
     * - RIGHT: aligns the end of every line strictly to (pageWidth - rightMargin - rightIndent)
     *   without left or first-line indentation pushing text or narrowing usable width.
     * - JUSTIFY: spans from start edge (left margin or explicit left indent) to right edge
     *   across the real available width on all lines except the last (which stays left-aligned).
     */
    fun resolveLayout(
        paragraph: ParagraphBlock,
        pageWidth: Float,
        leftMargin: Float,
        rightMargin: Float,
        extraWrapLeft: Float = 0f,
        extraWrapRight: Float = 0f,
        prefixWidth: Float = computePrefixWidth(paragraph)
    ): ParagraphLayoutMetrics {
        val safeRightIndent = paragraph.rightIndentDp.coerceAtLeast(0f)
        val safeWrapLeft = extraWrapLeft.coerceAtLeast(0f)
        val safeWrapRight = extraWrapRight.coerceAtLeast(0f)
        val safePrefix = prefixWidth.coerceAtLeast(0f)

        val availableWidth = calculateAvailableWidth(
            pageWidth = pageWidth,
            leftMargin = leftMargin,
            rightMargin = rightMargin,
            rightIndent = safeRightIndent,
            extraWrapRight = safeWrapRight
        )

        val endPadding = safeRightIndent + safeWrapRight
        val maxStartOffset = (availableWidth - MIN_USABLE_WIDTH).coerceAtLeast(0f)

        val explicitLeftIndent = ((paragraph.indentLevel * INDENT_STEP_DP) + paragraph.leftIndentDp)
            .coerceAtLeast(0f)
        val rawFirstLine = paragraph.firstLineIndentDp

        val startOffset: Float
        val firstLineIndent: Float
        val restLineIndent: Float

        when (paragraph.alignment) {
            TextAlignment.LEFT, TextAlignment.JUSTIFY -> {
                val baseStart = if (rawFirstLine < 0f) {
                    (explicitLeftIndent + rawFirstLine).coerceAtLeast(0f)
                } else {
                    explicitLeftIndent
                }
                startOffset = (safeWrapLeft + baseStart).coerceIn(0f, maxStartOffset)
                val boxWidth = (availableWidth - startOffset).coerceAtLeast(MIN_USABLE_WIDTH)
                val maxLineIndent = (boxWidth - safePrefix - MIN_USABLE_WIDTH).coerceAtLeast(0f)
                if (rawFirstLine >= 0f) {
                    firstLineIndent = rawFirstLine.coerceAtMost(maxLineIndent)
                    restLineIndent = 0f
                } else {
                    firstLineIndent = 0f
                    restLineIndent = (-rawFirstLine).coerceAtMost(maxLineIndent)
                }
            }

            TextAlignment.CENTER, TextAlignment.RIGHT -> {
                // Compensate left and first-line indentation within the same coordinate frame
                // so centered text/cursor/placeholder align to the exact center of availableWidth
                // and right-aligned text sits flush against (pageWidth - rightMargin - rightIndent).
                startOffset = safeWrapLeft.coerceIn(0f, maxStartOffset)
                firstLineIndent = 0f
                restLineIndent = 0f
            }
        }

        val contentBoxWidth = (availableWidth - startOffset).coerceAtLeast(MIN_USABLE_WIDTH)
        val textWrapWidth = (contentBoxWidth - safePrefix).coerceAtLeast(MIN_USABLE_WIDTH)

        return ParagraphLayoutMetrics(
            availableWidth = availableWidth,
            startOffset = startOffset,
            endPadding = endPadding,
            contentBoxWidth = contentBoxWidth,
            textWrapWidth = textWrapWidth,
            firstLineIndent = firstLineIndent,
            restLineIndent = restLineIndent,
            alignment = paragraph.alignment
        )
    }

    /**
     * Estimates paragraph vertical height using the exact same resolved [ParagraphLayoutMetrics.textWrapWidth]
     * used for rendering, preventing line-wrap mismatches or page-overflow jumps.
     */
    fun estimateParagraphHeightDp(
        paragraph: ParagraphBlock,
        metrics: ParagraphLayoutMetrics
    ): Float {
        val maxFont = paragraph.runs.maxOfOrNull { it.format.fontSizePt } ?: 12f
        val charWidthDp = (maxFont * 0.56f).coerceAtLeast(4.5f)
        val charsPerLine = (metrics.textWrapWidth / charWidthDp).toInt().coerceAtLeast(16)
        val explicitNewlines = paragraph.plainText.count { it == '\n' }
        val textLen = paragraph.plainText.length.coerceAtLeast(1)
        val lines = (ceil(textLen.toDouble() / charsPerLine.toDouble()).toInt() + explicitNewlines)
            .coerceAtLeast(1)
        return lines * (maxFont * 1.38f * paragraph.lineSpacing) +
            paragraph.spaceBeforeDp +
            paragraph.spaceAfterDp
    }
}
