package com.example.domain.engine

import com.example.domain.model.ImageBlock
import com.example.domain.model.ImageWrapMode
import kotlin.math.abs

enum class ImageResizeHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    RIGHT,
    TOP,
    BOTTOM
}

data class ImageGeometryUpdate(
    val widthDp: Float,
    val heightDp: Float,
    val offsetXFraction: Float,
    val offsetYDp: Float
)

data class ParagraphWrapInsets(
    val leftInsetDp: Float = 0f,
    val rightInsetDp: Float = 0f
)

/**
 * Pure geometry engine for interactive 8-handle image resizing (locked or free aspect ratio),
 * pinch-to-scale gestures, floating drag clamping, and Square/Tight text wrapping exclusion zones.
 */
object ImageLayoutEngine {

    const val MIN_WIDTH_DP = 52f
    const val MIN_HEIGHT_DP = 44f
    const val MAX_HEIGHT_DP = 540f

    fun computeResizedGeometry(
        image: ImageBlock,
        handle: ImageResizeHandle,
        deltaXDp: Float,
        deltaYDp: Float,
        maxContentWidthDp: Float,
        maxContentHeightDp: Float = MAX_HEIGHT_DP
    ): ImageGeometryUpdate {
        val maxW = maxContentWidthDp.coerceAtLeast(MIN_WIDTH_DP + 20f)
        val maxH = maxContentHeightDp.coerceAtLeast(MIN_HEIGHT_DP + 20f)
        val aspect = if (image.heightDp > 1f) image.naturalAspectRatio else 1.333f

        var rawW = image.widthDp
        var rawH = image.heightDp
        var anchoredLeftShift = false
        var anchoredTopShift = false

        when (handle) {
            ImageResizeHandle.RIGHT -> rawW += deltaXDp
            ImageResizeHandle.LEFT -> {
                rawW -= deltaXDp
                anchoredLeftShift = true
            }
            ImageResizeHandle.BOTTOM -> rawH += deltaYDp
            ImageResizeHandle.TOP -> {
                rawH -= deltaYDp
                anchoredTopShift = true
            }
            ImageResizeHandle.BOTTOM_RIGHT -> {
                rawW += deltaXDp
                rawH += deltaYDp
            }
            ImageResizeHandle.BOTTOM_LEFT -> {
                rawW -= deltaXDp
                rawH += deltaYDp
                anchoredLeftShift = true
            }
            ImageResizeHandle.TOP_RIGHT -> {
                rawW += deltaXDp
                rawH -= deltaYDp
                anchoredTopShift = true
            }
            ImageResizeHandle.TOP_LEFT -> {
                rawW -= deltaXDp
                rawH -= deltaYDp
                anchoredLeftShift = true
                anchoredTopShift = true
            }
        }

        val finalW: Float
        val finalH: Float
        if (image.lockAspectRatio) {
            val isVerticalOnly = handle == ImageResizeHandle.TOP || handle == ImageResizeHandle.BOTTOM
            val isHorizontalOnly = handle == ImageResizeHandle.LEFT || handle == ImageResizeHandle.RIGHT
            if (isVerticalOnly) {
                val clampedH = rawH.coerceIn(MIN_HEIGHT_DP, maxH)
                val wFromH = (clampedH * aspect).coerceIn(MIN_WIDTH_DP, maxW)
                finalW = wFromH
                finalH = (wFromH / aspect).coerceIn(MIN_HEIGHT_DP, maxH)
            } else if (isHorizontalOnly) {
                val clampedW = rawW.coerceIn(MIN_WIDTH_DP, maxW)
                val hFromW = (clampedW / aspect).coerceIn(MIN_HEIGHT_DP, maxH)
                finalH = hFromW
                finalW = (hFromW * aspect).coerceIn(MIN_WIDTH_DP, maxW)
            } else {
                // Corner drag: follow whichever axis has the stronger proportional change
                val dwRatio = abs(rawW - image.widthDp) / image.widthDp.coerceAtLeast(1f)
                val dhRatio = abs(rawH - image.heightDp) / image.heightDp.coerceAtLeast(1f)
                if (dwRatio >= dhRatio) {
                    val clampedW = rawW.coerceIn(MIN_WIDTH_DP, maxW)
                    val hFromW = (clampedW / aspect).coerceIn(MIN_HEIGHT_DP, maxH)
                    finalH = hFromW
                    finalW = (hFromW * aspect).coerceIn(MIN_WIDTH_DP, maxW)
                } else {
                    val clampedH = rawH.coerceIn(MIN_HEIGHT_DP, maxH)
                    val wFromH = (clampedH * aspect).coerceIn(MIN_WIDTH_DP, maxW)
                    finalW = wFromH
                    finalH = (wFromH / aspect).coerceIn(MIN_HEIGHT_DP, maxH)
                }
            }
        } else {
            finalW = rawW.coerceIn(MIN_WIDTH_DP, maxW)
            finalH = rawH.coerceIn(MIN_HEIGHT_DP, maxH)
        }

        // Preserve opposite corner/edge anchor when dragging left/top handles on floating images
        var nextOffsetXFraction = image.offsetXFraction
        var nextOffsetYDp = image.offsetYDp
        if (image.wrapMode.isFloating) {
            val oldSlack = (maxW - image.widthDp).coerceAtLeast(1f)
            val oldLeftDp = image.offsetXFraction * oldSlack
            val newSlack = (maxW - finalW).coerceAtLeast(1f)
            val newLeftDp = if (anchoredLeftShift) {
                (oldLeftDp + (image.widthDp - finalW)).coerceIn(0f, newSlack)
            } else {
                oldLeftDp.coerceIn(0f, newSlack)
            }
            nextOffsetXFraction = (newLeftDp / newSlack).coerceIn(0f, 1f)
            if (anchoredTopShift) {
                nextOffsetYDp = (image.offsetYDp + (image.heightDp - finalH)).coerceAtLeast(0f)
            }
        }

        return ImageGeometryUpdate(
            widthDp = finalW,
            heightDp = finalH,
            offsetXFraction = nextOffsetXFraction,
            offsetYDp = nextOffsetYDp
        )
    }

    fun computePinchedGeometry(
        image: ImageBlock,
        scaleFactor: Float,
        maxContentWidthDp: Float,
        maxContentHeightDp: Float = MAX_HEIGHT_DP
    ): ImageGeometryUpdate {
        val clampedScale = scaleFactor.coerceIn(0.35f, 3.0f)
        val maxW = maxContentWidthDp.coerceAtLeast(MIN_WIDTH_DP + 20f)
        val maxH = maxContentHeightDp.coerceAtLeast(MIN_HEIGHT_DP + 20f)
        val aspect = if (image.lockAspectRatio) image.naturalAspectRatio else (image.widthDp / image.heightDp.coerceAtLeast(1f))

        val targetW = (image.widthDp * clampedScale).coerceIn(MIN_WIDTH_DP, maxW)
        val targetH = (targetW / aspect).coerceIn(MIN_HEIGHT_DP, maxH)
        val adjustedW = (targetH * aspect).coerceIn(MIN_WIDTH_DP, maxW)

        return ImageGeometryUpdate(
            widthDp = adjustedW,
            heightDp = targetH,
            offsetXFraction = image.offsetXFraction.coerceIn(0f, 1f),
            offsetYDp = image.offsetYDp.coerceAtLeast(0f)
        )
    }

    fun computeDraggedOffset(
        image: ImageBlock,
        deltaXDp: Float,
        deltaYDp: Float,
        maxContentWidthDp: Float,
        maxContentHeightDp: Float
    ): Pair<Float, Float> {
        val slackX = (maxContentWidthDp - image.widthDp).coerceAtLeast(1f)
        val currentX = image.offsetXFraction * slackX
        val nextX = (currentX + deltaXDp).coerceIn(0f, slackX)
        val nextFraction = (nextX / slackX).coerceIn(0f, 1f)
        val maxY = (maxContentHeightDp - image.heightDp).coerceAtLeast(0f)
        val nextY = (image.offsetYDp + deltaYDp).coerceIn(0f, maxY)
        return nextFraction to nextY
    }

    /**
     * Computes horizontal text wrapping insets (left/right exclusion margins) for a paragraph
     * whose vertical band [paragraphTopDp, paragraphBottomDp] overlaps one or more
     * [ImageWrapMode.SQUARE] or [ImageWrapMode.TIGHT] images on the same page.
     *
     * - SQUARE: full rectangular image width + full [ImageBlock.wrapMarginDp]
     * - TIGHT: contour-hugging width (tighter margin + tapered top/bottom silhouette clearance)
     * - IN_FRONT / BEHIND / IN_LINE: zero text displacement
     */
    fun computeParagraphWrapInsets(
        paragraphTopDp: Float,
        paragraphBottomDp: Float,
        floatingImages: List<ImageBlock>,
        printableWidthDp: Float
    ): ParagraphWrapInsets {
        if (floatingImages.isEmpty() || printableWidthDp <= 60f) return ParagraphWrapInsets()

        var leftInset = 0f
        var rightInset = 0f
        val paraMidY = (paragraphTopDp + paragraphBottomDp) / 2f

        for (img in floatingImages) {
            if (!img.wrapMode.wrapsAdjacentText) continue

            val margin = when (img.wrapMode) {
                ImageWrapMode.SQUARE -> img.wrapMarginDp.coerceIn(4f, 32f)
                ImageWrapMode.TIGHT -> (img.wrapMarginDp * 0.45f).coerceIn(2f, 14f)
                else -> 0f
            }

            val imgTop = img.offsetYDp - margin
            val imgBottom = img.offsetYDp + img.heightDp + margin
            val overlapsVertically = paragraphBottomDp > imgTop && paragraphTopDp < imgBottom
            if (!overlapsVertically) continue

            val slackX = (printableWidthDp - img.widthDp).coerceAtLeast(0f)
            val imgLeft = img.offsetXFraction * slackX
            val imgRight = imgLeft + img.widthDp
            val imgCenterX = (imgLeft + imgRight) / 2f

            // Tight wrap tapers smoothly near top/bottom edges to hug rounded/irregular silhouettes
            val contourFactor = if (img.wrapMode == ImageWrapMode.TIGHT) {
                val imgMidY = img.offsetYDp + img.heightDp / 2f
                val normalizedDist = (abs(paraMidY - imgMidY) / (img.heightDp / 2f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                // Elliptical contour hug: 1.0 at middle, tapering gently to 0.78 at top/bottom silhouette
                1.0f - (normalizedDist * normalizedDist * 0.22f)
            } else {
                1.0f
            }

            val maxAllowedInset = (printableWidthDp * 0.62f).coerceAtLeast(40f)
            if (imgCenterX <= printableWidthDp * 0.5f) {
                val exclusion = ((imgLeft + img.widthDp * contourFactor) + margin).coerceAtMost(maxAllowedInset)
                leftInset = maxOf(leftInset, exclusion)
            } else {
                val rightSpan = ((printableWidthDp - imgRight) + img.widthDp * contourFactor) + margin
                val exclusion = rightSpan.coerceAtMost(maxAllowedInset)
                rightInset = maxOf(rightInset, exclusion)
            }
        }

        // Guarantee minimum readable text lane even if images occupy both edges
        val maxTotalInset = (printableWidthDp - 80f).coerceAtLeast(0f)
        if (leftInset + rightInset > maxTotalInset && (leftInset + rightInset) > 0f) {
            val scale = maxTotalInset / (leftInset + rightInset)
            leftInset *= scale
            rightInset *= scale
        }

        return ParagraphWrapInsets(leftInsetDp = leftInset, rightInsetDp = rightInset)
    }
}
