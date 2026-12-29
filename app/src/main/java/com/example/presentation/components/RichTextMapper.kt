package com.example.presentation.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.example.domain.model.SearchMatch
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.domain.model.TextScript
import com.example.ui.theme.AccentSearchMatch
import com.example.ui.theme.DocumentFonts

/**
 * Decoupled VisualTransformation bridging pure-domain TextRun spans to Compose rendering
 * without interfering with IME composition, cursor selection, or copy/paste offsets.
 * Supports non-destructive night-writing ink adaptation when Dark Mode is enabled.
 */
class RichRunVisualTransformation(
    private val runs: List<TextRun>,
    private val zoomScale: Float,
    private val searchMatches: List<SearchMatch>,
    private val isDarkCanvas: Boolean = false
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = buildAnnotatedString {
            append(raw)

            var cursor = 0
            for (run in runs) {
                if (run.text.isEmpty()) continue
                val start = cursor.coerceAtMost(raw.length)
                val end = (cursor + run.text.length).coerceAtMost(raw.length)
                cursor = end
                if (end <= start) continue

                val fmt = run.format
                val effectiveSize = when (fmt.script) {
                    TextScript.NONE -> fmt.fontSizePt * zoomScale
                    TextScript.SUBSCRIPT, TextScript.SUPERSCRIPT -> fmt.fontSizePt * 0.72f * zoomScale
                }
                val decoration = when {
                    fmt.isUnderline && fmt.isStrikethrough -> TextDecoration.combine(
                        listOf(TextDecoration.Underline, TextDecoration.LineThrough)
                    )
                    fmt.isUnderline -> TextDecoration.Underline
                    fmt.isStrikethrough -> TextDecoration.LineThrough
                    else -> TextDecoration.None
                }
                val baseline = when (fmt.script) {
                    TextScript.SUPERSCRIPT -> BaselineShift.Superscript
                    TextScript.SUBSCRIPT -> BaselineShift.Subscript
                    TextScript.NONE -> BaselineShift.None
                }

                addStyle(
                    style = SpanStyle(
                        color = adaptInkColorForNightCanvas(fmt.textColorArgb, isDarkCanvas),
                        fontSize = effectiveSize.sp,
                        fontWeight = if (fmt.isBold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (fmt.isItalic) FontStyle.Italic else FontStyle.Normal,
                        fontSynthesis = FontSynthesis.All,
                        fontFamily = DocumentFonts.resolve(fmt.fontFamily),
                        letterSpacing = (fmt.letterSpacingSp * zoomScale).sp,
                        textDecoration = decoration,
                        baselineShift = baseline,
                        background = fmt.highlightColorArgb?.let {
                            if (isDarkCanvas) Color(it).copy(alpha = 0.34f) else Color(it)
                        } ?: Color.Unspecified
                    ),
                    start = start,
                    end = end
                )
            }

            // Overlay active search highlights cleanly
            for (match in searchMatches) {
                val s = match.startIndex.coerceIn(0, raw.length)
                val e = match.endIndex.coerceIn(s, raw.length)
                if (e > s) {
                    addStyle(
                        style = SpanStyle(
                            background = if (isDarkCanvas) AccentSearchMatch.copy(alpha = 0.45f) else AccentSearchMatch
                        ),
                        start = s,
                        end = e
                    )
                }
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

/**
 * Non-destructively maps dark ink colors to comfortable high-contrast luminous equivalents
 * when writing on the obsidian dark canvas, preserving true document colors for light mode and PDF export.
 */
fun adaptInkColorForNightCanvas(argb: Long, isDarkCanvas: Boolean): Color {
    if (!isDarkCanvas) return Color(argb)
    return when (argb) {
        0xFF1A1C20L -> Color(0xFFE7ECF4L)
        0xFF1F497DL -> Color(0xFF82BAFFL)
        0xFF00695CL -> Color(0xFF64D8CBL)
        0xFF7B1F32L -> Color(0xFFF49AAAL)
        0xFF2E3A48L -> Color(0xFFB8C7DCL)
        0xFF535D6BL -> Color(0xFFA5B2C6L)
        0xFFC62828L -> Color(0xFFFF8A80L)
        0xFF2E7D32L -> Color(0xFF81C784L)
        0xFFE65100L -> Color(0xFFFFB74DL)
        0xFF6A1B9AL -> Color(0xFFCE93D8L)
        else -> {
            val c = Color(argb)
            val luma = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
            if (luma < 0.35f) {
                Color(
                    red = (c.red + 0.55f).coerceAtMost(0.95f),
                    green = (c.green + 0.55f).coerceAtMost(0.95f),
                    blue = (c.blue + 0.55f).coerceAtMost(0.95f),
                    alpha = c.alpha
                )
            } else {
                c
            }
        }
    }
}

fun adaptPageSurfaceForNightCanvas(pageBackgroundArgb: Long, isDarkCanvas: Boolean): Color {
    if (!isDarkCanvas) return Color(pageBackgroundArgb)
    return when (pageBackgroundArgb) {
        0xFFFFFFFFL -> Color(0xFF1E232BL)
        0xFFFDF8EEL -> Color(0xFF25211BL) // Warm night parchment
        0xFFF4F6F9L -> Color(0xFF1A1E26L) // Cool slate night paper
        0xFFF0F6FDL -> Color(0xFF19222FL) // Midnight tint paper
        else -> Color(0xFF1E232BL)
    }
}

fun TextAlignment.toComposeTextAlign(): TextAlign = when (this) {
    TextAlignment.LEFT -> TextAlign.Start
    TextAlignment.CENTER -> TextAlign.Center
    TextAlignment.RIGHT -> TextAlign.End
    TextAlignment.JUSTIFY -> TextAlign.Justify
}

/**
 * Resolves placeholder alignment for empty paragraphs.
 * Justified paragraphs align their last/only line to the start edge, so the
 * single-line placeholder ("Escribe aquí...") stays left-aligned rather than stretched.
 */
fun TextAlignment.toComposePlaceholderTextAlign(): TextAlign = when (this) {
    TextAlignment.LEFT -> TextAlign.Start
    TextAlignment.CENTER -> TextAlign.Center
    TextAlignment.RIGHT -> TextAlign.End
    TextAlignment.JUSTIFY -> TextAlign.Start
}

