package com.example.presentation.start

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.domain.model.TemplatePreviewStyle
import com.example.ui.theme.PaperSurface
import com.example.ui.theme.RibbonBorder

/**
 * Hardware-accelerated miniature Word page preview rendered directly on Canvas.
 * Eliminates raster asset blur and renders smoothly at 60/120 FPS across all screen densities.
 */
@Composable
fun TemplatePreviewThumbnail(
    style: TemplatePreviewStyle,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.77f)
            .shadow(elevation = 3.dp, shape = RoundedCornerShape(4.dp))
            .clip(RoundedCornerShape(4.dp))
            .background(PaperSurface)
            .border(1.dp, RibbonBorder, RoundedCornerShape(4.dp))
    ) {
        val w = size.width
        val h = size.height
        val pad = w * 0.11f
        val contentW = w - pad * 2f
        val mutedLine = Color(0xFFD0D6E0)
        val darkLine = Color(0xFF47505E)
        val softFill = accentColor.copy(alpha = 0.14f)

        when (style) {
            TemplatePreviewStyle.BLANK -> {
                // Clean crisp paper sheet with subtle Word caret + faint margin guides
                drawLine(
                    color = accentColor,
                    start = Offset(pad, pad * 1.15f),
                    end = Offset(pad, pad * 1.15f + h * 0.11f),
                    strokeWidth = 2.dp.toPx()
                )
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.08f),
                    topLeft = Offset(pad + 6f, pad * 1.15f),
                    size = Size(contentW * 0.35f, h * 0.05f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }

            TemplatePreviewStyle.RESEARCH_REPORT -> {
                // Blue heading
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(pad, pad),
                    size = Size(contentW * 0.78f, h * 0.065f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
                // Body lines
                var y = pad + h * 0.12f
                repeat(3) { idx ->
                    val lineW = if (idx == 2) contentW * 0.65f else contentW
                    drawRect(mutedLine, Offset(pad, y), Size(lineW, h * 0.025f))
                    y += h * 0.05f
                }
                // Subheading + bullets
                y += h * 0.03f
                drawRect(darkLine, Offset(pad, y), Size(contentW * 0.52f, h * 0.032f))
                y += h * 0.06f
                repeat(3) {
                    drawCircle(darkLine, radius = 1.8.dp.toPx(), center = Offset(pad + 4f, y + h * 0.012f))
                    drawRect(mutedLine, Offset(pad + 12f, y), Size(contentW * 0.72f, h * 0.024f))
                    y += h * 0.048f
                }
                // Mini Q1/Q2/Q3 table
                y += h * 0.04f
                val tableH = h * 0.22f
                drawRect(softFill, Offset(pad, y), Size(contentW, tableH * 0.45f))
                drawRect(darkLine.copy(alpha = 0.75f), Offset(pad, y), Size(contentW, tableH), style = Stroke(1.dp.toPx()))
                drawLine(darkLine.copy(alpha = 0.6f), Offset(pad, y + tableH * 0.45f), Offset(pad + contentW, y + tableH * 0.45f), 0.8.dp.toPx())
                drawLine(darkLine.copy(alpha = 0.6f), Offset(pad + contentW / 3f, y), Offset(pad + contentW / 3f, y + tableH), 0.8.dp.toPx())
                drawLine(darkLine.copy(alpha = 0.6f), Offset(pad + contentW * 2f / 3f, y), Offset(pad + contentW * 2f / 3f, y + tableH), 0.8.dp.toPx())
            }

            TemplatePreviewStyle.EXECUTIVE_KPI -> {
                // Top accent banner bar
                drawRect(accentColor, Offset(0f, 0f), Size(w, h * 0.16f))
                drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(pad, h * 0.045f), Size(contentW * 0.68f, h * 0.04f), CornerRadius(2f, 2f))
                drawRoundRect(Color.White.copy(alpha = 0.5f), Offset(pad, h * 0.10f), Size(contentW * 0.45f, h * 0.022f), CornerRadius(2f, 2f))
                // Intro lines
                var y = h * 0.23f
                repeat(2) {
                    drawRect(mutedLine, Offset(pad, y), Size(contentW, h * 0.026f))
                    y += h * 0.052f
                }
                // Merged-header KPI table
                y += h * 0.04f
                val tH = h * 0.36f
                drawRect(softFill, Offset(pad, y), Size(contentW, tH * 0.32f))
                drawRect(accentColor.copy(alpha = 0.8f), Offset(pad, y), Size(contentW, tH), style = Stroke(1.dp.toPx()))
                for (r in 1..2) {
                    val ry = y + tH * (r / 3f)
                    drawLine(accentColor.copy(alpha = 0.55f), Offset(pad, ry), Offset(pad + contentW, ry), 0.8.dp.toPx())
                }
                drawLine(accentColor.copy(alpha = 0.55f), Offset(pad + contentW * 0.38f, y), Offset(pad + contentW * 0.38f, y + tH), 0.8.dp.toPx())
                drawLine(accentColor.copy(alpha = 0.55f), Offset(pad + contentW * 0.7f, y + tH / 3f), Offset(pad + contentW * 0.7f, y + tH), 0.8.dp.toPx())
            }

            TemplatePreviewStyle.MODERN_RESUME -> {
                // Header name + accent divider
                drawRoundRect(accentColor, Offset(pad, pad), Size(contentW * 0.65f, h * 0.06f), CornerRadius(2f, 2f))
                drawRect(mutedLine, Offset(pad, pad + h * 0.085f), Size(contentW * 0.85f, h * 0.022f))
                drawLine(accentColor, Offset(pad, pad + h * 0.14f), Offset(pad + contentW, pad + h * 0.14f), 1.5.dp.toPx())
                // Two structured resume blocks
                var y = pad + h * 0.20f
                repeat(2) {
                    drawRect(darkLine, Offset(pad, y), Size(contentW * 0.42f, h * 0.032f))
                    y += h * 0.058f
                    repeat(3) { lineIdx ->
                        drawRect(mutedLine, Offset(pad, y), Size(if (lineIdx == 2) contentW * 0.68f else contentW, h * 0.024f))
                        y += h * 0.045f
                    }
                    y += h * 0.05f
                }
            }

            TemplatePreviewStyle.MEETING_MINUTES -> {
                // Teal heading + horizontal-rule metadata block + numbered agenda
                drawRoundRect(accentColor, Offset(pad, pad), Size(contentW * 0.72f, h * 0.058f), CornerRadius(2f, 2f))
                var y = pad + h * 0.12f
                drawRect(softFill, Offset(pad, y), Size(contentW * 0.34f, h * 0.16f))
                repeat(3) { r ->
                    val ry = y + r * (h * 0.08f)
                    drawLine(accentColor.copy(alpha = 0.75f), Offset(pad, ry), Offset(pad + contentW, ry), 0.9.dp.toPx())
                }
                y += h * 0.24f
                drawRect(darkLine, Offset(pad, y), Size(contentW * 0.55f, h * 0.032f))
                y += h * 0.065f
                repeat(4) {
                    drawRoundRect(accentColor.copy(alpha = 0.7f), Offset(pad, y), Size(contentW * 0.09f, h * 0.025f), CornerRadius(1f, 1f))
                    drawRect(mutedLine, Offset(pad + contentW * 0.14f, y), Size(contentW * 0.82f, h * 0.024f))
                    y += h * 0.058f
                }
            }

            TemplatePreviewStyle.ACADEMIC_PAPER -> {
                // Centered academic title + author block
                drawRoundRect(
                    color = darkLine,
                    topLeft = Offset(pad + contentW * 0.08f, pad),
                    size = Size(contentW * 0.84f, h * 0.045f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
                drawRect(
                    color = mutedLine,
                    topLeft = Offset(pad + contentW * 0.22f, pad + h * 0.068f),
                    size = Size(contentW * 0.56f, h * 0.02f)
                )
                drawLine(accentColor.copy(alpha = 0.7f), Offset(pad, pad + h * 0.115f), Offset(pad + contentW, pad + h * 0.115f), 1.dp.toPx())
                // Abstract box with left accent bar
                var y = pad + h * 0.15f
                drawRect(softFill, Offset(pad, y), Size(contentW, h * 0.14f))
                drawRect(accentColor, Offset(pad, y), Size(2.5.dp.toPx(), h * 0.14f))
                repeat(3) { idx ->
                    drawRect(mutedLine, Offset(pad + 8f, y + h * 0.025f + idx * h * 0.036f), Size(contentW - 14f, h * 0.018f))
                }
                // Indented academic body paragraph
                y += h * 0.18f
                drawRect(accentColor, Offset(pad, y), Size(contentW * 0.42f, h * 0.028f))
                y += h * 0.05f
                repeat(3) { idx ->
                    val startX = if (idx == 0) pad + contentW * 0.12f else pad
                    val lineW = if (idx == 0) contentW * 0.88f else contentW
                    drawRect(mutedLine, Offset(startX, y), Size(lineW, h * 0.02f))
                    y += h * 0.042f
                }
                // Hanging-indent References block
                y += h * 0.03f
                drawRect(accentColor, Offset(pad, y), Size(contentW * 0.36f, h * 0.026f))
                y += h * 0.048f
                repeat(2) {
                    drawRect(darkLine.copy(alpha = 0.65f), Offset(pad, y), Size(contentW * 0.92f, h * 0.018f))
                    drawRect(mutedLine, Offset(pad + contentW * 0.1f, y + h * 0.032f), Size(contentW * 0.78f, h * 0.018f))
                    y += h * 0.075f
                }
            }

            TemplatePreviewStyle.COVER_LETTER -> {
                // Header name + right-aligned date
                drawRoundRect(accentColor, Offset(pad, pad), Size(contentW * 0.56f, h * 0.052f), CornerRadius(2f, 2f))
                drawRect(mutedLine, Offset(pad, pad + h * 0.072f), Size(contentW * 0.76f, h * 0.02f))
                drawRect(mutedLine, Offset(pad + contentW * 0.62f, pad + h * 0.14f), Size(contentW * 0.38f, h * 0.022f))
                // Formal letter paragraphs
                var y = pad + h * 0.22f
                drawRect(darkLine, Offset(pad, y), Size(contentW * 0.48f, h * 0.026f))
                y += h * 0.065f
                repeat(2) {
                    repeat(3) { lineIdx ->
                        drawRect(mutedLine, Offset(pad, y), Size(if (lineIdx == 2) contentW * 0.72f else contentW, h * 0.022f))
                        y += h * 0.044f
                    }
                    y += h * 0.04f
                }
                // Signature block
                y += h * 0.02f
                drawRect(mutedLine, Offset(pad, y), Size(contentW * 0.28f, h * 0.02f))
                drawRoundRect(accentColor, Offset(pad, y + h * 0.055f), Size(contentW * 0.42f, h * 0.03f), CornerRadius(1.5f, 1.5f))
            }

            TemplatePreviewStyle.BUDGET_INVOICE -> {
                // Invoice header + 4-row banded financial table with highlighted bottom total
                drawRoundRect(accentColor, Offset(pad, pad), Size(contentW * 0.60f, h * 0.055f), CornerRadius(2f, 2f))
                drawRect(mutedLine, Offset(pad, pad + h * 0.08f), Size(contentW * 0.45f, h * 0.024f))
                val y = pad + h * 0.16f
                val tH = h * 0.54f
                val rowH = tH / 4f
                drawRect(softFill, Offset(pad, y), Size(contentW, rowH))
                drawRect(Color(0xFFF3F5F8), Offset(pad, y + rowH * 2f), Size(contentW, rowH))
                drawRect(accentColor.copy(alpha = 0.2f), Offset(pad, y + rowH * 3f), Size(contentW, rowH))
                drawRect(accentColor, Offset(pad, y), Size(contentW, tH), style = Stroke(1.dp.toPx()))
                for (r in 1..3) {
                    drawLine(accentColor.copy(alpha = 0.6f), Offset(pad, y + rowH * r), Offset(pad + contentW, y + rowH * r), 0.8.dp.toPx())
                }
                drawLine(accentColor.copy(alpha = 0.6f), Offset(pad + contentW * 0.58f, y), Offset(pad + contentW * 0.58f, y + rowH * 3f), 0.8.dp.toPx())
                drawLine(accentColor.copy(alpha = 0.6f), Offset(pad + contentW * 0.78f, y), Offset(pad + contentW * 0.78f, y + tH), 0.8.dp.toPx())
            }
        }
    }
}
