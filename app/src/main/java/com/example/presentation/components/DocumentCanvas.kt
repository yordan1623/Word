package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.command.CommandSource
import com.example.domain.command.EditorCommand
import com.example.domain.command.EditorCommandDispatcher
import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentBlock
import com.example.domain.model.DocumentPage
import com.example.domain.model.ListStyleType
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.PageOrientation
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.SearchMatch
import com.example.domain.model.TableBlock
import com.example.domain.model.ViewLayoutMode
import com.example.presentation.input.EditorGestureContainer
import com.example.presentation.input.paragraphQuickGestures
import com.example.presentation.state.ActiveSelection
import com.example.presentation.state.EditorUiState
import com.example.ui.theme.DocumentFonts
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBlueLight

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
    val tableCallbacks: TableEditorCallbacks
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
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val zoomScale = uiState.zoomPercent / 100f
    val setup = uiState.document.pageSetup
    val listState = rememberLazyListState()
    val hScrollState = rememberScrollState()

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
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.workspaceCanvas)
    ) {
        val showRulersNow = setup.showRulers && !forceHideRulers
        val verticalRulerWidth = if (showRulersNow) 26.dp else 0.dp
        val horizontalRulerHeight = if (showRulersNow) 30.dp else 0.dp
        val viewportWidth = (maxWidth - verticalRulerWidth).coerceAtLeast(200.dp)
        val viewportHeight = (maxHeight - horizontalRulerHeight).coerceAtLeast(240.dp)

        val basePageWidth = when (setup.orientation) {
            PageOrientation.PORTRAIT -> (viewportWidth - 20.dp).coerceAtMost(560.dp)
            PageOrientation.LANDSCAPE -> (viewportWidth - 16.dp).coerceAtMost(740.dp)
        }
        val scaledPageWidth = (basePageWidth * zoomScale).coerceAtLeast(240.dp)
        val needsHorizontalScroll = scaledPageWidth > viewportWidth - 12.dp

        val minPageHeight = when {
            uiState.viewMode == ViewLayoutMode.CONTINUOUS_FLOW -> viewportHeight - 24.dp
            setup.orientation == PageOrientation.LANDSCAPE -> scaledPageWidth * 0.72f
            else -> scaledPageWidth / setup.pageSize.aspectRatio
        }.coerceAtLeast(420.dp)

        val rulerGeometry = with(density) {
            val viewportWidthPx = viewportWidth.toPx()
            val pageWidthPx = scaledPageWidth.toPx()
            val pageLeftPx = if (needsHorizontalScroll) {
                12.dp.toPx() - hScrollState.value.toFloat()
            } else {
                ((viewportWidthPx - pageWidthPx) / 2f).coerceAtLeast(10.dp.toPx())
            }
            RulerGeometry(
                pageLeftPx = pageLeftPx,
                pageWidthPx = pageWidthPx,
                pageTopPx = 12.dp.toPx(),
                pageHeightPx = minPageHeight.toPx(),
                zoomScale = zoomScale,
                orientation = setup.orientation
            )
        }

        val listNumberMap = remember(uiState.document.blocks) {
            computeNumberedListIndices(uiState.document.blocks)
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
                                measurementLabel = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(initialVal, basePageWidth.value, setup.orientation)}"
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
                                measurementLabel = "${handle.labelEs}: ${RulerMeasurementFormatter.formatCm(initialVal, basePageWidth.value, setup.orientation)}"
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
                                    viewMode = uiState.viewMode,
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
                                    zoomScale = zoomScale,
                                    activeSelection = uiState.selection,
                                    selectionCommandEpoch = uiState.selectionCommandEpoch,
                                    liveIndentOverride = liveIndentOverride,
                                    searchMatches = uiState.searchMatches,
                                    listNumberMap = listNumberMap,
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
    viewMode: ViewLayoutMode,
    pageWidthDp: Dp,
    minPageHeightDp: Dp,
    leftMarginDp: Dp,
    rightMarginDp: Dp,
    topMarginDp: Dp,
    bottomMarginDp: Dp,
    pageBackgroundColor: Color,
    themeAccentColor: Color,
    zoomScale: Float,
    activeSelection: ActiveSelection,
    selectionCommandEpoch: Long,
    liveIndentOverride: LiveParagraphIndentPreview?,
    searchMatches: List<SearchMatch>,
    listNumberMap: Map<String, Int>,
    callbacks: DocumentCanvasCallbacks
) {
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
            .testTag("document_page_${page.pageNumber}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = leftMarginDp,
                    end = rightMarginDp,
                    top = topMarginDp,
                    bottom = bottomMarginDp
                )
        ) {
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
                        val isBlockSelected = activeSelection.blockId == block.id && activeSelection.cellId == null
                        ParagraphBlockEditor(
                            paragraph = effectiveParagraph,
                            zoomScale = zoomScale,
                            quoteAccentColor = themeAccentColor,
                            listIndex = listNumberMap[block.id],
                            searchMatches = blockMatches,
                            isSelectedBlock = isBlockSelected,
                            programmaticSelectionRange = if (isBlockSelected) {
                                TextRange(activeSelection.startOffset, activeSelection.endOffset)
                            } else null,
                            selectionCommandEpoch = selectionCommandEpoch,
                            onTextChange = { newText, sel ->
                                callbacks.onParagraphTextChanged(block.id, newText, sel)
                            },
                            onSelectionChange = { sel ->
                                callbacks.onParagraphSelectionChanged(block.id, sel)
                            },
                            onSplitAt = { offset ->
                                callbacks.onSplitParagraph(block.id, offset)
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
                    is TableBlock -> {
                        TableBlockEditor(
                            table = block,
                            zoomScale = zoomScale,
                            isTableSelected = activeSelection.blockId == block.id,
                            selectedCellId = activeSelection.cellId,
                            callbacks = callbacks.tableCallbacks
                        )
                    }
                    is DividerBlock -> {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = (10f * zoomScale).dp),
                            thickness = 1.dp,
                            color = themeAccentColor.copy(alpha = 0.35f)
                        )
                    }
                    is PageBreakBlock -> Unit
                }
            }

            // Interactive bottom whitespace tap target to append a fresh paragraph cleanly
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = callbacks.onAppendEmptyParagraph
                    )
            )

            // Subtle Print Layout page footer indicator
            if (viewMode == ViewLayoutMode.PRINT_LAYOUT && page.totalPages > 1) {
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
    }
}

@Composable
private fun ParagraphBlockEditor(
    paragraph: ParagraphBlock,
    zoomScale: Float,
    quoteAccentColor: Color,
    listIndex: Int?,
    searchMatches: List<SearchMatch>,
    isSelectedBlock: Boolean,
    programmaticSelectionRange: TextRange?,
    selectionCommandEpoch: Long,
    onTextChange: (String, TextRange) -> Unit,
    onSelectionChange: (TextRange) -> Unit,
    onSplitAt: (Int) -> Unit,
    onDoubleTapWord: (Int) -> Unit,
    onTripleTapParagraph: () -> Unit,
    onLongPressContext: (Int) -> Unit
) {
    val palette = LocalWordPalette.current
    val density = LocalDensity.current
    val plainText = paragraph.plainText
    val focusRequester = remember(paragraph.id) { FocusRequester() }
    var textLayoutResult by remember(paragraph.id) { mutableStateOf<TextLayoutResult?>(null) }
    var textFieldValue by remember(paragraph.id) {
        mutableStateOf(TextFieldValue(text = plainText, selection = TextRange(plainText.length)))
    }

    // Keep TextFieldValue synced when external domain actions (Undo, Redo, Replace, Case, Paste) mutate plainText
    if (textFieldValue.text != plainText) {
        val clampedStart = textFieldValue.selection.start.coerceIn(0, plainText.length)
        val clampedEnd = textFieldValue.selection.end.coerceIn(0, plainText.length)
        textFieldValue = textFieldValue.copy(
            text = plainText,
            selection = TextRange(clampedStart, clampedEnd)
        )
    }

    // Sync programmatic selections & keyboard navigation (Double-Tap word, Triple-Tap, Ctrl+A, Home/End, Word Jump)
    LaunchedEffect(selectionCommandEpoch, isSelectedBlock) {
        if (isSelectedBlock && selectionCommandEpoch > 0L && programmaticSelectionRange != null) {
            val s = programmaticSelectionRange.start.coerceIn(0, plainText.length)
            val e = programmaticSelectionRange.end.coerceIn(0, plainText.length)
            textFieldValue = textFieldValue.copy(text = plainText, selection = TextRange(s, e))
            runCatching { focusRequester.requestFocus() }
        }
    }

    val primaryRunFormat = paragraph.runs.firstOrNull()?.format
    val baseFontPt = (primaryRunFormat?.fontSizePt ?: 12f) * zoomScale
    val baseLineHeight = (baseFontPt * 1.32f * paragraph.lineSpacing).sp

    val totalLeftIndentDp = (paragraph.indentLevel * 18f) + paragraph.leftIndentDp
    val firstLineDp = paragraph.firstLineIndentDp
    val rowStartDp = if (firstLineDp < 0f) {
        (totalLeftIndentDp + firstLineDp).coerceAtLeast(0f) * zoomScale
    } else {
        totalLeftIndentDp.coerceAtLeast(0f) * zoomScale
    }
    val rowEndDp = paragraph.rightIndentDp.coerceAtLeast(0f) * zoomScale

    val textIndent = with(density) {
        if (firstLineDp >= 0f) {
            TextIndent(firstLine = (firstLineDp * zoomScale).dp.toSp(), restLine = 0.sp)
        } else {
            TextIndent(firstLine = 0.sp, restLine = (-firstLineDp * zoomScale).dp.toSp())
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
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

        BasicTextField(
            value = textFieldValue,
            onValueChange = { incoming ->
                // Intercept Enter key to split cleanly into a new domain ParagraphBlock
                val newlineIdx = incoming.text.indexOf('\n')
                if (newlineIdx >= 0 && !plainText.contains('\n')) {
                    onSplitAt(newlineIdx)
                } else {
                    val textChanged = incoming.text != textFieldValue.text
                    textFieldValue = incoming
                    if (textChanged) {
                        onTextChange(incoming.text, incoming.selection)
                    } else {
                        onSelectionChange(incoming.selection)
                    }
                }
            },
            visualTransformation = visualTransformation,
            textStyle = TextStyle(
                fontFamily = DocumentFonts.resolve(primaryRunFormat?.fontFamily ?: DocumentFonts.CALIBRI),
                fontSize = baseFontPt.sp,
                lineHeight = baseLineHeight,
                color = adaptInkColorForNightCanvas(
                    primaryRunFormat?.textColorArgb ?: 0xFF1A1C20L,
                    palette.isDark
                ),
                textAlign = paragraph.alignment.toComposeTextAlign(),
                textIndent = textIndent
            ),
            onTextLayout = { textLayoutResult = it },
            cursorBrush = SolidColor(palette.cursorColor),
            decorationBox = { innerTextField ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (plainText.isEmpty()) {
                        Text(
                            text = if (paragraph.styleType == ParagraphStyleType.HEADING_1) {
                                "Escribe un título..."
                            } else {
                                "Escribe aquí..."
                            },
                            color = if (palette.isDark) Color(0xFF6B778C) else Color(0xFFB0B7C3),
                            fontSize = baseFontPt.sp,
                            lineHeight = baseLineHeight
                        )
                    }
                    innerTextField()
                }
            },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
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
                    if (focusState.isFocused) {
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
