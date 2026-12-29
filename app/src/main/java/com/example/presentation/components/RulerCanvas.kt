package com.example.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBlueLight
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WorkspaceRulerTick
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class RulerDragHandle(val labelEs: String) {
    LEFT_MARGIN("Margen izquierdo"),
    RIGHT_MARGIN("Margen derecho"),
    FIRST_LINE_INDENT("Sangría 1ª línea"),
    LEFT_INDENT("Sangría izquierda"),
    RIGHT_INDENT("Sangría derecha"),
    TOP_MARGIN("Margen superior"),
    BOTTOM_MARGIN("Margen inferior")
}

data class ActiveRulerGuide(
    val handle: RulerDragHandle,
    val isHorizontalGuide: Boolean,
    val positionPx: Float,
    val measurementLabel: String
)

data class RulerGeometry(
    val pageLeftPx: Float,
    val pageWidthPx: Float,
    val pageTopPx: Float,
    val pageHeightPx: Float,
    val zoomScale: Float,
    val orientation: PageOrientation,
    val pageSize: PageSizePreset = PageSizePreset.A4
)

/**
 * Pure helper converting screen-independent page dp measurements to centimeters for crisp ruler feedback.
 */
object RulerMeasurementFormatter {
    fun formatCm(
        dpValue: Float,
        basePageWidthDp: Float,
        orientation: PageOrientation,
        pageSize: PageSizePreset = PageSizePreset.A4
    ): String {
        val realPageWidthCm = pageSize.effectiveWidthCm(orientation)
        val safeBase = basePageWidthDp.coerceAtLeast(180f)
        val cm = (dpValue / safeBase) * realPageWidthCm
        return String.format(Locale.forLanguageTag("es-ES"), "%.1f cm", cm)
    }

    fun snapDp(rawDp: Float, stepDp: Float = 2f): Float =
        (rawDp / stepDp).roundToInt() * stepDp
}

/**
 * Top-left decorative corner unifying the Horizontal and Vertical Rulers (classic Word tab-stop box).
 */
@Composable
fun RulerCornerCap(
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    Box(
        modifier = modifier
            .width(26.dp)
            .height(30.dp)
            .background(palette.rulerOuterBg)
            .testTag("ruler_corner_cap"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.width(12.dp).height(12.dp)) {
            // Classic left-tab "L" glyph inside the ruler corner intersection
            drawLine(
                color = Color(0xFFB7C0CE),
                start = Offset(size.width * 0.28f, size.height * 0.22f),
                end = Offset(size.width * 0.28f, size.height * 0.78f),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Square
            )
            drawLine(
                color = Color(0xFFB7C0CE),
                start = Offset(size.width * 0.28f, size.height * 0.78f),
                end = Offset(size.width * 0.78f, size.height * 0.78f),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Square
            )
        }
    }
}

/**
 * Interactive Horizontal Ruler aligned to the live document sheet.
 * Supports dragging:
 * - Left Margin boundary (shaded left margin zone)
 * - Right Margin boundary (shaded right margin zone)
 * - First-Line Indent handle (top downward triangle ▼)
 * - Left / Hanging Paragraph Indent handle (bottom upward triangle ▲ + base square)
 * - Right Paragraph Indent handle (right blue triangle ▲)
 */
@Composable
fun HorizontalRulerBar(
    geometry: RulerGeometry,
    basePageWidthDp: Float,
    leftMarginDp: Float,
    rightMarginDp: Float,
    baseIndentLevelDp: Float,
    leftIndentDp: Float,
    firstLineIndentDp: Float,
    rightIndentDp: Float,
    activeHandle: RulerDragHandle?,
    onDragStart: (RulerDragHandle) -> Unit,
    onLeftMarginPreview: (newLeftMarginDp: Float, guideX: Float, label: String) -> Unit,
    onRightMarginPreview: (newRightMarginDp: Float, guideX: Float, label: String) -> Unit,
    onFirstLineIndentPreview: (newFirstLineDp: Float, guideX: Float, label: String) -> Unit,
    onLeftIndentPreview: (newLeftIndentDp: Float, guideX: Float, label: String) -> Unit,
    onRightIndentPreview: (newRightIndentDp: Float, guideX: Float, label: String) -> Unit,
    onDragFinish: (RulerDragHandle) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val cdHorizontal = stringResource(R.string.cd_horizontal_ruler)

    val latestGeo by rememberUpdatedState(geometry)
    val latestBasePageWidthDp by rememberUpdatedState(basePageWidthDp)
    val latestLeftMarginDp by rememberUpdatedState(leftMarginDp)
    val latestRightMarginDp by rememberUpdatedState(rightMarginDp)
    val latestBaseIndentDp by rememberUpdatedState(baseIndentLevelDp)
    val latestLeftIndentDp by rememberUpdatedState(leftIndentDp)
    val latestFirstLineDp by rememberUpdatedState(firstLineIndentDp)
    val latestRightIndentDp by rememberUpdatedState(rightIndentDp)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnLeftMargin by rememberUpdatedState(onLeftMarginPreview)
    val latestOnRightMargin by rememberUpdatedState(onRightMarginPreview)
    val latestOnFirstLine by rememberUpdatedState(onFirstLineIndentPreview)
    val latestOnLeftIndent by rememberUpdatedState(onLeftIndentPreview)
    val latestOnRightIndent by rememberUpdatedState(onRightIndentPreview)
    val latestOnDragFinish by rememberUpdatedState(onDragFinish)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .background(palette.rulerOuterBg)
            .semantics { contentDescription = cdHorizontal }
            .testTag("horizontal_ruler_interactive")
            .pointerInput(density) {
                var currentHandle: RulerDragHandle? = null
                var dragAccumDp = 0f
                var initialValDp = 0f

                detectDragGestures(
                    onDragStart = { startOffset ->
                        val geo = latestGeo
                        val pxPerDp = with(density) { 1.dp.toPx() } * geo.zoomScale
                        val pageLeft = geo.pageLeftPx
                        val pageRight = geo.pageLeftPx + geo.pageWidthPx
                        val leftMarginX = pageLeft + latestLeftMarginDp * pxPerDp
                        val rightMarginX = pageRight - latestRightMarginDp * pxPerDp
                        val totalLeftIndentDp = latestBaseIndentDp + latestLeftIndentDp
                        val leftIndentX = leftMarginX + totalLeftIndentDp * pxPerDp
                        val firstLineX = leftIndentX + latestFirstLineDp * pxPerDp
                        val rightIndentX = rightMarginX - latestRightIndentDp * pxPerDp
                        val grabRadiusPx = with(density) { 26.dp.toPx() }
                        val isTopHalf = startOffset.y < size.height * 0.48f

                        val picked: RulerDragHandle? = when {
                            // 1. Inside shaded left margin area -> drag Left Page Margin
                            startOffset.x in (pageLeft - grabRadiusPx)..(leftMarginX - with(density) { 5.dp.toPx() }) -> {
                                RulerDragHandle.LEFT_MARGIN
                            }
                            // 2. Inside shaded right margin area -> drag Right Page Margin
                            startOffset.x in (rightMarginX + with(density) { 5.dp.toPx() })..(pageRight + grabRadiusPx) -> {
                                RulerDragHandle.RIGHT_MARGIN
                            }
                            // 3. Top half near First-Line Indent triangle -> drag First-Line Indent
                            isTopHalf && abs(startOffset.x - firstLineX) <= grabRadiusPx -> {
                                RulerDragHandle.FIRST_LINE_INDENT
                            }
                            // 4. Bottom half near Left Indent triangle -> drag Left Paragraph Indent
                            !isTopHalf && abs(startOffset.x - leftIndentX) <= grabRadiusPx -> {
                                RulerDragHandle.LEFT_INDENT
                            }
                            // 5. Near Right Indent blue triangle -> drag Right Paragraph Indent
                            abs(startOffset.x - rightIndentX) <= grabRadiusPx -> {
                                RulerDragHandle.RIGHT_INDENT
                            }
                            // 6. Fallback nearest left/right boundary if user taps near track edges
                            abs(startOffset.x - leftMarginX) <= grabRadiusPx * 1.4f -> {
                                if (isTopHalf) RulerDragHandle.FIRST_LINE_INDENT else RulerDragHandle.LEFT_MARGIN
                            }
                            abs(startOffset.x - rightMarginX) <= grabRadiusPx * 1.4f -> {
                                if (isTopHalf) RulerDragHandle.RIGHT_MARGIN else RulerDragHandle.RIGHT_INDENT
                            }
                            else -> null
                        }

                        currentHandle = picked
                        dragAccumDp = 0f
                        if (picked != null) {
                            initialValDp = when (picked) {
                                RulerDragHandle.LEFT_MARGIN -> latestLeftMarginDp
                                RulerDragHandle.RIGHT_MARGIN -> latestRightMarginDp
                                RulerDragHandle.FIRST_LINE_INDENT -> latestFirstLineDp
                                RulerDragHandle.LEFT_INDENT -> latestLeftIndentDp
                                RulerDragHandle.RIGHT_INDENT -> latestRightIndentDp
                                else -> 0f
                            }
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnDragStart(picked)
                        }
                    },
                    onDrag = { change, dragAmount ->
                        val handle = currentHandle ?: return@detectDragGestures
                        change.consume()
                        val geo = latestGeo
                        val pxPerDp = (with(density) { 1.dp.toPx() } * geo.zoomScale).coerceAtLeast(0.5f)
                        dragAccumDp += dragAmount.x / pxPerDp

                        val pageLeft = geo.pageLeftPx
                        val pageRight = geo.pageLeftPx + geo.pageWidthPx
                        val maxMarginDp = (latestBasePageWidthDp * 0.34f).coerceIn(48f, 104f)
                        val printableWidthDp = (latestBasePageWidthDp - latestLeftMarginDp - latestRightMarginDp).coerceAtLeast(100f)

                        when (handle) {
                            RulerDragHandle.LEFT_MARGIN -> {
                                val next = RulerMeasurementFormatter.snapDp(
                                    (initialValDp + dragAccumDp).coerceIn(8f, maxMarginDp)
                                )
                                val guideX = pageLeft + next * pxPerDp
                                val label = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(next, latestBasePageWidthDp, geo.orientation, geo.pageSize)}"
                                latestOnLeftMargin(next, guideX, label)
                            }
                            RulerDragHandle.RIGHT_MARGIN -> {
                                val next = RulerMeasurementFormatter.snapDp(
                                    (initialValDp - dragAccumDp).coerceIn(8f, maxMarginDp)
                                )
                                val guideX = pageRight - next * pxPerDp
                                val label = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(next, latestBasePageWidthDp, geo.orientation, geo.pageSize)}"
                                latestOnRightMargin(next, guideX, label)
                            }
                            RulerDragHandle.FIRST_LINE_INDENT -> {
                                val minHanging = -(latestBaseIndentDp + latestLeftIndentDp).coerceAtMost(48f)
                                val maxFirstLine = (printableWidthDp * 0.45f).coerceIn(36f, 84f)
                                val next = RulerMeasurementFormatter.snapDp(
                                    (initialValDp + dragAccumDp).coerceIn(minHanging, maxFirstLine)
                                )
                                val leftMarginX = pageLeft + latestLeftMarginDp * pxPerDp
                                val guideX = leftMarginX + (latestBaseIndentDp + latestLeftIndentDp + next) * pxPerDp
                                val label = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(next, latestBasePageWidthDp, geo.orientation, geo.pageSize)}"
                                latestOnFirstLine(next, guideX, label)
                            }
                            RulerDragHandle.LEFT_INDENT -> {
                                val maxLeftIndent = (printableWidthDp * 0.45f).coerceIn(36f, 96f)
                                val next = RulerMeasurementFormatter.snapDp(
                                    (initialValDp + dragAccumDp).coerceIn(0f, maxLeftIndent)
                                )
                                val leftMarginX = pageLeft + latestLeftMarginDp * pxPerDp
                                val guideX = leftMarginX + (latestBaseIndentDp + next) * pxPerDp
                                val label = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(next, latestBasePageWidthDp, geo.orientation, geo.pageSize)}"
                                latestOnLeftIndent(next, guideX, label)
                            }
                            RulerDragHandle.RIGHT_INDENT -> {
                                val maxRightIndent = (printableWidthDp * 0.45f).coerceIn(36f, 96f)
                                val next = RulerMeasurementFormatter.snapDp(
                                    (initialValDp - dragAccumDp).coerceIn(0f, maxRightIndent)
                                )
                                val rightMarginX = pageRight - latestRightMarginDp * pxPerDp
                                val guideX = rightMarginX - next * pxPerDp
                                val label = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(next, latestBasePageWidthDp, geo.orientation, geo.pageSize)}"
                                latestOnRightIndent(next, guideX, label)
                            }
                            else -> Unit
                        }
                    },
                    onDragEnd = {
                        currentHandle?.let { latestOnDragFinish(it) }
                        currentHandle = null
                    },
                    onDragCancel = {
                        currentHandle?.let { latestOnDragFinish(it) }
                        currentHandle = null
                    }
                )
            }
    ) {
        val pxPerDp = 1.dp.toPx() * geometry.zoomScale
        val pageLeftX = geometry.pageLeftPx
        val pageRightX = geometry.pageLeftPx + geometry.pageWidthPx
        val leftMarginX = (pageLeftX + leftMarginDp * pxPerDp).coerceIn(pageLeftX, pageRightX - 30f)
        val rightMarginX = (pageRightX - rightMarginDp * pxPerDp).coerceIn(leftMarginX + 30f, pageRightX)

        val totalLeftIndentDp = baseIndentLevelDp + leftIndentDp
        val leftIndentX = (leftMarginX + totalLeftIndentDp * pxPerDp).coerceIn(leftMarginX, rightMarginX - 16f)
        val firstLineX = (leftIndentX + firstLineIndentDp * pxPerDp).coerceIn(leftMarginX, rightMarginX - 12f)
        val rightIndentX = (rightMarginX - rightIndentDp * pxPerDp).coerceIn(leftIndentX + 16f, rightMarginX)

        // 1. Paper full span (shaded margin background)
        drawRect(
            color = palette.rulerMarginBg,
            topLeft = Offset(pageLeftX, 2.dp.toPx()),
            size = Size((pageRightX - pageLeftX).coerceAtLeast(0f), size.height - 4.dp.toPx())
        )

        // Highlight shaded margin zones while actively dragging them
        if (activeHandle == RulerDragHandle.LEFT_MARGIN) {
            drawRect(
                color = WordBluePrimary.copy(alpha = 0.35f),
                topLeft = Offset(pageLeftX, 2.dp.toPx()),
                size = Size((leftMarginX - pageLeftX).coerceAtLeast(0f), size.height - 4.dp.toPx())
            )
        }
        if (activeHandle == RulerDragHandle.RIGHT_MARGIN) {
            drawRect(
                color = WordBluePrimary.copy(alpha = 0.35f),
                topLeft = Offset(rightMarginX, 2.dp.toPx()),
                size = Size((pageRightX - rightMarginX).coerceAtLeast(0f), size.height - 4.dp.toPx())
            )
        }

        // 2. Active printable text track
        drawRect(
            color = palette.rulerActiveTrack,
            topLeft = Offset(leftMarginX, 2.dp.toPx()),
            size = Size((rightMarginX - leftMarginX).coerceAtLeast(0f), size.height - 4.dp.toPx())
        )

        // 3. Centimeter ticks relative to leftMarginX (0 cm at left margin, just like desktop Word!)
        val realPageWidthCm = geometry.pageSize.effectiveWidthCm(geometry.orientation)
        val pxPerCm = (geometry.pageWidthPx / realPageWidthCm).coerceAtLeast(10f)
        val textPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.argb(225, 218, 224, 234)
            textSize = 9.dp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
        }

        // Draw ticks going right from leftMarginX and left into left margin zone
        val maxCmRight = ((pageRightX - leftMarginX) / pxPerCm).toInt() + 1
        val maxCmLeft = ((leftMarginX - pageLeftX) / pxPerCm).toInt() + 1
        val quarterStepPx = pxPerCm / 4f

        for (q in -(maxCmLeft * 4)..(maxCmRight * 4)) {
            val x = leftMarginX + q * quarterStepPx
            if (x < pageLeftX + 2f || x > pageRightX - 2f) continue
            val absQ = abs(q)
            val isMajor = absQ > 0 && absQ % 4 == 0
            val isHalf = absQ % 4 == 2
            val cmNum = absQ / 4
            if (isMajor && cmNum % 2 == 0) {
                drawContext.canvas.nativeCanvas.drawText(
                    cmNum.toString(),
                    x,
                    size.height * 0.64f,
                    textPaint
                )
            } else if (isMajor) {
                val h = size.height * 0.36f
                val top = (size.height - h) / 2f
                drawLine(
                    color = WorkspaceRulerTick.copy(alpha = 0.8f),
                    start = Offset(x, top),
                    end = Offset(x, top + h),
                    strokeWidth = 1.1f
                )
            } else {
                val h = if (isHalf) size.height * 0.28f else size.height * 0.16f
                val top = (size.height - h) / 2f
                drawLine(
                    color = WorkspaceRulerTick.copy(alpha = if (isHalf) 0.65f else 0.38f),
                    start = Offset(x, top),
                    end = Offset(x, top + h),
                    strokeWidth = 0.9f
                )
            }
        }

        // 4. Crisp Margin Boundary Bars (Left & Right)
        val leftMarginActive = activeHandle == RulerDragHandle.LEFT_MARGIN
        drawLine(
            color = if (leftMarginActive) WordBlueLight else Color(0xFF9AA3B4),
            start = Offset(leftMarginX, 2.dp.toPx()),
            end = Offset(leftMarginX, size.height - 2.dp.toPx()),
            strokeWidth = if (leftMarginActive) 2.2.dp.toPx() else 1.2.dp.toPx()
        )
        // Small tactile grip pill in left margin zone
        val leftGripCenterX = (leftMarginX - 7.dp.toPx()).coerceAtLeast(pageLeftX + 3.dp.toPx())
        if (leftMarginX - pageLeftX > 10.dp.toPx()) {
            drawRoundRect(
                color = if (leftMarginActive) WordBlueLight else Color(0xFF7B8596),
                topLeft = Offset(leftGripCenterX - 1.5.dp.toPx(), size.height * 0.28f),
                size = Size(3.dp.toPx(), size.height * 0.44f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }

        val rightMarginActive = activeHandle == RulerDragHandle.RIGHT_MARGIN
        drawLine(
            color = if (rightMarginActive) WordBlueLight else Color(0xFF9AA3B4),
            start = Offset(rightMarginX, 2.dp.toPx()),
            end = Offset(rightMarginX, size.height - 2.dp.toPx()),
            strokeWidth = if (rightMarginActive) 2.2.dp.toPx() else 1.2.dp.toPx()
        )
        val rightGripCenterX = (rightMarginX + 7.dp.toPx()).coerceAtMost(pageRightX - 3.dp.toPx())
        if (pageRightX - rightMarginX > 10.dp.toPx()) {
            drawRoundRect(
                color = if (rightMarginActive) WordBlueLight else Color(0xFF7B8596),
                topLeft = Offset(rightGripCenterX - 1.5.dp.toPx(), size.height * 0.28f),
                size = Size(3.dp.toPx(), size.height * 0.44f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }

        // 5. First-Line Indent Handle (Top downward triangle ▼)
        val firstLineActive = activeHandle == RulerDragHandle.FIRST_LINE_INDENT
        val triHalfW = 5.5.dp.toPx()
        val topTriangle = Path().apply {
            moveTo(firstLineX - triHalfW, 2.dp.toPx())
            lineTo(firstLineX + triHalfW, 2.dp.toPx())
            lineTo(firstLineX, 10.dp.toPx())
            close()
        }
        drawPath(
            path = topTriangle,
            color = if (firstLineActive) WordBlueLight else Color(0xFFF0F3F8)
        )

        // 6. Left / Hanging Indent Handle (Bottom upward triangle ▲ + rectangular base)
        val leftIndentActive = activeHandle == RulerDragHandle.LEFT_INDENT
        val bottomTriangle = Path().apply {
            moveTo(leftIndentX, size.height - 12.dp.toPx())
            lineTo(leftIndentX - triHalfW, size.height - 5.dp.toPx())
            lineTo(leftIndentX + triHalfW, size.height - 5.dp.toPx())
            close()
        }
        drawPath(
            path = bottomTriangle,
            color = if (leftIndentActive) WordBlueLight else Color(0xFFF0F3F8)
        )
        drawRect(
            color = if (leftIndentActive) WordBlueLight else Color(0xFFD5DCE8),
            topLeft = Offset(leftIndentX - triHalfW, size.height - 4.5.dp.toPx()),
            size = Size(triHalfW * 2f, 3.dp.toPx())
        )

        // 7. Right Paragraph Indent Handle (Blue upward triangle ▲)
        val rightIndentActive = activeHandle == RulerDragHandle.RIGHT_INDENT
        val rightTriangle = Path().apply {
            moveTo(rightIndentX, size.height - 11.dp.toPx())
            lineTo(rightIndentX - triHalfW, size.height - 2.dp.toPx())
            lineTo(rightIndentX + triHalfW, size.height - 2.dp.toPx())
            close()
        }
        drawPath(
            path = rightTriangle,
            color = if (rightIndentActive) Color(0xFF8CC4FF) else WordBlueLight
        )

        // Bottom crisp hairline divider
        drawLine(
            color = Color(0xFF17191D),
            start = Offset(0f, size.height - 1f),
            end = Offset(size.width, size.height - 1f),
            strokeWidth = 1.5f
        )
    }
}

/**
 * Interactive Vertical Ruler along the left edge of the document canvas.
 * Allows dragging Top Margin and Bottom Margin handles with live horizontal alignment guides.
 */
@Composable
fun VerticalRulerBar(
    geometry: RulerGeometry,
    basePageWidthDp: Float,
    topMarginDp: Float,
    bottomMarginDp: Float,
    activeHandle: RulerDragHandle?,
    onDragStart: (RulerDragHandle) -> Unit,
    onTopMarginPreview: (newTopMarginDp: Float, guideY: Float, label: String) -> Unit,
    onBottomMarginPreview: (newBottomMarginDp: Float, guideY: Float, label: String) -> Unit,
    onDragFinish: (RulerDragHandle) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val cdVertical = stringResource(R.string.cd_vertical_ruler)

    val latestGeo by rememberUpdatedState(geometry)
    val latestBasePageWidthDp by rememberUpdatedState(basePageWidthDp)
    val latestTopMarginDp by rememberUpdatedState(topMarginDp)
    val latestBottomMarginDp by rememberUpdatedState(bottomMarginDp)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnTopMargin by rememberUpdatedState(onTopMarginPreview)
    val latestOnBottomMargin by rememberUpdatedState(onBottomMarginPreview)
    val latestOnDragFinish by rememberUpdatedState(onDragFinish)

    Canvas(
        modifier = modifier
            .width(26.dp)
            .fillMaxHeight()
            .background(palette.rulerOuterBg)
            .semantics { contentDescription = cdVertical }
            .testTag("vertical_ruler_interactive")
            .pointerInput(density) {
                var currentHandle: RulerDragHandle? = null
                var dragAccumDp = 0f
                var initialValDp = 0f

                detectDragGestures(
                    onDragStart = { startOffset ->
                        val geo = latestGeo
                        val pxPerDp = with(density) { 1.dp.toPx() } * geo.zoomScale
                        val sheetTop = geo.pageTopPx
                        val sheetBottom = (sheetTop + geo.pageHeightPx).coerceAtMost(size.height.toFloat() - with(density) { 8.dp.toPx() })
                        val topMarginY = sheetTop + latestTopMarginDp * pxPerDp
                        val bottomMarginY = (sheetBottom - latestBottomMarginDp * pxPerDp).coerceAtLeast(topMarginY + 40f)
                        val grabRadiusPx = with(density) { 30.dp.toPx() }

                        val picked = when {
                            startOffset.y <= topMarginY + grabRadiusPx -> RulerDragHandle.TOP_MARGIN
                            startOffset.y >= bottomMarginY - grabRadiusPx -> RulerDragHandle.BOTTOM_MARGIN
                            else -> null
                        }

                        currentHandle = picked
                        dragAccumDp = 0f
                        if (picked != null) {
                            initialValDp = if (picked == RulerDragHandle.TOP_MARGIN) latestTopMarginDp else latestBottomMarginDp
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnDragStart(picked)
                        }
                    },
                    onDrag = { change, dragAmount ->
                        val handle = currentHandle ?: return@detectDragGestures
                        change.consume()
                        val geo = latestGeo
                        val pxPerDp = (with(density) { 1.dp.toPx() } * geo.zoomScale).coerceAtLeast(0.5f)
                        dragAccumDp += dragAmount.y / pxPerDp

                        val sheetTop = geo.pageTopPx
                        val sheetBottom = (sheetTop + geo.pageHeightPx).coerceAtMost(size.height.toFloat() - with(density) { 8.dp.toPx() })

                        when (handle) {
                            RulerDragHandle.TOP_MARGIN -> {
                                val next = RulerMeasurementFormatter.snapDp(
                                    (initialValDp + dragAccumDp).coerceIn(8f, 108f)
                                )
                                val guideY = sheetTop + next * pxPerDp
                                val label = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(next, latestBasePageWidthDp, geo.orientation, geo.pageSize)}"
                                latestOnTopMargin(next, guideY, label)
                            }
                            RulerDragHandle.BOTTOM_MARGIN -> {
                                val next = RulerMeasurementFormatter.snapDp(
                                    (initialValDp - dragAccumDp).coerceIn(8f, 108f)
                                )
                                val guideY = (sheetBottom - next * pxPerDp).coerceAtLeast(sheetTop + 48f)
                                val label = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(next, latestBasePageWidthDp, geo.orientation, geo.pageSize)}"
                                latestOnBottomMargin(next, guideY, label)
                            }
                            else -> Unit
                        }
                    },
                    onDragEnd = {
                        currentHandle?.let { latestOnDragFinish(it) }
                        currentHandle = null
                    },
                    onDragCancel = {
                        currentHandle?.let { latestOnDragFinish(it) }
                        currentHandle = null
                    }
                )
            }
    ) {
        val pxPerDp = 1.dp.toPx() * geometry.zoomScale
        val sheetTopY = geometry.pageTopPx
        val sheetBottomY = (sheetTopY + geometry.pageHeightPx).coerceAtMost(size.height - 8.dp.toPx())
        val topMarginY = (sheetTopY + topMarginDp * pxPerDp).coerceIn(sheetTopY + 6f, sheetBottomY - 40f)
        val bottomMarginY = (sheetBottomY - bottomMarginDp * pxPerDp).coerceIn(topMarginY + 40f, sheetBottomY - 6f)

        // 1. Full sheet vertical span (shaded margin zones)
        drawRect(
            color = palette.rulerMarginBg,
            topLeft = Offset(2.dp.toPx(), sheetTopY),
            size = Size(size.width - 4.dp.toPx(), (sheetBottomY - sheetTopY).coerceAtLeast(0f))
        )

        if (activeHandle == RulerDragHandle.TOP_MARGIN) {
            drawRect(
                color = WordBluePrimary.copy(alpha = 0.35f),
                topLeft = Offset(2.dp.toPx(), sheetTopY),
                size = Size(size.width - 4.dp.toPx(), (topMarginY - sheetTopY).coerceAtLeast(0f))
            )
        }
        if (activeHandle == RulerDragHandle.BOTTOM_MARGIN) {
            drawRect(
                color = WordBluePrimary.copy(alpha = 0.35f),
                topLeft = Offset(2.dp.toPx(), bottomMarginY),
                size = Size(size.width - 4.dp.toPx(), (sheetBottomY - bottomMarginY).coerceAtLeast(0f))
            )
        }

        // 2. Active printable vertical track
        drawRect(
            color = palette.rulerActiveTrack,
            topLeft = Offset(2.dp.toPx(), topMarginY),
            size = Size(size.width - 4.dp.toPx(), (bottomMarginY - topMarginY).coerceAtLeast(0f))
        )

        // 3. Centimeter ticks relative to topMarginY
        val realPageWidthCm = geometry.pageSize.effectiveWidthCm(geometry.orientation)
        val pxPerCm = (geometry.pageWidthPx / realPageWidthCm).coerceAtLeast(10f)
        val quarterStepPx = pxPerCm / 4f
        val textPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.argb(215, 210, 216, 228)
            textSize = 8.5.dp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
        }

        val maxCmDown = ((sheetBottomY - topMarginY) / pxPerCm).toInt() + 1
        val maxCmUp = ((topMarginY - sheetTopY) / pxPerCm).toInt() + 1
        for (q in -(maxCmUp * 4)..(maxCmDown * 4)) {
            val y = topMarginY + q * quarterStepPx
            if (y < sheetTopY + 3f || y > sheetBottomY - 3f) continue
            val absQ = abs(q)
            val isMajor = absQ > 0 && absQ % 4 == 0
            val isHalf = absQ % 4 == 2
            val cmNum = absQ / 4
            if (isMajor && cmNum % 2 == 0) {
                drawContext.canvas.nativeCanvas.drawText(
                    cmNum.toString(),
                    size.width * 0.5f,
                    y + 3.dp.toPx(),
                    textPaint
                )
            } else if (isMajor) {
                val w = size.width * 0.42f
                val left = (size.width - w) / 2f
                drawLine(
                    color = WorkspaceRulerTick.copy(alpha = 0.78f),
                    start = Offset(left, y),
                    end = Offset(left + w, y),
                    strokeWidth = 1.1f
                )
            } else {
                val w = if (isHalf) size.width * 0.32f else size.width * 0.18f
                val left = (size.width - w) / 2f
                drawLine(
                    color = WorkspaceRulerTick.copy(alpha = if (isHalf) 0.62f else 0.36f),
                    start = Offset(left, y),
                    end = Offset(left + w, y),
                    strokeWidth = 0.9f
                )
            }
        }

        // 4. Top Margin interactive handle bar + tactile pill
        val topActive = activeHandle == RulerDragHandle.TOP_MARGIN
        drawLine(
            color = if (topActive) WordBlueLight else Color(0xFFD5DCE8),
            start = Offset(2.dp.toPx(), topMarginY),
            end = Offset(size.width - 2.dp.toPx(), topMarginY),
            strokeWidth = if (topActive) 2.4.dp.toPx() else 1.5.dp.toPx()
        )
        drawRoundRect(
            color = if (topActive) WordBlueLight else Color(0xFF9AA3B4),
            topLeft = Offset(size.width * 0.25f, (topMarginY - 6.dp.toPx()).coerceAtLeast(sheetTopY + 2.dp.toPx())),
            size = Size(size.width * 0.5f, 3.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )

        // 5. Bottom Margin interactive handle bar + tactile pill
        val bottomActive = activeHandle == RulerDragHandle.BOTTOM_MARGIN
        drawLine(
            color = if (bottomActive) WordBlueLight else Color(0xFFD5DCE8),
            start = Offset(2.dp.toPx(), bottomMarginY),
            end = Offset(size.width - 2.dp.toPx(), bottomMarginY),
            strokeWidth = if (bottomActive) 2.4.dp.toPx() else 1.5.dp.toPx()
        )
        drawRoundRect(
            color = if (bottomActive) WordBlueLight else Color(0xFF9AA3B4),
            topLeft = Offset(size.width * 0.25f, (bottomMarginY + 3.dp.toPx()).coerceAtMost(sheetBottomY - 4.dp.toPx())),
            size = Size(size.width * 0.5f, 3.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )

        // Right hairline divider
        drawLine(
            color = Color(0xFF17191D),
            start = Offset(size.width - 1f, 0f),
            end = Offset(size.width - 1f, size.height),
            strokeWidth = 1.5f
        )
    }
}
