package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.command.CommandSource
import com.example.domain.command.EditorCommand
import com.example.domain.command.EditorCommandDispatcher
import com.example.domain.engine.ImageLayoutEngine
import com.example.domain.engine.ParagraphLayoutEngine
import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentBlock
import com.example.domain.model.DocumentPage
import com.example.domain.model.DocumentThemePreset
import com.example.domain.model.ImageBlock
import com.example.domain.model.ImageWrapMode
import com.example.domain.model.ListStyleType
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.PageNumberPosition
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSetup
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.SearchMatch
import com.example.domain.model.TableBlock
import com.example.domain.model.TableOfContentsBlock
import com.example.domain.model.TextAlignment
import com.example.domain.model.TocEntry
import com.example.domain.model.ViewLayoutMode
import com.example.presentation.input.CursorAutoScrollCalculator
import com.example.presentation.input.CursorChangeCause
import com.example.presentation.input.DocumentCursorScrollController
import com.example.presentation.input.EditorGestureContainer
import com.example.presentation.input.paragraphQuickGestures
import com.example.presentation.input.rememberDocumentCursorScrollController
import com.example.presentation.responsive.ResponsiveLayoutMetrics
import com.example.presentation.state.ActiveSelection
import com.example.presentation.state.EditorUiState
import com.example.ui.theme.DocumentFonts
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBlueLight
import kotlin.math.ceil
import kotlin.math.roundToInt

data class TocBlockCallbacks(
    val onSelectToc: (String) -> Unit = {},
    val onDeselectToc: () -> Unit = {},
    val onEntryClick: (TocEntry) -> Unit = {},
    val onRefreshToc: () -> Unit = {},
    val onCustomizeToc: () -> Unit = {},
    val onDeleteToc: (String) -> Unit = {}
)

data class DocumentCanvasCallbacks(
    val onParagraphTextChanged: (blockId: String, newText: String, selection: TextRange) -> Unit,
    val onParagraphSelectionChanged: (blockId: String, selection: TextRange) -> Unit,
    val onSplitParagraph: (blockId: String, offset: Int) -> Unit,
    val onMergeWithPrevious: (blockId: String) -> Unit,
    val onAppendEmptyParagraph: () -> Unit,
    val onVisiblePageChanged: (Int) -> Unit,
    val onUpdatePageMargins: (leftDp: Float, rightDp: Float, topDp: Float, bottomDp: Float) -> Unit,
    val onUpdateParagraphIndents: (blockId: String, leftIndentDp: Float, firstLineIndentDp: Float, rightIndentDp: Float) -> Unit,
    val commandDispatcher: EditorCommandDispatcher,
    val onGestureFeedback: (String) -> Unit,
    val onOpenContextMenu: () -> Unit,
    val tableCallbacks: TableEditorCallbacks,
    val imageCallbacks: ImageEditorCallbacks,
    val tocCallbacks: TocBlockCallbacks = TocBlockCallbacks()
)

private data class LiveParagraphIndentPreview(
    val blockId: String,
    val leftIndentDp: Float,
    val firstLineIndentDp: Float,
    val rightIndentDp: Float
)

@Composable
fun DocumentCanvas(
    uiState: EditorUiState,
    callbacks: DocumentCanvasCallbacks,
    forceHideRulers: Boolean = false,
    cursorController: DocumentCursorScrollController? = null,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val zoomScale = uiState.zoomPercent / 100f
    val setup = uiState.document.pageSetup
    val fallbackListState = rememberLazyListState()
    val fallbackHScrollState = rememberScrollState()
    val fallbackController = rememberDocumentCursorScrollController(fallbackListState, fallbackHScrollState)
    val activeCursorController = cursorController ?: fallbackController
    val listState = activeCursorController.listState
    val hScrollState = activeCursorController.horizontalScrollState

    // Keep cursor controller synced with document paragraph order & block-to-page mapping
    val orderedParagraphIds = remember(uiState.document.blocks) {
        uiState.document.blocks.filterIsInstance<ParagraphBlock>().map { it.id }
    }
    val blockToPageIndex = remember(uiState.pages) {
        buildMap {
            uiState.pages.forEachIndexed { pageIdx, page ->
                page.blocks.forEach { block -> put(block.id, pageIdx) }
            }
        }
    }
    LaunchedEffect(orderedParagraphIds, blockToPageIndex) {
        activeCursorController.updateDocumentStructure(orderedParagraphIds, blockToPageIndex)
    }

    // Ensure the page containing the active block scrolls into view on programmatic jumps / merges
    LaunchedEffect(uiState.selection.blockId, uiState.selectionCommandEpoch) {
        val targetBlockId = uiState.selection.blockId ?: return@LaunchedEffect
        if (uiState.selectionCommandEpoch > 0L) {
            activeCursorController.ensureBlockPageVisible(targetBlockId)
        }
    }

    val firstVisiblePage by remember {
        derivedStateOf { (listState.firstVisibleItemIndex + 1).coerceIn(1, uiState.pages.size.coerceAtLeast(1)) }
    }
    LaunchedEffect(firstVisiblePage) {
        callbacks.onVisiblePageChanged(firstVisiblePage)
    }

    // Active paragraph for ruler indent indicators & visual adjustments
    val activeParagraph = remember(uiState.document.blocks, uiState.selection.blockId) {
        uiState.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == uiState.selection.blockId }
            ?: uiState.document.blocks.filterIsInstance<ParagraphBlock>().firstOrNull()
    }

    // Live transient ruler drag preview state (60/120fps smooth updates; committed to ViewModel on release)
    var activeGuide by remember { mutableStateOf<ActiveRulerGuide?>(null) }
    var previewLeftMargin by remember { mutableStateOf<Float?>(null) }
    var previewRightMargin by remember { mutableStateOf<Float?>(null) }
    var previewTopMargin by remember { mutableStateOf<Float?>(null) }
    var previewBottomMargin by remember { mutableStateOf<Float?>(null) }
    var previewLeftIndent by remember { mutableStateOf<Float?>(null) }
    var previewFirstLineIndent by remember { mutableStateOf<Float?>(null) }
    var previewRightIndent by remember { mutableStateOf<Float?>(null) }

    val liveLeftMarginDp = previewLeftMargin ?: setup.resolvedLeftMarginDp
    val liveRightMarginDp = previewRightMargin ?: setup.resolvedRightMarginDp
    val liveTopMarginDp = previewTopMargin ?: setup.resolvedTopMarginDp
    val liveBottomMarginDp = previewBottomMargin ?: setup.resolvedBottomMarginDp

    val activeParagraphBaseIndentDp = (activeParagraph?.indentLevel ?: 0) * 18f
    val liveLeftIndentDp = previewLeftIndent ?: activeParagraph?.leftIndentDp ?: 0f
    val liveFirstLineIndentDp = previewFirstLineIndent ?: activeParagraph?.firstLineIndentDp ?: 0f
    val liveRightIndentDp = previewRightIndent ?: activeParagraph?.rightIndentDp ?: 0f

    val liveIndentOverride = if (
        activeParagraph != null &&
        (previewLeftIndent != null || previewFirstLineIndent != null || previewRightIndent != null)
    ) {
        LiveParagraphIndentPreview(
            blockId = activeParagraph.id,
            leftIndentDp = liveLeftIndentDp,
            firstLineIndentDp = liveFirstLineIndentDp,
            rightIndentDp = liveRightIndentDp
        )
    } else null

    val palette = LocalWordPalette.current
    val focusManager = LocalFocusManager.current
    val hasSelectedImage = remember(uiState.document.blocks, uiState.selection.blockId) {
        uiState.document.blocks
            .filterIsInstance<ImageBlock>()
            .any { it.id == uiState.selection.blockId }
    }
    val hasSelectedTable = remember(uiState.document.blocks, uiState.selection.blockId) {
        uiState.document.blocks
            .filterIsInstance<TableBlock>()
            .any { it.id == uiState.selection.blockId }
    }
    val hasSelectedToc = remember(uiState.document.blocks, uiState.selection.blockId) {
        uiState.document.blocks
            .filterIsInstance<TableOfContentsBlock>()
            .any { it.id == uiState.selection.blockId }
    }

    // Release text field focus whenever an image or TOC block is selected, or when a table is explicitly deselected to empty canvas
    var wasTableSelected by remember { mutableStateOf(false) }
    LaunchedEffect(hasSelectedImage, hasSelectedToc, hasSelectedTable, uiState.selection.blockId) {
        if (hasSelectedImage || hasSelectedToc) {
            focusManager.clearFocus(force = true)
        } else if (wasTableSelected && !hasSelectedTable && uiState.selection.blockId == null) {
            focusManager.clearFocus(force = true)
        }
        wasTableSelected = hasSelectedTable
    }

    val dismissFloatingSelection: () -> Unit = {
        when {
            hasSelectedImage -> callbacks.imageCallbacks.onDeselectImage()
            hasSelectedTable -> {
                focusManager.clearFocus(force = true)
                callbacks.tableCallbacks.onDeselectTable()
            }
            hasSelectedToc -> callbacks.tocCallbacks.onDeselectToc()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.workspaceCanvas)
            .pointerInput(hasSelectedImage, hasSelectedTable, hasSelectedToc) {
                if (!hasSelectedImage && !hasSelectedTable && !hasSelectedToc) return@pointerInput
                detectTapGestures(
                    onTap = { dismissFloatingSelection() }
                )
            }
            .testTag("document_canvas_gesture_detector")
    ) {
        val canvasMetrics = ResponsiveLayoutMetrics.compute(maxWidth.value, maxHeight.value)
        val showRulersNow = setup.showRulers && !forceHideRulers
        val verticalRulerWidth = if (showRulersNow) 26.dp else 0.dp
        val horizontalRulerHeight = if (showRulersNow) 30.dp else 0.dp
        val viewportWidth = (maxWidth - verticalRulerWidth).coerceAtLeast(200.dp)
        val viewportHeight = (maxHeight - horizontalRulerHeight).coerceAtLeast(240.dp)

        // When rotating between Portrait and Landscape, keep the active cursor comfortably visible
        LaunchedEffect(canvasMetrics.isLandscapeViewport, maxWidth, maxHeight) {
            if (activeCursorController.activeCursor != null) {
                activeCursorController.scrollToActiveCursor()
            }
        }

        val referenceWidthMm = if (setup.orientation == PageOrientation.LANDSCAPE) {
            com.example.domain.model.PageSizePreset.A4.heightMm
        } else {
            com.example.domain.model.PageSizePreset.A4.widthMm
        }
        val maxReferenceWidth = when (setup.orientation) {
            PageOrientation.PORTRAIT -> (viewportWidth - 20.dp).coerceAtMost(canvasMetrics.maxPortraitPageWidthDp)
            PageOrientation.LANDSCAPE -> (viewportWidth - 16.dp).coerceAtMost(canvasMetrics.maxLandscapePageWidthDp)
        }
        val physicalWidthScale = (setup.pageSize.effectiveWidthMm(setup.orientation) / referenceWidthMm)
            .coerceIn(0.74f, 1.06f)
        val basePageWidth = (maxReferenceWidth * physicalWidthScale).coerceAtLeast(240.dp)
        val scaledPageWidth = (basePageWidth * zoomScale).coerceAtLeast(220.dp)
        val needsHorizontalScroll = scaledPageWidth > viewportWidth - 12.dp

        val minPageHeight = when {
            uiState.viewMode == ViewLayoutMode.CONTINUOUS_FLOW -> (viewportHeight - 24.dp).coerceAtLeast(360.dp)
            else -> (scaledPageWidth / setup.pageSize.effectiveAspectRatio(setup.orientation)).coerceAtLeast(280.dp)
        }

        val horizontalScrollOffsetPx by remember(hScrollState, needsHorizontalScroll) {
            derivedStateOf { if (needsHorizontalScroll) hScrollState.value.toFloat() else 0f }
        }
        val rulerGeometry = with(density) {
            val viewportWidthPx = viewportWidth.toPx()
            val pageWidthPx = scaledPageWidth.toPx()
            val pageLeftPx = if (needsHorizontalScroll) {
                12.dp.toPx() - horizontalScrollOffsetPx
            } else {
                ((viewportWidthPx - pageWidthPx) / 2f).coerceAtLeast(10.dp.toPx())
            }
            RulerGeometry(
                pageLeftPx = pageLeftPx,
                pageWidthPx = pageWidthPx,
                pageTopPx = 12.dp.toPx(),
                pageHeightPx = minPageHeight.toPx(),
                zoomScale = zoomScale,
                orientation = setup.orientation,
                pageSize = setup.pageSize
            )
        }

        val listNumberMap = remember(uiState.document.blocks) {
            computeNumberedListIndices(uiState.document.blocks)
        }
        val documentHasContent = remember(uiState.document.blocks) {
            uiState.document.hasAnyContent()
        }

        fun commitAndClearDrag(handle: RulerDragHandle) {
            when (handle) {
                RulerDragHandle.LEFT_MARGIN,
                RulerDragHandle.RIGHT_MARGIN,
                RulerDragHandle.TOP_MARGIN,
                RulerDragHandle.BOTTOM_MARGIN -> {
                    callbacks.onUpdatePageMargins(
                        previewLeftMargin ?: setup.resolvedLeftMarginDp,
                        previewRightMargin ?: setup.resolvedRightMarginDp,
                        previewTopMargin ?: setup.resolvedTopMarginDp,
                        previewBottomMargin ?: setup.resolvedBottomMarginDp
                    )
                }
                RulerDragHandle.FIRST_LINE_INDENT,
                RulerDragHandle.LEFT_INDENT,
                RulerDragHandle.RIGHT_INDENT -> {
                    val targetId = activeParagraph?.id
                    if (targetId != null) {
                        callbacks.onUpdateParagraphIndents(
                            targetId,
                            previewLeftIndent ?: activeParagraph.leftIndentDp,
                            previewFirstLineIndent ?: activeParagraph.firstLineIndentDp,
                            previewRightIndent ?: activeParagraph.rightIndentDp
                        )
                    }
                }
            }
            activeGuide = null
            previewLeftMargin = null
            previewRightMargin = null
            previewTopMargin = null
            previewBottomMargin = null
            previewLeftIndent = null
            previewFirstLineIndent = null
            previewRightIndent = null
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Interactive Horizontal Ruler Row
            if (showRulersNow) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    RulerCornerCap()
                    HorizontalRulerBar(
                        geometry = rulerGeometry,
                        basePageWidthDp = basePageWidth.value,
                        leftMarginDp = liveLeftMarginDp,
                        rightMarginDp = liveRightMarginDp,
                        baseIndentLevelDp = activeParagraphBaseIndentDp,
                        leftIndentDp = liveLeftIndentDp,
                        firstLineIndentDp = liveFirstLineIndentDp,
                        rightIndentDp = liveRightIndentDp,
                        activeHandle = activeGuide?.handle,
                        onDragStart = { handle ->
                            val initialVal = when (handle) {
                                RulerDragHandle.LEFT_MARGIN -> liveLeftMarginDp
                                RulerDragHandle.RIGHT_MARGIN -> liveRightMarginDp
                                RulerDragHandle.FIRST_LINE_INDENT -> liveFirstLineIndentDp
                                RulerDragHandle.LEFT_INDENT -> liveLeftIndentDp
                                RulerDragHandle.RIGHT_INDENT -> liveRightIndentDp
                                else -> 0f
                            }
                            val pxPerDp = with(density) { 1.dp.toPx() } * zoomScale
                            val guideX = when (handle) {
                                RulerDragHandle.LEFT_MARGIN -> rulerGeometry.pageLeftPx + liveLeftMarginDp * pxPerDp
                                RulerDragHandle.RIGHT_MARGIN -> rulerGeometry.pageLeftPx + rulerGeometry.pageWidthPx - liveRightMarginDp * pxPerDp
                                RulerDragHandle.FIRST_LINE_INDENT -> rulerGeometry.pageLeftPx + (liveLeftMarginDp + activeParagraphBaseIndentDp + liveLeftIndentDp + liveFirstLineIndentDp) * pxPerDp
                                RulerDragHandle.LEFT_INDENT -> rulerGeometry.pageLeftPx + (liveLeftMarginDp + activeParagraphBaseIndentDp + liveLeftIndentDp) * pxPerDp
                                RulerDragHandle.RIGHT_INDENT -> rulerGeometry.pageLeftPx + rulerGeometry.pageWidthPx - (liveRightMarginDp + liveRightIndentDp) * pxPerDp
                                else -> rulerGeometry.pageLeftPx
                            }
                            activeGuide = ActiveRulerGuide(
                                handle = handle,
                                isHorizontalGuide = false,
                                positionPx = guideX,
                                measurementLabel = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(initialVal, basePageWidth.value, setup.orientation, setup.pageSize)}"
                            )
                        },
                        onLeftMarginPreview = { nextDp, guideX, label ->
                            previewLeftMargin = nextDp
                            activeGuide = ActiveRulerGuide(RulerDragHandle.LEFT_MARGIN, false, guideX, label)
                        },
                        onRightMarginPreview = { nextDp, guideX, label ->
                            previewRightMargin = nextDp
                            activeGuide = ActiveRulerGuide(RulerDragHandle.RIGHT_MARGIN, false, guideX, label)
                        },
                        onFirstLineIndentPreview = { nextDp, guideX, label ->
                            previewFirstLineIndent = nextDp
                            activeGuide = ActiveRulerGuide(RulerDragHandle.FIRST_LINE_INDENT, false, guideX, label)
                        },
                        onLeftIndentPreview = { nextDp, guideX, label ->
                            previewLeftIndent = nextDp
                            activeGuide = ActiveRulerGuide(RulerDragHandle.LEFT_INDENT, false, guideX, label)
                        },
                        onRightIndentPreview = { nextDp, guideX, label ->
                            previewRightIndent = nextDp
                            activeGuide = ActiveRulerGuide(RulerDragHandle.RIGHT_INDENT, false, guideX, label)
                        },
                        onDragFinish = ::commitAndClearDrag,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Workspace Body: Interactive Vertical Ruler + Document Viewport + Live Guide Overlay
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (showRulersNow) {
                    VerticalRulerBar(
                        geometry = rulerGeometry,
                        basePageWidthDp = basePageWidth.value,
                        topMarginDp = liveTopMarginDp,
                        bottomMarginDp = liveBottomMarginDp,
                        activeHandle = activeGuide?.handle,
                        onDragStart = { handle ->
                            val pxPerDp = with(density) { 1.dp.toPx() } * zoomScale
                            val initialVal = if (handle == RulerDragHandle.TOP_MARGIN) liveTopMarginDp else liveBottomMarginDp
                            val guideY = if (handle == RulerDragHandle.TOP_MARGIN) {
                                rulerGeometry.pageTopPx + liveTopMarginDp * pxPerDp
                            } else {
                                (rulerGeometry.pageTopPx + rulerGeometry.pageHeightPx).coerceAtMost(with(density) { viewportHeight.toPx() - 8.dp.toPx() }) - liveBottomMarginDp * pxPerDp
                            }
                            activeGuide = ActiveRulerGuide(
                                handle = handle,
                                isHorizontalGuide = true,
                                positionPx = guideY,
                                measurementLabel = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(initialVal, basePageWidth.value, setup.orientation, setup.pageSize)}"
                            )
                        },
                        onTopMarginPreview = { nextDp, guideY, label ->
                            previewTopMargin = nextDp
                            activeGuide = ActiveRulerGuide(RulerDragHandle.TOP_MARGIN, true, guideY, label)
                        },
                        onBottomMarginPreview = { nextDp, guideY, label ->
                            previewBottomMargin = nextDp
                            activeGuide = ActiveRulerGuide(RulerDragHandle.BOTTOM_MARGIN, true, guideY, label)
                        },
                        onDragFinish = ::commitAndClearDrag,
                        modifier = Modifier.fillMaxHeight()
                    )
                }

                EditorGestureContainer(
                    currentZoomPercent = uiState.zoomPercent,
                    dispatcher = callbacks.commandDispatcher,
                    onGestureFeedback = callbacks.onGestureFeedback,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(palette.workspaceCanvas)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords ->
                                activeCursorController.updateViewportCoordinates(coords)
                            }
                            .then(if (needsHorizontalScroll) Modifier.horizontalScroll(hScrollState) else Modifier)
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .then(
                                    if (needsHorizontalScroll) Modifier.width(scaledPageWidth + 24.dp)
                                    else Modifier.fillMaxWidth()
                                )
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(
                                items = uiState.pages,
                                key = { page -> "page_${page.pageNumber}_${uiState.viewMode.name}" }
                            ) { page ->
                                DocumentPageSheet(
                                    page = page,
                                    documentHasContent = documentHasContent,
                                    pageSetup = setup,
                                    viewMode = uiState.viewMode,
                                    showPageNumbers = setup.showPageNumbers,
                                    pageNumberPosition = setup.pageNumberPosition,
                                    isDarkCanvas = palette.isDark,
                                    pageWidthDp = scaledPageWidth,
                                    minPageHeightDp = minPageHeight,
                                    leftMarginDp = (liveLeftMarginDp * zoomScale).dp,
                                    rightMarginDp = (liveRightMarginDp * zoomScale).dp,
                                    topMarginDp = (liveTopMarginDp * zoomScale).dp,
                                    bottomMarginDp = (liveBottomMarginDp * zoomScale).dp,
                                    pageBackgroundColor = adaptPageSurfaceForNightCanvas(
                                        setup.pageBackgroundArgb,
                                        palette.isDark
                                    ),
                                    themeAccentColor = if (palette.isDark) {
                                        palette.paperHeadingTint
                                    } else {
                                        Color(setup.themePreset.primaryHeadingArgb)
                                    },
                                    themePreset = setup.themePreset,
                                    zoomScale = zoomScale,
                                    activeSelection = uiState.selection,
                                    highlightedBlockId = uiState.highlightedBlockId,
                                    highlightEpoch = uiState.highlightEpoch,
                                    hasSelectedImage = hasSelectedImage,
                                    hasSelectedTable = hasSelectedTable,
                                    hasSelectedToc = hasSelectedToc,
                                    onDismissFloatingSelection = dismissFloatingSelection,
                                    selectionCommandEpoch = uiState.selectionCommandEpoch,
                                    liveIndentOverride = liveIndentOverride,
                                    searchMatches = uiState.searchMatches,
                                    listNumberMap = listNumberMap,
                                    cursorController = activeCursorController,
                                    callbacks = callbacks
                                )
                            }
                        }
                    }

                    // Live dashed alignment guideline rendered across the page during ruler drag
                    val guide = activeGuide
                    if (guide != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            if (guide.isHorizontalGuide) {
                                val y = guide.positionPx.coerceIn(0f, size.height)
                                drawLine(
                                    color = WordBlueLight,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 1.6.dp.toPx(),
                                    pathEffect = dashEffect
                                )
                            } else {
                                val x = guide.positionPx.coerceIn(0f, size.width)
                                drawLine(
                                    color = WordBlueLight,
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = 1.6.dp.toPx(),
                                    pathEffect = dashEffect
                                )
                            }
                        }
                    }

                    // Floating precision measurement badge while dragging any ruler handle
                    androidx.compose.animation.AnimatedVisibility(
                        visible = guide != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        Surface(
                            color = Color(0xEE183B73),
                            shape = RoundedCornerShape(16.dp),
                            shadowElevation = 6.dp,
                            modifier = Modifier.testTag("ruler_measurement_badge")
                        ) {
                            Text(
                                text = guide?.measurementLabel.orEmpty(),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentPageSheet(
    page: DocumentPage,
    documentHasContent: Boolean,
    pageSetup: PageSetup,
    viewMode: ViewLayoutMode,
    showPageNumbers: Boolean,
    pageNumberPosition: PageNumberPosition,
    isDarkCanvas: Boolean,
    pageWidthDp: Dp,
    minPageHeightDp: Dp,
    leftMarginDp: Dp,
    rightMarginDp: Dp,
    topMarginDp: Dp,
    bottomMarginDp: Dp,
    pageBackgroundColor: Color,
    themeAccentColor: Color,
    themePreset: DocumentThemePreset,
    zoomScale: Float,
    activeSelection: ActiveSelection,
    highlightedBlockId: String?,
    highlightEpoch: Long,
    hasSelectedImage: Boolean,
    hasSelectedTable: Boolean,
    hasSelectedToc: Boolean,
    onDismissFloatingSelection: () -> Unit,
    selectionCommandEpoch: Long,
    liveIndentOverride: LiveParagraphIndentPreview?,
    searchMatches: List<SearchMatch>,
    listNumberMap: Map<String, Int>,
    cursorController: DocumentCursorScrollController,
    callbacks: DocumentCanvasCallbacks
) {
    val density = LocalDensity.current
    val safeZoom = zoomScale.coerceAtLeast(0.4f)
    val pageWidthUnscaledDp = (pageWidthDp.value / safeZoom).coerceAtLeast(220f)
    val minPageHeightUnscaledDp = (minPageHeightDp.value / safeZoom).coerceAtLeast(280f)
    val leftMarginUnscaledDp = (leftMarginDp.value / safeZoom).coerceAtLeast(0f)
    val rightMarginUnscaledDp = (rightMarginDp.value / safeZoom).coerceAtLeast(0f)
    val topMarginUnscaledDp = (topMarginDp.value / safeZoom).coerceAtLeast(0f)
    val bottomMarginUnscaledDp = (bottomMarginDp.value / safeZoom).coerceAtLeast(0f)
    val printableWidthUnscaledDp = ParagraphLayoutEngine.calculateAvailableWidth(
        pageWidth = pageWidthUnscaledDp,
        leftMargin = leftMarginUnscaledDp,
        rightMargin = rightMarginUnscaledDp
    )
    val printableHeightUnscaledDp = (
        (minPageHeightDp.value - topMarginDp.value - bottomMarginDp.value) / safeZoom
        ).coerceAtLeast(220f)

    // Live transient preview during 2D floating drag, pinch-to-scale, or 8-handle resize
    var liveImagePreview by remember(page.pageNumber) { mutableStateOf<ImageBlock?>(null) }

    val floatingImages = page.blocks
        .filterIsInstance<ImageBlock>()
        .filter { it.wrapMode.isFloating }
        .map { if (liveImagePreview?.id == it.id) liveImagePreview!! else it }
    val behindImages = floatingImages.filter { it.wrapMode == ImageWrapMode.BEHIND }
    val foregroundFloatingImages = floatingImages.filter { it.wrapMode != ImageWrapMode.BEHIND }
    val wrappingImages = floatingImages.filter { it.wrapMode.wrapsAdjacentText }
    val firstParagraphIdOnPage = remember(page.blocks) {
        page.blocks.filterIsInstance<ParagraphBlock>().firstOrNull()?.id
    }

    fun resolveBehindImageCanvasPlacement(img: ImageBlock): BehindImageCanvasPlacement {
        val exceedsPage = img.widthDp > pageWidthUnscaledDp || img.heightDp > minPageHeightUnscaledDp
        val fitScale = if (exceedsPage) {
            minOf(
                pageWidthUnscaledDp / img.widthDp.coerceAtLeast(1f),
                minPageHeightUnscaledDp / img.heightDp.coerceAtLeast(1f)
            ).coerceIn(0.1f, 1f)
        } else {
            1f
        }
        val displayW = img.widthDp * fitScale
        val displayH = img.heightDp * fitScale
        val xDp = if (displayW > printableWidthUnscaledDp) {
            val fullPageSlackX = (pageWidthUnscaledDp - displayW).coerceAtLeast(0f)
            -leftMarginUnscaledDp + (img.offsetXFraction.coerceIn(0f, 1f) * fullPageSlackX)
        } else {
            val slackX = (printableWidthUnscaledDp - displayW).coerceAtLeast(0f)
            img.offsetXFraction.coerceIn(0f, 1f) * slackX
        }
        val yDp = when {
            img.offsetYDp < 0f -> {
                val topRatio = (img.offsetYDp / pageSetup.resolvedTopMarginPt.coerceAtLeast(1f)).coerceIn(-1f, 0f)
                topRatio * topMarginUnscaledDp
            }
            exceedsPage || (img.offsetYDp + displayH > printableHeightUnscaledDp + bottomMarginUnscaledDp) -> {
                val pageScaleY = minPageHeightUnscaledDp / pageSetup.effectiveHeightPt.coerceAtLeast(1f)
                val mappedY = ((img.offsetYDp + pageSetup.resolvedTopMarginPt) * pageScaleY) - topMarginUnscaledDp
                val maxBottomY = (minPageHeightUnscaledDp - topMarginUnscaledDp - displayH).coerceAtLeast(-topMarginUnscaledDp)
                mappedY.coerceIn(-topMarginUnscaledDp, maxBottomY)
            }
            else -> img.offsetYDp
        }
        return BehindImageCanvasPlacement(
            displayWidthDp = displayW,
            displayHeightDp = displayH,
            xDp = xDp,
            yDp = yDp
        )
    }

    Surface(
        color = pageBackgroundColor,
        shape = RoundedCornerShape(if (viewMode == ViewLayoutMode.PRINT_LAYOUT) 2.dp else 4.dp),
        modifier = Modifier
            .width(pageWidthDp)
            .heightIn(min = minPageHeightDp)
            .shadow(
                elevation = if (viewMode == ViewLayoutMode.PRINT_LAYOUT) 8.dp else 2.dp,
                ambientColor = Color.Black.copy(alpha = 0.5f),
                spotColor = Color.Black.copy(alpha = 0.6f)
            )
            .pointerInput(hasSelectedImage, hasSelectedTable, hasSelectedToc) {
                if (!hasSelectedImage && !hasSelectedTable && !hasSelectedToc) return@pointerInput
                detectTapGestures(
                    onTap = { onDismissFloatingSelection() }
                )
            }
            .testTag("document_page_${page.pageNumber}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = leftMarginDp,
                    end = rightMarginDp,
                    top = topMarginDp,
                    bottom = bottomMarginDp
                )
        ) {
            // LAYER 1: Behind-Text Images (watermarks & background art rendered underneath paragraphs)
            behindImages.forEach { img ->
                val placement = resolveBehindImageCanvasPlacement(img)
                val xPx = with(density) { (placement.xDp * zoomScale).dp.roundToPx() }
                val yPx = with(density) { (placement.yDp * zoomScale).dp.roundToPx() }
                DocumentImageVisual(
                    image = img.copy(
                        widthDp = placement.displayWidthDp,
                        heightDp = placement.displayHeightDp
                    ),
                    zoomScale = zoomScale,
                    modifier = Modifier
                        .offset { IntOffset(xPx, yPx) }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { callbacks.imageCallbacks.onSelectImage(img.id) }
                        )
                )
            }

            // LAYER 2: Primary Document Flow (Paragraphs with live Square/Tight wrap insets, In-Line Images, Tables)
            Column(modifier = Modifier.fillMaxWidth()) {
                if (showPageNumbers && pageNumberPosition == PageNumberPosition.TOP_RIGHT) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = (6f * zoomScale).dp),
                        contentAlignment = Alignment.TopEnd
                    ) {
                        Text(
                            text = "${page.pageNumber}",
                            color = if (isDarkCanvas) Color(0xFFB8C2D0) else Color(0xFF3A414C),
                            fontSize = (10.5f * zoomScale).sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.testTag("page_number_top_right_${page.pageNumber}")
                        )
                    }
                }
                var runningYDp = 0f
                page.blocks.forEach { block ->
                    when (block) {
                        is ParagraphBlock -> {
                            val blockMatches = remember(searchMatches, block.id) {
                                searchMatches.filter { it.blockId == block.id && it.cellId == null }
                            }
                            val effectiveParagraph = if (liveIndentOverride != null && liveIndentOverride.blockId == block.id) {
                                block.copy(
                                    leftIndentDp = liveIndentOverride.leftIndentDp,
                                    firstLineIndentDp = liveIndentOverride.firstLineIndentDp,
                                    rightIndentDp = liveIndentOverride.rightIndentDp
                                )
                            } else {
                                block
                            }
                            val preliminaryMetrics = ParagraphLayoutEngine.resolveLayout(
                                paragraph = effectiveParagraph,
                                pageWidth = pageWidthUnscaledDp,
                                leftMargin = leftMarginUnscaledDp,
                                rightMargin = rightMarginUnscaledDp
                            )
                            val preliminaryHeightDp = ParagraphLayoutEngine.estimateParagraphHeightDp(
                                paragraph = effectiveParagraph,
                                metrics = preliminaryMetrics
                            )
                            val wrapInsets = ImageLayoutEngine.computeParagraphWrapInsets(
                                paragraphTopDp = runningYDp,
                                paragraphBottomDp = runningYDp + preliminaryHeightDp,
                                floatingImages = wrappingImages,
                                printableWidthDp = printableWidthUnscaledDp
                            )
                            val finalMetrics = ParagraphLayoutEngine.resolveLayout(
                                paragraph = effectiveParagraph,
                                pageWidth = pageWidthUnscaledDp,
                                leftMargin = leftMarginUnscaledDp,
                                rightMargin = rightMarginUnscaledDp,
                                extraWrapLeft = wrapInsets.leftInsetDp,
                                extraWrapRight = wrapInsets.rightInsetDp
                            )
                            runningYDp += ParagraphLayoutEngine.estimateParagraphHeightDp(
                                paragraph = effectiveParagraph,
                                metrics = finalMetrics
                            )

                            val isBlockSelected = activeSelection.blockId == block.id && activeSelection.cellId == null
                            val showEmptyPlaceholder = !documentHasContent &&
                                page.pageNumber == 1 &&
                                block.id == firstParagraphIdOnPage
                            ParagraphBlockEditor(
                                paragraph = effectiveParagraph,
                                zoomScale = zoomScale,
                                pageWidthUnscaledDp = pageWidthUnscaledDp,
                                leftMarginUnscaledDp = leftMarginUnscaledDp,
                                rightMarginUnscaledDp = rightMarginUnscaledDp,
                                quoteAccentColor = themeAccentColor,
                                listIndex = listNumberMap[block.id],
                                searchMatches = blockMatches,
                                isSelectedBlock = isBlockSelected,
                                showEmptyPlaceholder = showEmptyPlaceholder,
                                isTocJumpHighlighted = highlightedBlockId == block.id,
                                highlightEpoch = highlightEpoch,
                                programmaticSelectionRange = if (isBlockSelected) {
                                    TextRange(activeSelection.startOffset, activeSelection.endOffset)
                                } else null,
                                selectionCommandEpoch = selectionCommandEpoch,
                                cursorController = cursorController,
                                extraWrapLeftDp = wrapInsets.leftInsetDp,
                                extraWrapRightDp = wrapInsets.rightInsetDp,
                                onTextChange = { newText, sel ->
                                    callbacks.onParagraphTextChanged(block.id, newText, sel)
                                },
                                onSelectionChange = { sel ->
                                    callbacks.onParagraphSelectionChanged(block.id, sel)
                                },
                                onSplitAt = { offset ->
                                    callbacks.onSplitParagraph(block.id, offset)
                                },
                                onMergeWithPrevious = {
                                    callbacks.onMergeWithPrevious(block.id)
                                },
                                onDoubleTapWord = { offset ->
                                    callbacks.commandDispatcher.dispatch(
                                        EditorCommand.SelectWordAtOffset(block.id, offset),
                                        CommandSource.TOUCH_GESTURE
                                    )
                                    callbacks.onGestureFeedback("Palabra seleccionada")
                                },
                                onTripleTapParagraph = {
                                    callbacks.commandDispatcher.dispatch(
                                        EditorCommand.SelectParagraph(block.id),
                                        CommandSource.TOUCH_GESTURE
                                    )
                                    callbacks.onGestureFeedback("Párrafo seleccionado")
                                },
                                onLongPressContext = { offset ->
                                    if (!isBlockSelected || activeSelection.startOffset == activeSelection.endOffset) {
                                        callbacks.onParagraphSelectionChanged(block.id, TextRange(offset, offset))
                                    }
                                    callbacks.onOpenContextMenu()
                                }
                            )
                        }
                        is ImageBlock -> {
                            if (block.wrapMode == ImageWrapMode.IN_LINE) {
                                val effectiveInline = if (liveImagePreview?.id == block.id) liveImagePreview!! else block
                                val boxAlign = when (effectiveInline.alignment) {
                                    TextAlignment.LEFT -> Alignment.CenterStart
                                    TextAlignment.RIGHT -> Alignment.CenterEnd
                                    else -> Alignment.Center
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = (2f * zoomScale).dp),
                                    contentAlignment = boxAlign
                                ) {
                                    InteractiveImageFrame(
                                        image = block,
                                        isSelected = activeSelection.blockId == block.id,
                                        zoomScale = zoomScale,
                                        maxContentWidthDp = printableWidthUnscaledDp,
                                        maxContentHeightDp = printableHeightUnscaledDp,
                                        renderBitmap = true,
                                        onSelect = { callbacks.imageCallbacks.onSelectImage(block.id) },
                                        onLiveGeometryChange = { liveImagePreview = it },
                                        onCommitGeometry = { w, h, fx, fy ->
                                            callbacks.imageCallbacks.onCommitGeometry(block.id, w, h, fx, fy)
                                        }
                                    )
                                }
                                runningYDp += effectiveInline.heightDp + 16f
                            }
                        }
                        is TableBlock -> {
                            TableBlockEditor(
                                table = block,
                                zoomScale = zoomScale,
                                isTableSelected = activeSelection.blockId == block.id,
                                selectedCellId = activeSelection.cellId,
                                selectedRangeEndCellId = if (activeSelection.blockId == block.id) {
                                    activeSelection.rangeEndCellId
                                } else null,
                                callbacks = callbacks.tableCallbacks
                            )
                            runningYDp += (block.rows.size * 34f) + 28f
                        }
                        is DividerBlock -> {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = (10f * zoomScale).dp),
                                thickness = 1.dp,
                                color = themeAccentColor.copy(alpha = 0.35f)
                            )
                            runningYDp += 22f
                        }
                        is TableOfContentsBlock -> {
                            TableOfContentsBlockWidget(
                                toc = block,
                                themePreset = themePreset,
                                zoomScale = zoomScale,
                                isSelected = activeSelection.blockId == block.id,
                                onSelect = { callbacks.tocCallbacks.onSelectToc(block.id) },
                                onEntryClick = { entry -> callbacks.tocCallbacks.onEntryClick(entry) },
                                onRefresh = callbacks.tocCallbacks.onRefreshToc,
                                onCustomize = callbacks.tocCallbacks.onCustomizeToc,
                                onDelete = { callbacks.tocCallbacks.onDeleteToc(block.id) }
                            )
                            runningYDp += 60f + (block.entries.size.coerceAtLeast(1) * 24f)
                        }
                        is PageBreakBlock -> Unit
                    }
                }

                // Interactive bottom whitespace tap target only for brand-new empty documents;
                // never reserve extra phantom vertical space in documents that already have content.
                if (!documentHasContent) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (hasSelectedImage || hasSelectedTable || hasSelectedToc) {
                                        onDismissFloatingSelection()
                                    } else {
                                        callbacks.onAppendEmptyParagraph()
                                    }
                                }
                            )
                    )
                }

                // Subtle Print Layout page footer indicator
                val showBottomPageNum = (viewMode == ViewLayoutMode.PRINT_LAYOUT && page.totalPages > 1 &&
                    !(showPageNumbers && pageNumberPosition == PageNumberPosition.TOP_RIGHT)) ||
                    (showPageNumbers && pageNumberPosition == PageNumberPosition.BOTTOM_RIGHT)
                if (showBottomPageNum) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Text(
                            text = "${page.pageNumber} / ${page.totalPages}",
                            color = Color(0xFF9AA3B0),
                            fontSize = (9.5f * zoomScale).sp
                        )
                    }
                }
            }

            // LAYER 3: Foreground Floating Images (Square, Tight, In Front) + Interactive Handle Overlay for Behind Images
            foregroundFloatingImages.forEach { img ->
                val sourceBlock = page.blocks.filterIsInstance<ImageBlock>().firstOrNull { it.id == img.id } ?: img
                val slackX = (printableWidthUnscaledDp - img.widthDp).coerceAtLeast(0f)
                val padPx = with(density) { IMAGE_HANDLE_PAD_DP.roundToPx() }
                val xPx = with(density) { ((img.offsetXFraction * slackX) * zoomScale).dp.roundToPx() } - padPx
                val yPx = with(density) { (img.offsetYDp * zoomScale).dp.roundToPx() } - padPx
                InteractiveImageFrame(
                    image = sourceBlock,
                    isSelected = activeSelection.blockId == img.id,
                    zoomScale = zoomScale,
                    maxContentWidthDp = printableWidthUnscaledDp,
                    maxContentHeightDp = printableHeightUnscaledDp,
                    renderBitmap = true,
                    onSelect = { callbacks.imageCallbacks.onSelectImage(img.id) },
                    onLiveGeometryChange = { liveImagePreview = it },
                    onCommitGeometry = { w, h, fx, fy ->
                        callbacks.imageCallbacks.onCommitGeometry(img.id, w, h, fx, fy)
                    },
                    modifier = Modifier.offset { IntOffset(xPx, yPx) }
                )
            }

            // Behind-Text interactive controls overlay: allows selecting & dragging Behind images even under dense text
            behindImages.forEach { img ->
                val sourceBlock = page.blocks.filterIsInstance<ImageBlock>().firstOrNull { it.id == img.id } ?: img
                val placement = resolveBehindImageCanvasPlacement(img)
                val isSelected = activeSelection.blockId == img.id
                if (isSelected) {
                    val padPx = with(density) { IMAGE_HANDLE_PAD_DP.roundToPx() }
                    val xPx = with(density) { (placement.xDp * zoomScale).dp.roundToPx() } - padPx
                    val yPx = with(density) { (placement.yDp * zoomScale).dp.roundToPx() } - padPx
                    InteractiveImageFrame(
                        image = sourceBlock.copy(
                            widthDp = placement.displayWidthDp,
                            heightDp = placement.displayHeightDp
                        ),
                        isSelected = true,
                        zoomScale = zoomScale,
                        maxContentWidthDp = pageWidthUnscaledDp,
                        maxContentHeightDp = minPageHeightUnscaledDp,
                        renderBitmap = false,
                        onSelect = { callbacks.imageCallbacks.onSelectImage(img.id) },
                        onLiveGeometryChange = { liveImagePreview = it },
                        onCommitGeometry = { w, h, fx, fy ->
                            callbacks.imageCallbacks.onCommitGeometry(img.id, w, h, fx, fy)
                        },
                        modifier = Modifier.offset { IntOffset(xPx, yPx) }
                    )
                } else {
                    val rawXPx = with(density) { (placement.xDp * zoomScale).dp.roundToPx() }
                    val rawYPx = with(density) { (placement.yDp * zoomScale).dp.roundToPx() }
                    val maxPillXPx = with(density) { ((printableWidthUnscaledDp - 42f).coerceAtLeast(0f) * zoomScale).dp.roundToPx() }
                    val maxPillYPx = with(density) { ((printableHeightUnscaledDp - 24f).coerceAtLeast(0f) * zoomScale).dp.roundToPx() }
                    val pillXPx = rawXPx.coerceIn(0, maxPillXPx)
                    val pillYPx = rawYPx.coerceIn(0, maxPillYPx)
                    Surface(
                        color = Color(0x99183B73),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .offset { IntOffset(pillXPx, pillYPx) }
                            .clickable { callbacks.imageCallbacks.onSelectImage(img.id) }
                            .testTag("select_behind_image_${img.id}")
                    ) {
                        Text(
                            text = "Fondo",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class BehindImageCanvasPlacement(
    val displayWidthDp: Float,
    val displayHeightDp: Float,
    val xDp: Float,
    val yDp: Float
)

@Composable
private fun ParagraphBlockEditor(
    paragraph: ParagraphBlock,
    zoomScale: Float,
    pageWidthUnscaledDp: Float,
    leftMarginUnscaledDp: Float,
    rightMarginUnscaledDp: Float,
    quoteAccentColor: Color,
    listIndex: Int?,
    searchMatches: List<SearchMatch>,
    isSelectedBlock: Boolean,
    showEmptyPlaceholder: Boolean = false,
    isTocJumpHighlighted: Boolean = false,
    highlightEpoch: Long = 0L,
    programmaticSelectionRange: TextRange?,
    selectionCommandEpoch: Long,
    cursorController: DocumentCursorScrollController,
    extraWrapLeftDp: Float = 0f,
    extraWrapRightDp: Float = 0f,
    onTextChange: (String, TextRange) -> Unit,
    onSelectionChange: (TextRange) -> Unit,
    onSplitAt: (Int) -> Unit,
    onMergeWithPrevious: () -> Unit,
    onDoubleTapWord: (Int) -> Unit,
    onTripleTapParagraph: () -> Unit,
    onLongPressContext: (Int) -> Unit
) {
    val palette = LocalWordPalette.current
    val density = LocalDensity.current
    val plainText = paragraph.plainText
    val focusRequester = remember(paragraph.id) { FocusRequester() }
    var textLayoutResult by remember(paragraph.id) { mutableStateOf<TextLayoutResult?>(null) }
    var textFieldCoords by remember(paragraph.id) { mutableStateOf<LayoutCoordinates?>(null) }
    var isFocused by remember(paragraph.id) { mutableStateOf(false) }
    var pendingScrollCause by remember(paragraph.id) { mutableStateOf<CursorChangeCause?>(null) }
    var textFieldValue by rememberSaveable(paragraph.id, stateSaver = TextFieldValue.Saver) {
        val initialSel = if (isSelectedBlock && programmaticSelectionRange != null) {
            TextRange(
                programmaticSelectionRange.start.coerceIn(0, plainText.length),
                programmaticSelectionRange.end.coerceIn(0, plainText.length)
            )
        } else {
            TextRange(plainText.length)
        }
        mutableStateOf(TextFieldValue(text = plainText, selection = initialSel))
    }

    // Keep TextFieldValue synced when external domain actions (Undo, Redo, Replace, Case, Paste, Merge) mutate plainText
    if (textFieldValue.text != plainText) {
        val previousLen = textFieldValue.text.length
        val clampedStart = textFieldValue.selection.start.coerceIn(0, plainText.length)
        val clampedEnd = textFieldValue.selection.end.coerceIn(0, plainText.length)
        textFieldValue = textFieldValue.copy(
            text = plainText,
            selection = TextRange(clampedStart, clampedEnd)
        )
        if (isFocused || isSelectedBlock) {
            pendingScrollCause = if (plainText.length < previousLen) {
                CursorChangeCause.DELETION
            } else {
                CursorChangeCause.TYPING
            }
        }
    }

    // Sync programmatic selections, splits, Backspace merges, & keyboard navigation
    LaunchedEffect(selectionCommandEpoch, isSelectedBlock) {
        if (isSelectedBlock && selectionCommandEpoch > 0L && programmaticSelectionRange != null) {
            val s = programmaticSelectionRange.start.coerceIn(0, plainText.length)
            val e = programmaticSelectionRange.end.coerceIn(0, plainText.length)
            val previousLen = textFieldValue.text.length
            textFieldValue = textFieldValue.copy(text = plainText, selection = TextRange(s, e))
            pendingScrollCause = when {
                plainText.length < previousLen -> CursorChangeCause.DELETION
                s == 0 && e == 0 && plainText.isEmpty() -> CursorChangeCause.PARAGRAPH_SPLIT
                s == e && s > 0 && plainText.length > previousLen -> CursorChangeCause.PARAGRAPH_MERGE
                else -> CursorChangeCause.NAVIGATION
            }
            runCatching { focusRequester.requestFocus() }
        }
    }

    // Real-time cursor tracking & smooth auto-scroll whenever active caret, alignment, or layout updates
    LaunchedEffect(
        isSelectedBlock,
        isFocused,
        textFieldValue.text,
        textFieldValue.selection,
        paragraph.alignment,
        paragraph.leftIndentDp,
        paragraph.rightIndentDp,
        paragraph.firstLineIndentDp,
        paragraph.indentLevel,
        textLayoutResult,
        textFieldCoords,
        pendingScrollCause
    ) {
        val layout = textLayoutResult ?: return@LaunchedEffect
        if (!isSelectedBlock && !isFocused) return@LaunchedEffect

        val cause = pendingScrollCause
        cursorController.onCaretMeasured(
            blockId = paragraph.id,
            selection = textFieldValue.selection,
            textLength = textFieldValue.text.length,
            textLayoutResult = layout,
            textFieldCoords = textFieldCoords,
            cause = cause ?: CursorChangeCause.NAVIGATION,
            autoScroll = cause != null
        )
        if (cause != null) {
            pendingScrollCause = null
        }
    }

    val primaryRunFormat = paragraph.runs.firstOrNull()?.format
    val baseFontPt = (primaryRunFormat?.fontSizePt ?: 12f) * zoomScale
    val baseLineHeight = (baseFontPt * 1.32f * paragraph.lineSpacing).sp
    val resolvedFontFamily = DocumentFonts.resolve(primaryRunFormat?.fontFamily ?: DocumentFonts.CALIBRI)

    // Unified available-width and per-alignment geometry calculation (shared with measurement & PDF export)
    val layoutMetrics = ParagraphLayoutEngine.resolveLayout(
        paragraph = paragraph,
        pageWidth = pageWidthUnscaledDp,
        leftMargin = leftMarginUnscaledDp,
        rightMargin = rightMarginUnscaledDp,
        extraWrapLeft = extraWrapLeftDp,
        extraWrapRight = extraWrapRightDp
    )
    val rowStartDp = layoutMetrics.startOffset * zoomScale
    val rowEndDp = layoutMetrics.endPadding * zoomScale
    val resolvedTextAlign = paragraph.alignment.toComposeTextAlign()
    val placeholderTextAlign = paragraph.alignment.toComposePlaceholderTextAlign()

    val textIndent = with(density) {
        if (layoutMetrics.firstLineIndent > 0f || layoutMetrics.restLineIndent > 0f) {
            TextIndent(
                firstLine = (layoutMetrics.firstLineIndent * zoomScale).dp.toSp(),
                restLine = (layoutMetrics.restLineIndent * zoomScale).dp.toSp()
            )
        } else {
            TextIndent.None
        }
    }

    val visualTransformation = remember(paragraph.runs, zoomScale, searchMatches, palette.isDark) {
        RichRunVisualTransformation(
            runs = paragraph.runs,
            zoomScale = zoomScale,
            searchMatches = searchMatches,
            isDarkCanvas = palette.isDark
        )
    }

    val bringIntoViewRequester = remember(paragraph.id) { BringIntoViewRequester() }
    LaunchedEffect(isTocJumpHighlighted, highlightEpoch) {
        if (isTocJumpHighlighted && highlightEpoch > 0L) {
            bringIntoViewRequester.bringIntoView()
        }
    }

    val tocFlashColor by animateColorAsState(
        targetValue = if (isTocJumpHighlighted) {
            if (palette.isDark) Color(0x553B82F6) else Color(0x522B7CD3)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = if (isTocJumpHighlighted) 160 else 900),
        label = "toc_jump_highlight"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .background(tocFlashColor, RoundedCornerShape(4.dp))
            .padding(
                start = rowStartDp.dp,
                end = rowEndDp.dp,
                top = (paragraph.spaceBeforeDp * zoomScale).dp,
                bottom = (paragraph.spaceAfterDp * zoomScale).dp
            ),
        verticalAlignment = Alignment.Top
    ) {
        // Quote Accent Bar
        if (paragraph.styleType == ParagraphStyleType.QUOTE) {
            Box(
                modifier = Modifier
                    .padding(end = (8f * zoomScale).dp, top = 2.dp)
                    .width(3.dp)
                    .height((baseFontPt * 1.6f).dp)
                    .background(quoteAccentColor.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            )
        }

        // Bullet or Numbered List Marker
        if (paragraph.listType != ListStyleType.NONE) {
            val marker = when (paragraph.listType) {
                ListStyleType.BULLET -> "•"
                ListStyleType.NUMBERED -> "${listIndex ?: 1}."
                ListStyleType.NONE -> ""
            }
            Text(
                text = marker,
                color = palette.paperInkPrimary,
                fontSize = baseFontPt.sp,
                lineHeight = baseLineHeight,
                fontFamily = DocumentFonts.resolve(primaryRunFormat?.fontFamily ?: DocumentFonts.CALIBRI),
                modifier = Modifier.padding(start = (6f * zoomScale).dp, end = (7f * zoomScale).dp)
            )
        }

        val activeLineHighlightColor = palette.ribbonActiveBg.copy(
            alpha = if (palette.isDark) 0.16f else 0.22f
        )

        BasicTextField(
            value = textFieldValue,
            onValueChange = { incoming ->
                // Intercept Enter key to split cleanly into a new domain ParagraphBlock
                val newlineIdx = incoming.text.indexOf('\n')
                if (newlineIdx >= 0 && !plainText.contains('\n')) {
                    pendingScrollCause = CursorChangeCause.PARAGRAPH_SPLIT
                    onSplitAt(newlineIdx)
                } else {
                    val cause = CursorAutoScrollCalculator.classifyEditCause(
                        previousText = textFieldValue.text,
                        newText = incoming.text,
                        previousSelection = textFieldValue.selection,
                        newSelection = incoming.selection
                    )
                    val textChanged = incoming.text != textFieldValue.text
                    val selectionChanged = incoming.selection != textFieldValue.selection
                    pendingScrollCause = cause
                    textFieldValue = incoming
                    if (textChanged) {
                        onTextChange(incoming.text, incoming.selection)
                    } else if (selectionChanged || !isSelectedBlock) {
                        onSelectionChange(incoming.selection)
                    }
                }
            },
            visualTransformation = visualTransformation,
            textStyle = TextStyle(
                fontFamily = resolvedFontFamily,
                fontSize = baseFontPt.sp,
                lineHeight = baseLineHeight,
                fontWeight = if (plainText.isEmpty() && primaryRunFormat?.isBold == true) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (plainText.isEmpty() && primaryRunFormat?.isItalic == true) FontStyle.Italic else FontStyle.Normal,
                fontSynthesis = FontSynthesis.All,
                color = adaptInkColorForNightCanvas(
                    primaryRunFormat?.textColorArgb ?: 0xFF1A1C20L,
                    palette.isDark
                ),
                textAlign = resolvedTextAlign,
                textIndent = textIndent
            ),
            onTextLayout = { layout ->
                textLayoutResult = layout
                cursorController.registerParagraphLineCount(paragraph.id, layout.lineCount)
            },
            cursorBrush = SolidColor(palette.cursorColor),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            // Subtle active editing line band aligned to exact tracked caret line
                            val layout = textLayoutResult
                            if ((isFocused || isSelectedBlock) && layout != null && layout.lineCount > 0) {
                                val safeOffset = textFieldValue.selection.end
                                    .coerceIn(0, layout.layoutInput.text.length)
                                val lineIdx = layout.getLineForOffset(safeOffset)
                                    .coerceIn(0, layout.lineCount - 1)
                                val topY = layout.getLineTop(lineIdx)
                                val bottomY = layout.getLineBottom(lineIdx)
                                drawRect(
                                    color = activeLineHighlightColor,
                                    topLeft = Offset(0f, topY),
                                    size = Size(size.width, (bottomY - topY).coerceAtLeast(1f))
                                )
                            }
                        }
                ) {
                    if (plainText.isEmpty() && showEmptyPlaceholder) {
                        Text(
                            text = if (paragraph.styleType == ParagraphStyleType.HEADING_1) {
                                "Escribe un título..."
                            } else {
                                "Escribe aquí..."
                            },
                            style = TextStyle(
                                fontFamily = resolvedFontFamily,
                                fontSize = baseFontPt.sp,
                                lineHeight = baseLineHeight,
                                color = if (palette.isDark) Color(0xFF6B778C) else Color(0xFFB0B7C3),
                                textAlign = placeholderTextAlign,
                                textIndent = textIndent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    innerTextField()
                }
            },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onGloballyPositioned { coords -> textFieldCoords = coords }
                .onPreviewKeyEvent { keyEvent ->
                    // Intercept Backspace at offset 0 to merge cleanly with previous paragraph & auto-scroll up
                    if (
                        keyEvent.type == KeyEventType.KeyDown &&
                        keyEvent.key == Key.Backspace &&
                        textFieldValue.selection.collapsed &&
                        textFieldValue.selection.start == 0
                    ) {
                        onMergeWithPrevious()
                        true
                    } else {
                        false
                    }
                }
                .paragraphQuickGestures(
                    blockId = paragraph.id,
                    onDoubleTap = { tapPos ->
                        val offset = textLayoutResult?.getOffsetForPosition(tapPos)
                            ?: textFieldValue.selection.start
                        onDoubleTapWord(offset)
                    },
                    onTripleTap = onTripleTapParagraph,
                    onLongPress = { pressPos ->
                        val offset = textLayoutResult?.getOffsetForPosition(pressPos)
                            ?: textFieldValue.selection.start
                        onLongPressContext(offset)
                    }
                )
                .onFocusChanged { focusState ->
                    val gainedFocus = focusState.isFocused && !isFocused
                    isFocused = focusState.isFocused
                    if (gainedFocus && !isSelectedBlock) {
                        pendingScrollCause = CursorChangeCause.NAVIGATION
                        onSelectionChange(textFieldValue.selection)
                    }
                }
                .testTag("paragraph_${paragraph.id}")
        )
    }
}

private fun computeNumberedListIndices(blocks: List<DocumentBlock>): Map<String, Int> {
    val result = mutableMapOf<String, Int>()
    var counter = 0
    for (block in blocks) {
        if (block is ParagraphBlock && block.listType == ListStyleType.NUMBERED) {
            counter++
            result[block.id] = counter
        } else if (block !is PageBreakBlock) {
            counter = 0
        }
    }
    return result
}
