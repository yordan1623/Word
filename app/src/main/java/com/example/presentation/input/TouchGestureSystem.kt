package com.example.presentation.input

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.command.CommandSource
import com.example.domain.command.EditorCommand
import com.example.domain.command.EditorCommandDispatcher
import com.example.domain.command.TwoFingerGestureClassifier
import com.example.domain.command.TwoFingerGestureDecision
import com.example.domain.model.TextStyleFormat
import com.example.ui.theme.LocalWordPalette
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Multi-touch gesture container wrapping the document viewport without interfering with
 * single-finger scrolling or text selection:
 * - Pinch-to-Zoom (2 fingers): smoothly updates page zoom with quantized dispatches to avoid recomposition churn.
 * - Two-Finger Horizontal Swipe:
 *     - Swipe Left  -> [EditorCommand.Undo]
 *     - Swipe Right -> [EditorCommand.Redo]
 */
@Composable
fun EditorGestureContainer(
    currentZoomPercent: Int,
    dispatcher: EditorCommandDispatcher,
    onGestureFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val latestZoom by rememberUpdatedState(currentZoomPercent)
    val latestDispatcher by rememberUpdatedState(dispatcher)
    val latestFeedback by rememberUpdatedState(onGestureFeedback)
    val haptics = LocalHapticFeedback.current
    val swipeThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }

    Box(
        modifier = modifier.pointerInput(swipeThresholdPx) {
            awaitEachGesture {
                var decision = TwoFingerGestureDecision.UNDECIDED
                var cumulativeScale = 1f
                var initialZoomAtPinchStart = latestZoom
                var lastDispatchedZoom = latestZoom
                var startCentroid: Offset? = null
                var hasTriggeredSwipe = false

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressedChanges = event.changes.filter { it.pressed }

                    if (pressedChanges.isEmpty()) {
                        break
                    }

                    if (pressedChanges.size >= 2) {
                        val centroid = event.calculateCentroid(useCurrent = true)
                        if (startCentroid == null) {
                            startCentroid = centroid
                            initialZoomAtPinchStart = latestZoom
                            lastDispatchedZoom = latestZoom
                        }

                        val frameZoom = event.calculateZoom()
                        if (frameZoom.isFinite() && frameZoom > 0f) {
                            cumulativeScale *= frameZoom
                        }
                        val dx = centroid.x - startCentroid.x
                        val dy = centroid.y - startCentroid.y

                        if (decision == TwoFingerGestureDecision.UNDECIDED) {
                            decision = TwoFingerGestureClassifier.classify(
                                cumulativeScale = cumulativeScale,
                                cumulativeDxPx = dx,
                                cumulativeDyPx = dy,
                                swipeThresholdPx = swipeThresholdPx
                            )
                        }

                        when (decision) {
                            TwoFingerGestureDecision.PINCH_ZOOM -> {
                                // Consume two-finger events so LazyColumn does not jitter during pinch
                                pressedChanges.forEach { it.consume() }
                                val targetZoom = (initialZoomAtPinchStart * cumulativeScale)
                                    .roundToInt()
                                    .coerceIn(60, 200)
                                if (abs(targetZoom - lastDispatchedZoom) >= 2) {
                                    lastDispatchedZoom = targetZoom
                                    latestDispatcher.dispatch(
                                        EditorCommand.SetZoom(targetZoom),
                                        CommandSource.TOUCH_GESTURE
                                    )
                                    latestFeedback("Zoom $targetZoom%")
                                }
                            }

                            TwoFingerGestureDecision.SWIPE_UNDO -> {
                                pressedChanges.forEach { it.consume() }
                                if (!hasTriggeredSwipe) {
                                    hasTriggeredSwipe = true
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    latestDispatcher.dispatch(
                                        EditorCommand.Undo,
                                        CommandSource.TOUCH_GESTURE
                                    )
                                    latestFeedback("↶ Deshacer (2 dedos)")
                                }
                            }

                            TwoFingerGestureDecision.SWIPE_REDO -> {
                                pressedChanges.forEach { it.consume() }
                                if (!hasTriggeredSwipe) {
                                    hasTriggeredSwipe = true
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    latestDispatcher.dispatch(
                                        EditorCommand.Redo,
                                        CommandSource.TOUCH_GESTURE
                                    )
                                    latestFeedback("↷ Rehacer (2 dedos)")
                                }
                            }

                            TwoFingerGestureDecision.UNDECIDED -> Unit
                        }
                    } else if (startCentroid != null && pressedChanges.size < 2) {
                        // Fingers lifted from two-finger gesture; wait until all pointers lift
                        if (decision != TwoFingerGestureDecision.UNDECIDED) {
                            pressedChanges.forEach { it.consume() }
                        }
                    }
                }
            }
        }
    ) {
        content()
    }
}

/**
 * Non-blocking single-finger rapid gesture observer attached to each paragraph container:
 * - Double Tap  -> Rapid word selection at tapped position + optional floating action bar
 * - Triple Tap  -> Rapid full-paragraph selection + floating action bar
 * - Long Press  -> Opens the Floating Contextual Action Menu (Copy, Cut, Paste, Quick Format)
 *
 * Uses [PointerEventPass.Initial] without consuming normal single taps or scroll drags so
 * BasicTextField caret placement and LazyColumn 60/120fps scrolling remain completely fluid.
 */
fun Modifier.paragraphQuickGestures(
    blockId: String,
    onDoubleTap: (Offset) -> Unit,
    onTripleTap: () -> Unit,
    onLongPress: (Offset) -> Unit
): Modifier = composed {
    val latestDoubleTap by rememberUpdatedState(onDoubleTap)
    val latestTripleTap by rememberUpdatedState(onTripleTap)
    val latestLongPress by rememberUpdatedState(onLongPress)
    val haptics = LocalHapticFeedback.current
    val touchSlopPx = with(LocalDensity.current) { 20.dp.toPx() }

    pointerInput(blockId, touchSlopPx) {
        var lastTapTimeMs = 0L
        var lastTapPos = Offset.Zero
        var consecutiveTapCount = 0

        awaitEachGesture {
            val downEvent = awaitPointerEvent(PointerEventPass.Initial)
            val activePointers = downEvent.changes.filter { it.pressed }
            if (activePointers.size != 1) {
                consecutiveTapCount = 0
                return@awaitEachGesture
            }
            val downChange = activePointers.first()
            val downPos = downChange.position
            val downTimeMs = System.currentTimeMillis()
            var movedBeyondSlop = false
            var lifted = false

            // Wait up to 480ms for finger release or movement beyond touchSlop (long-press window)
            val longPressWindowResult = withTimeoutOrNull(480L) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } > 1) {
                        movedBeyondSlop = true
                        break
                    }
                    val tracked = event.changes.firstOrNull { it.id == downChange.id } ?: break
                    if ((tracked.position - downPos).getDistance() > touchSlopPx) {
                        movedBeyondSlop = true
                        break
                    }
                    if (!tracked.pressed) {
                        lifted = true
                        break
                    }
                }
            }

            // Timeout elapsed while pointer remained still and pressed -> Long Press!
            if (longPressWindowResult == null && !movedBeyondSlop && !lifted) {
                consecutiveTapCount = 0
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                latestLongPress(downPos)
                // Drain remaining events until finger lifts
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.changes.none { it.pressed }) break
                }
                return@awaitEachGesture
            }

            // Clean tap detected
            if (lifted && !movedBeyondSlop) {
                val now = System.currentTimeMillis()
                val isCloseInTime = (now - lastTapTimeMs) <= 340L
                val isCloseInSpace = (downPos - lastTapPos).getDistance() <= (touchSlopPx * 2.5f)
                consecutiveTapCount = if (isCloseInTime && isCloseInSpace) {
                    consecutiveTapCount + 1
                } else {
                    1
                }
                lastTapTimeMs = now
                lastTapPos = downPos

                when (consecutiveTapCount) {
                    2 -> {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestDoubleTap(downPos)
                    }
                    3 -> {
                        consecutiveTapCount = 0
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        latestTripleTap()
                    }
                }
            } else if (movedBeyondSlop) {
                consecutiveTapCount = 0
            }
        }
    }
}

/**
 * Floating Contextual Action Menu opened by Long Press, Double Tap, or Triple Tap.
 * Every button dispatches through [EditorCommandDispatcher] so it executes the exact same
 * domain logic as physical keyboard shortcuts and Ribbon controls.
 */
@Composable
fun FloatingContextActionMenu(
    visible: Boolean,
    selectedText: String,
    activeFormat: TextStyleFormat,
    dispatcher: EditorCommandDispatcher,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val clipboard = LocalClipboardManager.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.94f),
        modifier = modifier
    ) {
        Surface(
            color = palette.ribbonSurfaceElevated,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, palette.ribbonBorder),
            shadowElevation = 10.dp,
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("floating_context_menu")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Row 1: Clipboard & Selection (Copiar | Cortar | Pegar | Todo | Cerrar)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ContextActionChip(
                        icon = Icons.Filled.ContentCopy,
                        label = "Copiar",
                        testTag = "ctx_copy",
                        onClick = {
                            if (selectedText.isNotEmpty()) {
                                clipboard.setText(AnnotatedString(selectedText))
                            }
                            dispatcher.dispatch(EditorCommand.CopySelection, CommandSource.CONTEXT_MENU)
                            onFeedback("Texto copiado")
                            onDismiss()
                        }
                    )
                    ContextActionChip(
                        icon = Icons.Filled.ContentCut,
                        label = "Cortar",
                        testTag = "ctx_cut",
                        onClick = {
                            if (selectedText.isNotEmpty()) {
                                clipboard.setText(AnnotatedString(selectedText))
                            }
                            dispatcher.dispatch(EditorCommand.CutSelection, CommandSource.CONTEXT_MENU)
                            onFeedback("Texto cortado")
                            onDismiss()
                        }
                    )
                    ContextActionChip(
                        icon = Icons.Filled.ContentPaste,
                        label = "Pegar",
                        testTag = "ctx_paste",
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotEmpty()) {
                                dispatcher.dispatch(EditorCommand.PasteText(clip), CommandSource.CONTEXT_MENU)
                                onFeedback("Texto pegado")
                            } else {
                                onFeedback("Portapapeles vacío")
                            }
                            onDismiss()
                        }
                    )
                    ContextActionChip(
                        icon = Icons.Filled.SelectAll,
                        label = "Todo",
                        testTag = "ctx_select_all",
                        onClick = {
                            dispatcher.dispatch(EditorCommand.SelectAll, CommandSource.CONTEXT_MENU)
                            onFeedback("Párrafo seleccionado")
                        }
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("ctx_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = palette.ribbonIconMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = palette.ribbonBorder)

                // Row 2: Rapid Rich Formatting (B | I | U | S | Highlight | Clear)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ContextFormatToggle(
                        icon = Icons.Filled.FormatBold,
                        contentDescription = stringResource(R.string.cd_bold),
                        active = activeFormat.isBold,
                        testTag = "ctx_bold",
                        onClick = {
                            dispatcher.dispatch(EditorCommand.ToggleBold, CommandSource.CONTEXT_MENU)
                            onFeedback("Negrita")
                        }
                    )
                    ContextFormatToggle(
                        icon = Icons.Filled.FormatItalic,
                        contentDescription = stringResource(R.string.cd_italic),
                        active = activeFormat.isItalic,
                        testTag = "ctx_italic",
                        onClick = {
                            dispatcher.dispatch(EditorCommand.ToggleItalic, CommandSource.CONTEXT_MENU)
                            onFeedback("Cursiva")
                        }
                    )
                    ContextFormatToggle(
                        icon = Icons.Filled.FormatUnderlined,
                        contentDescription = stringResource(R.string.cd_underline),
                        active = activeFormat.isUnderline,
                        testTag = "ctx_underline",
                        onClick = {
                            dispatcher.dispatch(EditorCommand.ToggleUnderline, CommandSource.CONTEXT_MENU)
                            onFeedback("Subrayado")
                        }
                    )
                    ContextFormatToggle(
                        icon = Icons.Filled.FormatStrikethrough,
                        contentDescription = stringResource(R.string.cd_strikethrough),
                        active = activeFormat.isStrikethrough,
                        testTag = "ctx_strikethrough",
                        onClick = {
                            dispatcher.dispatch(EditorCommand.ToggleStrikethrough, CommandSource.CONTEXT_MENU)
                            onFeedback("Tachado")
                        }
                    )
                    ContextFormatToggle(
                        icon = Icons.Filled.Highlight,
                        contentDescription = stringResource(R.string.cd_highlight_color),
                        active = activeFormat.highlightColorArgb != null,
                        testTag = "ctx_highlight",
                        onClick = {
                            val nextHighlight = if (activeFormat.highlightColorArgb == null) 0xFFFFF176L else null
                            dispatcher.dispatch(
                                EditorCommand.ApplyHighlight(nextHighlight),
                                CommandSource.CONTEXT_MENU
                            )
                            onFeedback(if (nextHighlight != null) "Resaltado aplicado" else "Resaltado quitado")
                        }
                    )
                    ContextFormatToggle(
                        icon = Icons.Filled.FormatClear,
                        contentDescription = stringResource(R.string.cd_clear_format),
                        active = false,
                        testTag = "ctx_clear_format",
                        onClick = {
                            dispatcher.dispatch(EditorCommand.ClearFormatting, CommandSource.CONTEXT_MENU)
                            onFeedback("Formato borrado")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextActionChip(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.ribbonIconDefault,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.ribbonIconDefault
        )
    }
}

@Composable
private fun ContextFormatToggle(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(if (active) palette.ribbonActiveBg else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) palette.ribbonAccentText else palette.ribbonIconDefault,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Lightweight animated HUD pill providing instant visual confirmation for rapid touch gestures
 * (two-finger Undo/Redo, pinch zoom, double/triple tap) and hardware keyboard shortcuts.
 */
@Composable
fun GestureFeedbackPill(
    label: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = label != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = Color(0xEB182232),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0xFF425573)),
            shadowElevation = 6.dp,
            modifier = Modifier.testTag("gesture_feedback_pill")
        ) {
            Text(
                text = label.orEmpty(),
                color = Color(0xFFF0F4FA),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }
}
