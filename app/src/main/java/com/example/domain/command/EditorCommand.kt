package com.example.domain.command

import kotlin.math.abs

/**
 * Origin of a dispatched command — used for telemetry/visual gesture feedback pills
 * while keeping business execution 100% identical across keyboard, touch, context menu, and Ribbon.
 */
enum class CommandSource {
    KEYBOARD_SHORTCUT,
    TOUCH_GESTURE,
    CONTEXT_MENU,
    RIBBON_TOOLBAR
}

/**
 * Unified Command Pattern hierarchy isolating all document and editor operations from UI widgets.
 * Hardware keyboard shortcuts, multi-touch gestures, the floating contextual menu, and Ribbon
 * buttons all dispatch instances of [EditorCommand] through [EditorCommandDispatcher].
 */
sealed interface EditorCommand {
    // --- Text Formatting ---
    data object ToggleBold : EditorCommand
    data object ToggleItalic : EditorCommand
    data object ToggleUnderline : EditorCommand
    data object ToggleStrikethrough : EditorCommand
    data object ClearFormatting : EditorCommand
    data class StepFontSize(val deltaPt: Float) : EditorCommand
    data class ApplyHighlight(val colorArgb: Long?) : EditorCommand

    // --- History ---
    data object Undo : EditorCommand
    data object Redo : EditorCommand

    // --- Editing, Clipboard & Search ---
    data object SaveDocument : EditorCommand
    data object OpenFind : EditorCommand
    data object OpenReplace : EditorCommand
    data object SelectAll : EditorCommand
    data object CopySelection : EditorCommand
    data object CutSelection : EditorCommand
    data class PasteText(val text: String) : EditorCommand

    // --- Navigation & Precision Selection ---
    data object MoveToLineStart : EditorCommand
    data object MoveToLineEnd : EditorCommand
    data object MoveToDocumentStart : EditorCommand
    data object MoveToDocumentEnd : EditorCommand
    data object JumpWordLeft : EditorCommand
    data object JumpWordRight : EditorCommand
    data class SelectWordAtOffset(val blockId: String, val offset: Int) : EditorCommand
    data class SelectParagraph(val blockId: String) : EditorCommand

    // --- View & Zoom ---
    data class StepZoom(val deltaPercent: Int) : EditorCommand
    data class SetZoom(val percent: Int) : EditorCommand
    data object ToggleFocusMode : EditorCommand
    data object ToggleReadingMode : EditorCommand
    data object ToggleDarkMode : EditorCommand
    data object ToggleVoiceDictation : EditorCommand
    data object ShowShortcutsHelp : EditorCommand
}

/**
 * Decoupled dispatcher interface consumed by KeyboardShortcutSystem, TouchGestureSystem,
 * and contextual toolbars without depending directly on ViewModel internals.
 */
fun interface EditorCommandDispatcher {
    fun dispatch(command: EditorCommand, source: CommandSource)
}

/**
 * Pure domain text navigation and boundary calculator used by keyboard navigation
 * (Home/End, word jumps) and rapid touch selection (double-tap word, triple-tap paragraph).
 */
object TextNavigationEngine {

    private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == '\'' || c == 'á' ||
        c == 'é' || c == 'í' || c == 'ó' || c == 'ú' || c == 'ñ' || c == 'ü' ||
        c == 'Á' || c == 'É' || c == 'Í' || c == 'Ó' || c == 'Ú' || c == 'Ñ' || c == 'Ü'

    /**
     * Finds the [start, end) range of the word surrounding [offset] for fast Double-Tap selection.
     * Falls back to selecting adjacent punctuation or returning a clamped collapsed range if empty.
     */
    fun findWordRange(text: String, offset: Int): IntRange {
        if (text.isEmpty()) return 0..0
        val clamped = offset.coerceIn(0, text.length)
        var probe = if (clamped == text.length) (clamped - 1).coerceAtLeast(0) else clamped

        // If tapped on whitespace, try peeking one character to the left first
        if (!isWordChar(text[probe]) && probe > 0 && isWordChar(text[probe - 1])) {
            probe -= 1
        }
        if (!isWordChar(text[probe])) {
            // Select contiguous non-word token (or single char if punctuation)
            val end = (probe + 1).coerceAtMost(text.length)
            return probe..end
        }

        var start = probe
        while (start > 0 && isWordChar(text[start - 1])) {
            start--
        }
        var end = probe + 1
        while (end < text.length && isWordChar(text[end])) {
            end++
        }
        return start..end
    }

    /**
     * Computes the caret offset for jumping one word to the left (Ctrl/Alt + Left Arrow).
     */
    fun findPreviousWordOffset(text: String, currentOffset: Int): Int {
        if (text.isEmpty()) return 0
        var i = currentOffset.coerceIn(0, text.length)
        if (i == 0) return 0
        // Skip trailing whitespace / punctuation before the previous word
        while (i > 0 && !isWordChar(text[i - 1])) {
            i--
        }
        // Skip characters of that word
        while (i > 0 && isWordChar(text[i - 1])) {
            i--
        }
        return i
    }

    /**
     * Computes the caret offset for jumping one word to the right (Ctrl/Alt + Right Arrow).
     */
    fun findNextWordOffset(text: String, currentOffset: Int): Int {
        if (text.isEmpty()) return 0
        var i = currentOffset.coerceIn(0, text.length)
        if (i >= text.length) return text.length
        // Skip current word characters
        while (i < text.length && isWordChar(text[i])) {
            i++
        }
        // Skip spaces / separators until the start of the next word
        while (i < text.length && !isWordChar(text[i])) {
            i++
        }
        return i
    }

    /**
     * Returns the start offset of the visual/logical line containing [offset].
     */
    fun findLineStart(text: String, offset: Int): Int {
        if (text.isEmpty()) return 0
        val clamped = offset.coerceIn(0, text.length)
        if (clamped == 0) return 0
        val prevNewline = text.lastIndexOf('\n', startIndex = (clamped - 1).coerceAtLeast(0))
        return if (prevNewline >= 0) prevNewline + 1 else 0
    }

    /**
     * Returns the end offset of the visual/logical line containing [offset].
     */
    fun findLineEnd(text: String, offset: Int): Int {
        if (text.isEmpty()) return 0
        val clamped = offset.coerceIn(0, text.length)
        val nextNewline = text.indexOf('\n', startIndex = clamped)
        return if (nextNewline >= 0) nextNewline else text.length
    }
}

/**
 * Pure classifier separating multi-touch Pinch-to-Zoom from Two-Finger Horizontal Swipe (Undo/Redo)
 * so both gestures feel crisp and never conflict during fast writing.
 */
enum class TwoFingerGestureDecision {
    UNDECIDED,
    PINCH_ZOOM,
    SWIPE_UNDO,
    SWIPE_REDO
}

object TwoFingerGestureClassifier {
    /**
     * Evaluates accumulated two-finger deltas since gesture start:
     * - [cumulativeScale]: product of frame-to-frame pinch zoom factors (1.0f = neutral)
     * - [cumulativeDxPx]: horizontal centroid travel in pixels (negative = left, positive = right)
     * - [cumulativeDyPx]: vertical centroid travel in pixels
     * - [swipeThresholdPx]: minimum horizontal travel required to commit an Undo/Redo swipe
     */
    fun classify(
        cumulativeScale: Float,
        cumulativeDxPx: Float,
        cumulativeDyPx: Float,
        swipeThresholdPx: Float,
        pinchScaleThreshold: Float = 0.09f
    ): TwoFingerGestureDecision {
        if (abs(cumulativeScale - 1f) >= pinchScaleThreshold) {
            return TwoFingerGestureDecision.PINCH_ZOOM
        }
        if (abs(cumulativeDxPx) >= swipeThresholdPx && abs(cumulativeDxPx) > abs(cumulativeDyPx) * 1.45f) {
            return if (cumulativeDxPx < 0f) {
                TwoFingerGestureDecision.SWIPE_UNDO
            } else {
                TwoFingerGestureDecision.SWIPE_REDO
            }
        }
        return TwoFingerGestureDecision.UNDECIDED
    }
}
