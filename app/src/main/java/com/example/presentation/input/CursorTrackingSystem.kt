package com.example.presentation.input

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Classifies what caused a cursor/caret state update so the auto-scroll engine
 * can adapt its safe-zone margins (e.g. proactive upward tracking on Backspace deletion).
 */
enum class CursorChangeCause {
    TYPING,
    DELETION,
    NAVIGATION,
    PARAGRAPH_SPLIT,
    PARAGRAPH_MERGE,
    SELECTION,
    VIEWPORT_RESIZE
}

/**
 * Immutable real-time snapshot of the active caret position in both logical
 * document coordinates (line, column, offset) and rendered pixel viewport coordinates.
 */
data class CursorTrackingSnapshot(
    val blockId: String,
    val charOffset: Int,
    val selectionLength: Int,
    val paragraphLineIndex: Int,
    val paragraphLineCount: Int,
    val documentLineNumber: Int,
    val columnNumber: Int,
    val caretRectLocal: Rect,
    val caretLeftInViewportPx: Float,
    val caretTopInViewportPx: Float,
    val caretBottomInViewportPx: Float,
    val caretHeightPx: Float,
    val lastCause: CursorChangeCause,
    val eventEpoch: Long
)

/**
 * Pure, deterministic cursor tracking and auto-scroll math engine.
 * Designed for direct JVM unit testing as well as 60/120fps Compose runtime execution.
 */
object CursorAutoScrollCalculator {

    /**
     * Classifies a text/selection transition to detect deletion events
     * (single-char Backspace, forward Delete, or multi-character selection removal).
     */
    fun classifyEditCause(
        previousText: String,
        newText: String,
        previousSelection: TextRange,
        newSelection: TextRange
    ): CursorChangeCause {
        return when {
            newText.length < previousText.length -> CursorChangeCause.DELETION
            newText != previousText -> CursorChangeCause.TYPING
            !newSelection.collapsed -> CursorChangeCause.SELECTION
            newSelection != previousSelection -> CursorChangeCause.NAVIGATION
            else -> CursorChangeCause.NAVIGATION
        }
    }

    /**
     * Computes the vertical scroll adjustment (in pixels; negative = scroll up, positive = scroll down)
     * needed to keep the active caret inside an ergonomic visible band.
     *
     * On [CursorChangeCause.DELETION] and [CursorChangeCause.PARAGRAPH_MERGE], uses a generous
     * upper lookahead margin so deleting upward with Backspace or clearing selections smoothly
     * reveals preceding context before the caret ever reaches the top edge.
     */
    fun computeVerticalScrollDeltaPx(
        caretTopPx: Float,
        caretBottomPx: Float,
        viewportHeightPx: Float,
        cause: CursorChangeCause,
        minTopMarginPx: Float = 44f,
        minBottomMarginPx: Float = 56f,
        deletionTopLookaheadRatio: Float = 0.24f,
        typingBottomLookaheadRatio: Float = 0.18f
    ): Float {
        if (viewportHeightPx <= 1f) return 0f

        val caretHeight = (caretBottomPx - caretTopPx).coerceAtLeast(16f)
        val effectiveTopMargin = when (cause) {
            CursorChangeCause.DELETION,
            CursorChangeCause.PARAGRAPH_MERGE -> {
                (viewportHeightPx * deletionTopLookaheadRatio)
                    .coerceAtLeast(minTopMarginPx)
                    .coerceAtMost(viewportHeightPx * 0.36f)
            }
            else -> {
                minTopMarginPx.coerceAtMost(viewportHeightPx * 0.22f)
            }
        }

        val effectiveBottomMargin = when (cause) {
            CursorChangeCause.TYPING,
            CursorChangeCause.PARAGRAPH_SPLIT,
            CursorChangeCause.VIEWPORT_RESIZE -> {
                (viewportHeightPx * typingBottomLookaheadRatio)
                    .coerceAtLeast(minBottomMarginPx)
                    .coerceAtMost(viewportHeightPx * 0.36f)
            }
            CursorChangeCause.DELETION,
            CursorChangeCause.PARAGRAPH_MERGE -> {
                (viewportHeightPx * 0.14f)
                    .coerceAtLeast(minBottomMarginPx * 0.85f)
                    .coerceAtMost(viewportHeightPx * 0.28f)
            }
            else -> {
                minBottomMarginPx.coerceAtMost(viewportHeightPx * 0.24f)
            }
        }

        val safeTop = effectiveTopMargin
        val safeBottom = (viewportHeightPx - effectiveBottomMargin).coerceAtLeast(safeTop + caretHeight)

        return when {
            // Caret is above the top comfort band (common when backspacing/deleting upward)
            caretTopPx < safeTop -> {
                // If caret jumped completely off-screen above, center it slightly below the top band
                if (caretBottomPx < 0f) {
                    val targetTop = (viewportHeightPx * 0.30f).coerceAtLeast(safeTop)
                    caretTopPx - targetTop
                } else {
                    caretTopPx - safeTop
                }
            }
            // Caret is below the bottom comfort band (common when typing near IME or deleting off-screen below)
            caretBottomPx > safeBottom -> {
                if (caretTopPx > viewportHeightPx) {
                    val targetBottom = (viewportHeightPx * 0.65f).coerceAtMost(safeBottom)
                    caretBottomPx - targetBottom
                } else {
                    caretBottomPx - safeBottom
                }
            }
            else -> 0f
        }
    }

    /**
     * Computes horizontal scroll adjustment when zoomed in beyond viewport width,
     * keeping the caret horizontally visible both when typing right and deleting left.
     */
    fun computeHorizontalScrollDeltaPx(
        caretLeftPx: Float,
        viewportWidthPx: Float,
        cause: CursorChangeCause,
        horizontalPaddingPx: Float = 48f
    ): Float {
        if (viewportWidthPx <= 1f) return 0f
        val leftSafe = when (cause) {
            CursorChangeCause.DELETION, CursorChangeCause.PARAGRAPH_MERGE ->
                (viewportWidthPx * 0.22f).coerceAtLeast(horizontalPaddingPx).coerceAtMost(viewportWidthPx * 0.35f)
            else -> horizontalPaddingPx.coerceAtMost(viewportWidthPx * 0.25f)
        }
        val rightSafe = (viewportWidthPx - horizontalPaddingPx).coerceAtLeast(leftSafe + 24f)

        return when {
            caretLeftPx < leftSafe -> caretLeftPx - leftSafe
            caretLeftPx > rightSafe -> caretLeftPx - rightSafe
            else -> 0f
        }
    }

    /**
     * Computes a 1-based document-wide visual line number by summing the visual line counts
     * of preceding paragraph blocks before [activeBlockId], plus [paragraphLineIndex] + 1.
     */
    fun computeDocumentLineNumber(
        orderedParagraphIds: List<String>,
        lineCountsByBlockId: Map<String, Int>,
        activeBlockId: String,
        paragraphLineIndex: Int
    ): Int {
        var precedingLines = 0
        for (id in orderedParagraphIds) {
            if (id == activeBlockId) break
            precedingLines += (lineCountsByBlockId[id] ?: 1).coerceAtLeast(1)
        }
        return precedingLines + paragraphLineIndex.coerceAtLeast(0) + 1
    }
}

/**
 * Stateful Compose controller coordinating real-time caret tracking, multi-page LazyListState
 * synchronization, horizontal ScrollState synchronization, and smooth coalesced auto-scroll
 * for typing, Backspace/selection deletion, paragraph merges, and IME resizes.
 */
@Stable
class DocumentCursorScrollController(
    val listState: LazyListState,
    val horizontalScrollState: ScrollState,
    private val scope: CoroutineScope
) {
    var activeCursor by mutableStateOf<CursorTrackingSnapshot?>(null)
        private set

    var isAutoScrolling by mutableStateOf(false)
        private set

    private var viewportCoords: LayoutCoordinates? = null
    private var viewportWidthPx by mutableFloatStateOf(0f)
    private var viewportHeightPx by mutableFloatStateOf(0f)
    private var orderedParagraphIds: List<String> = emptyList()
    private val lineCountsByBlock = HashMap<String, Int>()
    private var pageIndexByBlockId: Map<String, Int> = emptyMap()
    private var scrollJob: Job? = null
    private var epochCounter by mutableLongStateOf(0L)

    fun updateDocumentStructure(
        paragraphIds: List<String>,
        blockToPageIndex: Map<String, Int>
    ) {
        orderedParagraphIds = paragraphIds
        pageIndexByBlockId = blockToPageIndex
        // Prune deleted block entries so line count memory stays bounded
        val validIds = paragraphIds.toHashSet()
        lineCountsByBlock.keys.retainAll(validIds)
    }

    fun registerParagraphLineCount(blockId: String, lineCount: Int) {
        val safeCount = lineCount.coerceAtLeast(1)
        if (lineCountsByBlock[blockId] != safeCount) {
            lineCountsByBlock[blockId] = safeCount
        }
    }

    fun updateViewportCoordinates(coords: LayoutCoordinates) {
        viewportCoords = coords
        val newWidth = coords.size.width.toFloat()
        val newHeight = coords.size.height.toFloat()
        val heightShrankSignificantly = viewportHeightPx > 0f && (viewportHeightPx - newHeight) > 48f
        viewportWidthPx = newWidth
        viewportHeightPx = newHeight

        // When soft keyboard opens (viewport shrinks), re-verify active caret visibility smoothly
        if (heightShrankSignificantly) {
            val snapshot = activeCursor ?: return
            triggerSmoothScrollIfNeeded(
                caretTopPx = snapshot.caretTopInViewportPx,
                caretBottomPx = snapshot.caretBottomInViewportPx,
                caretLeftPx = snapshot.caretLeftInViewportPx,
                cause = CursorChangeCause.VIEWPORT_RESIZE
            )
        }
    }

    /**
     * Ensures the page containing [blockId] is scrolled into the LazyColumn viewport when
     * navigation or deletion/merge moves focus to a paragraph on another page.
     */
    fun ensureBlockPageVisible(blockId: String) {
        val targetPageIndex = pageIndexByBlockId[blockId] ?: return
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val isPageAlreadyVisible = visibleItems.any { it.index == targetPageIndex }
        if (!isPageAlreadyVisible) {
            scrollJob?.cancel()
            scrollJob = scope.launch {
                isAutoScrolling = true
                try {
                    listState.animateScrollToItem(index = targetPageIndex)
                } finally {
                    isAutoScrolling = false
                }
            }
        }
    }

    /**
     * Reports the latest caret layout & viewport position from the active [BasicTextField].
     * Computes exact pixel coordinates, visual line/column, and invokes smooth auto-scroll
     * whenever the caret leaves the ergonomic safe zone.
     */
    fun onCaretMeasured(
        blockId: String,
        selection: TextRange,
        textLength: Int,
        textLayoutResult: TextLayoutResult,
        textFieldCoords: LayoutCoordinates?,
        cause: CursorChangeCause,
        autoScroll: Boolean
    ) {
        val clampedOffset = selection.end.coerceIn(0, textLength)
        val lineCount = textLayoutResult.lineCount.coerceAtLeast(1)
        lineCountsByBlock[blockId] = lineCount

        val safeOffsetForLayout = clampedOffset.coerceIn(0, textLayoutResult.layoutInput.text.length)
        val caretRect = textLayoutResult.getCursorRect(safeOffsetForLayout)
        val lineIndex = textLayoutResult.getLineForOffset(safeOffsetForLayout).coerceIn(0, lineCount - 1)
        val lineStart = textLayoutResult.getLineStart(lineIndex)
        val columnNumber = (safeOffsetForLayout - lineStart).coerceAtLeast(0) + 1
        val documentLineNumber = CursorAutoScrollCalculator.computeDocumentLineNumber(
            orderedParagraphIds = orderedParagraphIds,
            lineCountsByBlockId = lineCountsByBlock,
            activeBlockId = blockId,
            paragraphLineIndex = lineIndex
        )

        val vpCoords = viewportCoords
        val caretInViewport: Offset? = if (
            vpCoords != null && vpCoords.isAttached &&
            textFieldCoords != null && textFieldCoords.isAttached
        ) {
            runCatching {
                vpCoords.localPositionOf(textFieldCoords, Offset(caretRect.left, caretRect.top))
            }.getOrNull()
        } else {
            null
        }

        val caretHeight = caretRect.height.coerceAtLeast(18f)
        val caretLeftPx = caretInViewport?.x ?: caretRect.left
        val caretTopPx = caretInViewport?.y ?: caretRect.top
        val caretBottomPx = caretTopPx + caretHeight

        epochCounter += 1L
        val snapshot = CursorTrackingSnapshot(
            blockId = blockId,
            charOffset = safeOffsetForLayout,
            selectionLength = abs(selection.end - selection.start),
            paragraphLineIndex = lineIndex,
            paragraphLineCount = lineCount,
            documentLineNumber = documentLineNumber,
            columnNumber = columnNumber,
            caretRectLocal = caretRect,
            caretLeftInViewportPx = caretLeftPx,
            caretTopInViewportPx = caretTopPx,
            caretBottomInViewportPx = caretBottomPx,
            caretHeightPx = caretHeight,
            lastCause = cause,
            eventEpoch = epochCounter
        )
        activeCursor = snapshot

        if (autoScroll && caretInViewport != null) {
            triggerSmoothScrollIfNeeded(
                caretTopPx = caretTopPx,
                caretBottomPx = caretBottomPx,
                caretLeftPx = caretLeftPx,
                cause = cause
            )
        }
    }

    /**
     * Smoothly scrolls the viewport right back to the last tracked active caret
     * (e.g. when the user taps "Lín X, Col Y" in the status bar after browsing elsewhere).
     */
    fun scrollToActiveCursor() {
        val snapshot = activeCursor ?: return
        val targetPageIndex = pageIndexByBlockId[snapshot.blockId]
        val isTargetPageVisible = targetPageIndex != null &&
            listState.layoutInfo.visibleItemsInfo.any { it.index == targetPageIndex }

        if (targetPageIndex != null && !isTargetPageVisible) {
            ensureBlockPageVisible(snapshot.blockId)
            return
        }

        val targetTop = (viewportHeightPx * 0.35f).coerceAtLeast(48f)
        val deltaY = snapshot.caretTopInViewportPx - targetTop
        if (abs(deltaY) < 4f) return

        scrollJob?.cancel()
        scrollJob = scope.launch {
            isAutoScrolling = true
            try {
                listState.animateScrollBy(
                    value = deltaY,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                )
            } finally {
                isAutoScrolling = false
            }
        }
    }

    private fun triggerSmoothScrollIfNeeded(
        caretTopPx: Float,
        caretBottomPx: Float,
        caretLeftPx: Float,
        cause: CursorChangeCause
    ) {
        if (viewportHeightPx <= 1f) return

        val deltaY = CursorAutoScrollCalculator.computeVerticalScrollDeltaPx(
            caretTopPx = caretTopPx,
            caretBottomPx = caretBottomPx,
            viewportHeightPx = viewportHeightPx,
            cause = cause
        )
        val deltaX = if (horizontalScrollState.maxValue > 0) {
            CursorAutoScrollCalculator.computeHorizontalScrollDeltaPx(
                caretLeftPx = caretLeftPx,
                viewportWidthPx = viewportWidthPx,
                cause = cause
            )
        } else {
            0f
        }

        val needsVertical = abs(deltaY) >= 4f && (
            (deltaY < 0f && listState.canScrollBackward) ||
                (deltaY > 0f && listState.canScrollForward)
            )
        val needsHorizontal = abs(deltaX) >= 6f

        if (!needsVertical && !needsHorizontal) return

        // Use snappy duration on continuous typing/deletion so rapid Backspace never lags
        val durationMs = when (cause) {
            CursorChangeCause.DELETION, CursorChangeCause.PARAGRAPH_MERGE -> 135
            CursorChangeCause.TYPING, CursorChangeCause.PARAGRAPH_SPLIT -> 125
            else -> 185
        }

        scrollJob?.cancel()
        scrollJob = scope.launch {
            isAutoScrolling = true
            try {
                if (needsVertical) {
                    listState.animateScrollBy(
                        value = deltaY,
                        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
                    )
                }
                if (needsHorizontal) {
                    val targetX = (horizontalScrollState.value + deltaX.roundToInt())
                        .coerceIn(0, horizontalScrollState.maxValue)
                    horizontalScrollState.animateScrollTo(
                        value = targetX,
                        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
                    )
                }
            } finally {
                isAutoScrolling = false
            }
        }
    }
}

@Composable
fun rememberDocumentCursorScrollController(
    listState: LazyListState,
    horizontalScrollState: ScrollState
): DocumentCursorScrollController {
    val scope = rememberCoroutineScope()
    return remember(listState, horizontalScrollState, scope) {
        DocumentCursorScrollController(
            listState = listState,
            horizontalScrollState = horizontalScrollState,
            scope = scope
        )
    }
}
