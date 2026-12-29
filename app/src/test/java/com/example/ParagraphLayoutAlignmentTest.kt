package com.example

import androidx.compose.ui.text.style.TextAlign
import com.example.domain.engine.ParagraphLayoutEngine
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.presentation.components.toComposePlaceholderTextAlign
import com.example.presentation.components.toComposeTextAlign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParagraphLayoutAlignmentTest {

    private val pageWidth = 595.28f
    private val leftMargin = 85.04f
    private val rightMargin = 85.04f

    @Test
    fun calculateAvailableWidth_followsExactFormulaWithoutLeftIndent() {
        val rightIndent = 20f
        val available = ParagraphLayoutEngine.calculateAvailableWidth(
            pageWidth = pageWidth,
            leftMargin = leftMargin,
            rightMargin = rightMargin,
            rightIndent = rightIndent
        )
        val expected = pageWidth - leftMargin - rightMargin - rightIndent
        assertEquals(expected, available, 0.01f)
    }

    @Test
    fun centerAlignment_centersOnExactAvailableWidthRegardlessOfLeftOrFirstLineIndent() {
        val indentedParagraph = ParagraphBlock(
            runs = listOf(TextRun("Título centrado")),
            alignment = TextAlignment.CENTER,
            indentLevel = 2,
            leftIndentDp = 36f,
            firstLineIndentDp = 22f,
            rightIndentDp = 12f
        )

        val metrics = ParagraphLayoutEngine.resolveLayout(
            paragraph = indentedParagraph,
            pageWidth = pageWidth,
            leftMargin = leftMargin,
            rightMargin = rightMargin
        )

        val expectedAvailable = pageWidth - leftMargin - rightMargin - 12f
        assertEquals(expectedAvailable, metrics.availableWidth, 0.01f)
        assertEquals(0f, metrics.startOffset, 0.01f)
        assertEquals(expectedAvailable, metrics.contentBoxWidth, 0.01f)
        assertEquals(expectedAvailable / 2f, metrics.horizontalCenterX, 0.01f)
        assertEquals(0f, metrics.firstLineIndent, 0.01f)
        assertEquals(0f, metrics.restLineIndent, 0.01f)
    }

    @Test
    fun rightAlignment_alignsFlushToRealRightEdgeWithoutLeftIndentClipping() {
        val indentedParagraph = ParagraphBlock(
            runs = listOf(TextRun("Texto alineado a la derecha")),
            alignment = TextAlignment.RIGHT,
            indentLevel = 3,
            leftIndentDp = 48f,
            firstLineIndentDp = 24f,
            rightIndentDp = 15f
        )

        val metrics = ParagraphLayoutEngine.resolveLayout(
            paragraph = indentedParagraph,
            pageWidth = pageWidth,
            leftMargin = leftMargin,
            rightMargin = rightMargin
        )

        val expectedAvailable = pageWidth - leftMargin - rightMargin - 15f
        assertEquals(expectedAvailable, metrics.availableWidth, 0.01f)
        assertEquals(0f, metrics.startOffset, 0.01f)
        assertEquals(expectedAvailable, metrics.contentBoxWidth, 0.01f)
        assertEquals(expectedAvailable, metrics.rightEdgeX, 0.01f)
        assertEquals(0f, metrics.firstLineIndent, 0.01f)
        assertEquals(0f, metrics.restLineIndent, 0.01f)
    }

    @Test
    fun leftAlignment_respectsExplicitLeftIndentAndHangingIndentWithoutOverflow() {
        val paragraph = ParagraphBlock(
            runs = listOf(TextRun("Párrafo con sangría francesa")),
            alignment = TextAlignment.LEFT,
            indentLevel = 1, // 18dp
            leftIndentDp = 20f,
            firstLineIndentDp = -14f,
            rightIndentDp = 10f
        )

        val metrics = ParagraphLayoutEngine.resolveLayout(
            paragraph = paragraph,
            pageWidth = pageWidth,
            leftMargin = leftMargin,
            rightMargin = rightMargin
        )

        val expectedAvailable = pageWidth - leftMargin - rightMargin - 10f
        // Explicit left indent = 18 + 20 = 38; hanging -14 => row starts at 24, restLine = 14
        assertEquals(expectedAvailable, metrics.availableWidth, 0.01f)
        assertEquals(24f, metrics.startOffset, 0.01f)
        assertEquals(0f, metrics.firstLineIndent, 0.01f)
        assertEquals(14f, metrics.restLineIndent, 0.01f)
        assertEquals(expectedAvailable - 24f, metrics.contentBoxWidth, 0.01f)
        assertEquals(expectedAvailable, metrics.rightEdgeX, 0.01f)
    }

    @Test
    fun justifyAlignment_usesFullAvailableWidthFromLeftEdgeToRightEdgeAndKeepsPlaceholderLeft() {
        val paragraph = ParagraphBlock(
            runs = listOf(TextRun("Este párrafo largo verifica la distribución justificada de borde a borde.")),
            alignment = TextAlignment.JUSTIFY,
            leftIndentDp = 0f,
            firstLineIndentDp = 0f,
            rightIndentDp = 0f
        )

        val metrics = ParagraphLayoutEngine.resolveLayout(
            paragraph = paragraph,
            pageWidth = pageWidth,
            leftMargin = leftMargin,
            rightMargin = rightMargin
        )

        val expectedAvailable = pageWidth - leftMargin - rightMargin
        assertEquals(expectedAvailable, metrics.availableWidth, 0.01f)
        assertEquals(0f, metrics.startOffset, 0.01f)
        assertEquals(expectedAvailable, metrics.contentBoxWidth, 0.01f)
        assertEquals(expectedAvailable, metrics.textWrapWidth, 0.01f)
        assertEquals(TextAlign.Justify, TextAlignment.JUSTIFY.toComposeTextAlign())
        assertEquals(TextAlign.Start, TextAlignment.JUSTIFY.toComposePlaceholderTextAlign())
    }

    @Test
    fun placeholderAlignment_matchesAllFourAlignmentModes() {
        assertEquals(TextAlign.Start, TextAlignment.LEFT.toComposePlaceholderTextAlign())
        assertEquals(TextAlign.Center, TextAlignment.CENTER.toComposePlaceholderTextAlign())
        assertEquals(TextAlign.End, TextAlignment.RIGHT.toComposePlaceholderTextAlign())
        assertEquals(TextAlign.Start, TextAlignment.JUSTIFY.toComposePlaceholderTextAlign())
    }

    @Test
    fun extremeLeftIndent_neverCollapsesUsableWidthBelowMinimumOrOverflowsRightMargin() {
        val extremeIndentParagraph = ParagraphBlock(
            runs = listOf(TextRun("Texto con sangría extrema")),
            alignment = TextAlignment.LEFT,
            indentLevel = 5,
            leftIndentDp = 500f,
            firstLineIndentDp = 120f,
            rightIndentDp = 20f
        )

        val metrics = ParagraphLayoutEngine.resolveLayout(
            paragraph = extremeIndentParagraph,
            pageWidth = pageWidth,
            leftMargin = leftMargin,
            rightMargin = rightMargin
        )

        assertTrue(metrics.contentBoxWidth >= ParagraphLayoutEngine.MIN_USABLE_WIDTH)
        assertTrue(metrics.textWrapWidth >= ParagraphLayoutEngine.MIN_USABLE_WIDTH)
        assertEquals(metrics.availableWidth, metrics.rightEdgeX, 0.01f)
    }
}
