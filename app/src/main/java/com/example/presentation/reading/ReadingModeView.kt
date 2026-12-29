package com.example.presentation.reading

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.engine.ParagraphLayoutEngine
import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentBlock
import com.example.domain.model.DocumentPage
import com.example.domain.model.ImageBlock
import com.example.domain.model.ListStyleType
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderLineType
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableOfContentsBlock
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextScript
import com.example.domain.model.TocEntry
import com.example.domain.model.TocLeaderStyle
import com.example.presentation.components.DocumentImageVisual
import com.example.presentation.components.toComposeTextAlign
import com.example.presentation.responsive.ResponsiveLayoutMetrics
import com.example.presentation.state.EditorUiState
import com.example.presentation.state.ReadingNavigationMode
import com.example.presentation.state.ReadingThemePreset
import com.example.ui.theme.DocumentFonts
import com.example.ui.theme.WordBluePrimary
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Floating distraction-free pill shown during Focus Mode so the user always sees live word count
 * and can exit back to the full Ribbon/Ruler editor with one tap.
 */
@Composable
fun FocusModeFloatingBar(
    documentTitle: String,
    wordCount: Int,
    isDarkMode: Boolean,
    isDictating: Boolean,
    onToggleDictation: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onExitFocusMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xE81C222D),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color(0xFF3A465C)),
        shadowElevation = 8.dp,
        modifier = modifier
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("focus_mode_floating_bar")
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CenterFocusStrong,
                contentDescription = null,
                tint = Color(0xFF7CB4FF),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "${documentTitle.removeSuffix(".docx")} · $wordCount palabras",
                color = Color(0xFFE5EAF3),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .widthIn(max = 140.dp)
            )
            IconButton(
                onClick = onToggleDictation,
                modifier = Modifier.testTag("focus_voice_dictation_button")
            ) {
                Icon(
                    imageVector = if (isDictating) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = stringResource(
                        if (isDictating) R.string.cd_stop_dictation else R.string.cd_voice_dictation
                    ),
                    tint = if (isDictating) Color(0xFFFF6B6B) else Color(0xFFD5E3FA),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onToggleDarkMode,
                modifier = Modifier.testTag("focus_dark_mode_toggle")
            ) {
                Icon(
                    imageVector = if (isDarkMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = stringResource(R.string.cd_toggle_dark_mode),
                    tint = if (isDarkMode) Color(0xFFFFD56B) else Color(0xFFD5E3FA),
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(WordBluePrimary)
                    .clickable(onClick = onExitFocusMode)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("exit_focus_mode_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Salir",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Dedicated Read-Only Reading Mode optimized for comfortable long-form document review.
 * - Strictly locks text & table editing to prevent accidental modifications.
 * - Supports both Paged navigation (HorizontalPager) and Continuous scrolling.
 * - Supports live text scaling (A- / A+) and Paper / Sepia / Night reading themes.
 */
@Composable
fun ReadingModeView(
    uiState: EditorUiState,
    onSelectNavMode: (ReadingNavigationMode) -> Unit,
    onSelectTheme: (ReadingThemePreset) -> Unit,
    onStepTextScale: (Float) -> Unit,
    onResetTextScale: () -> Unit,
    onExportPdf: () -> Unit,
    onExitReadingMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = uiState.readingTheme
    val chromeBg = Color(theme.chromeArgb)
    val paperBg = Color(theme.paperArgb)
    val inkColor = Color(theme.inkArgb)
    val isNight = theme == ReadingThemePreset.NIGHT
    val mutedInk = inkColor.copy(alpha = 0.65f)
    val accentColor = if (isNight) Color(0xFF7CB4FF) else Color(uiState.document.pageSetup.themePreset.primaryHeadingArgb)

    val listNumberMap = remember(uiState.document.blocks) {
        computeReadOnlyListIndices(uiState.document.blocks)
    }
    val scope = rememberCoroutineScope()
    val pages = uiState.pages.ifEmpty {
        listOf(DocumentPage(1, 1, uiState.document.blocks))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(chromeBg)
            .testTag("reading_mode_root")
    ) {
        // Minimal Reading Mode Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = uiState.document.title.removeSuffix(".docx"),
                    color = inkColor,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "Solo lectura · ${uiState.stats.wordCount} palabras · ${uiState.stats.readingTimeMinutes} min",
                        color = mutedInk,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onExportPdf,
                    modifier = Modifier.testTag("reading_export_pdf")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = stringResource(R.string.cd_export_pdf),
                        tint = inkColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                FilledTonalButton(
                    onClick = onExitReadingMode,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = WordBluePrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("exit_reading_mode_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Editar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = inkColor.copy(alpha = 0.12f))

        // Main Read-Only Document Area (Adaptive 2-Page Tablet Landscape Spread, Single Paged, or Continuous)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val metrics = ResponsiveLayoutMetrics.compute(maxWidth.value, maxHeight.value)
            val useTwoPageSpread = metrics.useReadingTwoPageSpread && pages.size >= 2

            if (uiState.readingNavMode == ReadingNavigationMode.PAGED) {
                val spreads = remember(pages, useTwoPageSpread) {
                    if (useTwoPageSpread) pages.chunked(2) else pages.map { listOf(it) }
                }
                val pagerState = rememberPagerState(pageCount = { spreads.size.coerceAtLeast(1) })
                val jumpToTocEntryPaged: (TocEntry) -> Unit = { entry ->
                    val spreadIndex = spreads.indexOfFirst { spread ->
                        spread.any { p -> p.blocks.any { it.id == entry.id } }
                    }.takeIf { it >= 0 }
                        ?: spreads.indexOfFirst { spread ->
                            spread.any { p -> p.pageNumber == entry.pageNumber }
                        }.coerceAtLeast(0)
                    scope.launch {
                        pagerState.animateScrollToPage(spreadIndex.coerceIn(0, spreads.lastIndex.coerceAtLeast(0)))
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("reading_mode_pager"),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        pageSpacing = 14.dp
                    ) { spreadIdx ->
                        val spreadPages = spreads[spreadIdx]
                        if (useTwoPageSpread) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("reading_two_page_spread"),
                                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.Top
                            ) {
                                spreadPages.forEach { page ->
                                    Surface(
                                        color = paperBg,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .widthIn(max = 560.dp)
                                            .shadow(4.dp, RoundedCornerShape(8.dp))
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .verticalScroll(rememberScrollState())
                                                .padding(horizontal = 24.dp, vertical = 22.dp)
                                        ) {
                                            ReadOnlyBlocksList(
                                                blocks = page.blocks,
                                                textScale = uiState.readingTextScale,
                                                inkColor = inkColor,
                                                accentColor = accentColor,
                                                isNight = isNight,
                                                listNumberMap = listNumberMap,
                                                onTocEntryClick = jumpToTocEntryPaged
                                            )
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Text(
                                                text = "Página ${page.pageNumber} de ${page.totalPages}",
                                                color = mutedInk,
                                                fontSize = 11.sp,
                                                modifier = Modifier.align(Alignment.End)
                                            )
                                        }
                                    }
                                }
                                if (spreadPages.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        } else {
                            val page = spreadPages.first()
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Surface(
                                    color = paperBg,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = metrics.readingMaxPageWidthDp)
                                        .shadow(4.dp, RoundedCornerShape(8.dp))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                            .padding(horizontal = 24.dp, vertical = 24.dp)
                                    ) {
                                        ReadOnlyBlocksList(
                                            blocks = page.blocks,
                                            textScale = uiState.readingTextScale,
                                            inkColor = inkColor,
                                            accentColor = accentColor,
                                            isNight = isNight,
                                            listNumberMap = listNumberMap,
                                            onTocEntryClick = jumpToTocEntryPaged
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = "Página ${page.pageNumber} de ${page.totalPages}",
                                            color = mutedInk,
                                            fontSize = 11.sp,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Page stepper bar
                    val currentSpread = spreads.getOrNull(pagerState.currentPage).orEmpty()
                    val pageCounterLabel = if (currentSpread.size == 2) {
                        "Páginas ${currentSpread.first().pageNumber}-${currentSpread.last().pageNumber} de ${pages.size}"
                    } else {
                        val pageNum = currentSpread.firstOrNull()?.pageNumber ?: 1
                        "Página $pageNum de ${pages.size}"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                                }
                            },
                            enabled = pagerState.currentPage > 0,
                            modifier = Modifier.testTag("reading_prev_page")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.cd_previous_page),
                                tint = if (pagerState.currentPage > 0) inkColor else mutedInk.copy(alpha = 0.4f)
                            )
                        }
                        Text(
                            text = pageCounterLabel,
                            color = inkColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                        IconButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(spreads.lastIndex))
                                }
                            },
                            enabled = pagerState.currentPage < spreads.lastIndex,
                            modifier = Modifier.testTag("reading_next_page")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.cd_next_page),
                                tint = if (pagerState.currentPage < spreads.lastIndex) inkColor else mutedInk.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            } else {
                // Continuous vertical reading flow with adaptive max measure on landscape tablets
                val continuousListState = rememberLazyListState()
                val allBlocks = uiState.document.blocks
                val jumpToTocEntryContinuous: (TocEntry) -> Unit = { entry ->
                    val targetIdx = allBlocks.indexOfFirst { it.id == entry.id }
                        .takeIf { it >= 0 }
                        ?: entry.blockIndex.coerceIn(0, allBlocks.lastIndex.coerceAtLeast(0))
                    scope.launch {
                        continuousListState.animateScrollToItem(targetIdx)
                    }
                }
                LazyColumn(
                    state = continuousListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("reading_mode_continuous"),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    itemsIndexed(
                        items = allBlocks,
                        key = { idx, block -> "read_${block.id}_$idx" }
                    ) { index, block ->
                        val topRadius = if (index == 0) 10.dp else 0.dp
                        val bottomRadius = if (index == allBlocks.lastIndex) 10.dp else 0.dp
                        Surface(
                            color = paperBg,
                            shape = RoundedCornerShape(
                                topStart = topRadius,
                                topEnd = topRadius,
                                bottomStart = bottomRadius,
                                bottomEnd = bottomRadius
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = metrics.readingMaxPageWidthDp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 24.dp,
                                        end = 24.dp,
                                        top = if (index == 0) 24.dp else 0.dp,
                                        bottom = if (index == allBlocks.lastIndex) 24.dp else 0.dp
                                    )
                            ) {
                                ReadOnlyBlocksList(
                                    blocks = listOf(block),
                                    textScale = uiState.readingTextScale,
                                    inkColor = inkColor,
                                    accentColor = accentColor,
                                    isNight = isNight,
                                    listNumberMap = listNumberMap,
                                    onTocEntryClick = jumpToTocEntryContinuous
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = inkColor.copy(alpha = 0.12f))

        // Bottom Reading Preferences Bar (Nav Mode | Text Scale | Reading Theme)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Paged vs Continuous switch
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                val isPaged = uiState.readingNavMode == ReadingNavigationMode.PAGED
                IconButton(
                    onClick = { onSelectNavMode(ReadingNavigationMode.PAGED) },
                    modifier = Modifier.testTag("reading_nav_paged")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ViewCarousel,
                        contentDescription = "Navegación por páginas",
                        tint = if (isPaged) accentColor else mutedInk,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { onSelectNavMode(ReadingNavigationMode.CONTINUOUS) },
                    modifier = Modifier.testTag("reading_nav_continuous")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ViewDay,
                        contentDescription = "Desplazamiento continuo",
                        tint = if (!isPaged) accentColor else mutedInk,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Text Size Adjuster (A- / Auto / A+)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onStepTextScale(-0.10f) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("reading_text_smaller"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("A-", color = inkColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onResetTextScale)
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .testTag("reading_text_auto"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${(uiState.readingTextScale * 100).roundToInt()}%",
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onStepTextScale(0.10f) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("reading_text_larger"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("A+", color = inkColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Reading Theme Swatches (Papel / Sepia / Noche)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ReadingThemePreset.entries.forEach { preset ->
                    val selected = preset == theme
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { onSelectTheme(preset) }
                            .padding(4.dp)
                            .testTag("reading_theme_${preset.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(preset.paperArgb))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) accentColor else mutedInk.copy(alpha = 0.5f),
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadOnlyBlocksList(
    blocks: List<DocumentBlock>,
    textScale: Float,
    inkColor: Color,
    accentColor: Color,
    isNight: Boolean,
    listNumberMap: Map<String, Int>,
    onTocEntryClick: (TocEntry) -> Unit = {}
) {
    blocks.forEach { block ->
        when (block) {
            is ParagraphBlock -> ReadOnlyParagraph(
                paragraph = block,
                textScale = textScale,
                inkColor = inkColor,
                accentColor = accentColor,
                isNight = isNight,
                listIndex = listNumberMap[block.id]
            )
            is TableBlock -> ReadOnlyTableBlock(
                table = block,
                textScale = textScale,
                inkColor = inkColor,
                isNight = isNight
            )
            is DividerBlock -> HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                thickness = 1.dp,
                color = accentColor.copy(alpha = 0.35f)
            )
            is ImageBlock -> {
                val align = when (block.alignment) {
                    TextAlignment.LEFT -> Alignment.CenterStart
                    TextAlignment.RIGHT -> Alignment.CenterEnd
                    else -> Alignment.Center
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = align
                ) {
                    DocumentImageVisual(
                        image = block,
                        zoomScale = textScale.coerceIn(0.85f, 1.25f)
                    )
                }
            }
            is PageBreakBlock -> HorizontalDivider(
                modifier = Modifier.padding(vertical = 14.dp),
                thickness = 1.dp,
                color = inkColor.copy(alpha = 0.16f)
            )
            is TableOfContentsBlock -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = block.title,
                        color = accentColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = (15f * textScale).sp
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = accentColor.copy(alpha = 0.35f)
                    )
                    block.entries.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onTocEntryClick(entry) }
                                .padding(
                                    start = ((entry.level - 1).coerceIn(0, 4) * 14).dp,
                                    top = 4.dp,
                                    bottom = 4.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.title,
                                color = inkColor,
                                fontWeight = if (entry.level == 1) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = (12.5f * textScale).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (block.leaderStyle != TocLeaderStyle.NONE) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Canvas(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(10.dp)
                                ) {
                                    val effect = when (block.leaderStyle) {
                                        TocLeaderStyle.DOTS -> PathEffect.dashPathEffect(floatArrayOf(2f, 5f), 0f)
                                        TocLeaderStyle.DASHES -> PathEffect.dashPathEffect(floatArrayOf(7f, 4f), 0f)
                                        TocLeaderStyle.NONE -> null
                                    }
                                    if (size.width > 8f) {
                                        drawLine(
                                            color = inkColor.copy(alpha = 0.35f),
                                            start = Offset(0f, size.height * 0.72f),
                                            end = Offset(size.width, size.height * 0.72f),
                                            strokeWidth = 1.4f,
                                            pathEffect = effect
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            Text(
                                text = "${entry.pageNumber}",
                                color = if (entry.level == 1) accentColor else inkColor.copy(alpha = 0.78f),
                                fontWeight = if (entry.level == 1) FontWeight.Bold else FontWeight.Medium,
                                fontSize = (12f * textScale).sp,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadOnlyParagraph(
    paragraph: ParagraphBlock,
    textScale: Float,
    inkColor: Color,
    accentColor: Color,
    isNight: Boolean,
    listIndex: Int?
) {
    if (paragraph.plainText.isEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        return
    }
    val density = LocalDensity.current
    val primaryFmt = paragraph.runs.firstOrNull()?.format
    val baseFontPt = (primaryFmt?.fontSizePt ?: 12f) * textScale
    val baseLineHeight = (baseFontPt * 1.42f * paragraph.lineSpacing).sp

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val layoutMetrics = ParagraphLayoutEngine.resolveLayout(
            paragraph = paragraph,
            pageWidth = maxWidth.value.coerceAtLeast(ParagraphLayoutEngine.MIN_USABLE_WIDTH),
            leftMargin = 0f,
            rightMargin = 0f
        )
        val rowStartDp = layoutMetrics.startOffset
        val rowEndDp = layoutMetrics.endPadding

        val textIndent = with(density) {
            if (layoutMetrics.firstLineIndent > 0f || layoutMetrics.restLineIndent > 0f) {
                TextIndent(
                    firstLine = layoutMetrics.firstLineIndent.dp.toSp(),
                    restLine = layoutMetrics.restLineIndent.dp.toSp()
                )
            } else {
                TextIndent.None
            }
        }

    val styledText: AnnotatedString = remember(paragraph.runs, textScale, isNight, inkColor, accentColor) {
        buildAnnotatedString {
            for (run in paragraph.runs) {
                val fmt = run.format
                val resolvedColor = when {
                    isNight && fmt.textColorArgb == 0xFF1A1C20L -> inkColor
                    isNight && (paragraph.styleType == ParagraphStyleType.HEADING_1 || paragraph.styleType == ParagraphStyleType.HEADING_2) -> accentColor
                    isNight -> inkColor
                    else -> Color(fmt.textColorArgb)
                }
                val decorations = buildList {
                    if (fmt.isUnderline) add(TextDecoration.Underline)
                    if (fmt.isStrikethrough) add(TextDecoration.LineThrough)
                }
                val shift = when (fmt.script) {
                    TextScript.SUBSCRIPT -> BaselineShift.Subscript
                    TextScript.SUPERSCRIPT -> BaselineShift.Superscript
                    TextScript.NONE -> null
                }
                val scriptScale = if (fmt.script != TextScript.NONE) 0.76f else 1f
                pushStyle(
                    SpanStyle(
                        fontFamily = DocumentFonts.resolve(fmt.fontFamily),
                        fontSize = (fmt.fontSizePt * textScale * scriptScale).sp,
                        fontWeight = if (fmt.isBold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (fmt.isItalic) FontStyle.Italic else FontStyle.Normal,
                        fontSynthesis = FontSynthesis.All,
                        textDecoration = if (decorations.isEmpty()) TextDecoration.None else TextDecoration.combine(decorations),
                        color = resolvedColor,
                        background = fmt.highlightColorArgb?.let {
                            if (isNight) Color(it).copy(alpha = 0.35f) else Color(it)
                        } ?: Color.Unspecified,
                        baselineShift = shift,
                        letterSpacing = (fmt.letterSpacingSp * textScale).sp
                    )
                )
                append(run.text)
                pop()
            }
        }
    }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = rowStartDp.dp,
                    end = rowEndDp.dp,
                    top = (paragraph.spaceBeforeDp * 1.05f).dp,
                    bottom = (paragraph.spaceAfterDp * 1.15f).dp
                ),
            verticalAlignment = Alignment.Top
        ) {
            if (paragraph.styleType == ParagraphStyleType.QUOTE) {
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp, top = 3.dp)
                        .width(3.dp)
                        .height((baseFontPt * 1.65f).dp)
                        .background(accentColor.copy(alpha = 0.75f), RoundedCornerShape(2.dp))
                )
            }
            if (paragraph.listType != ListStyleType.NONE) {
                val marker = if (paragraph.listType == ListStyleType.BULLET) "•" else "${listIndex ?: 1}."
                Text(
                    text = marker,
                    color = inkColor,
                    fontSize = baseFontPt.sp,
                    lineHeight = baseLineHeight,
                    modifier = Modifier.padding(start = 6.dp, end = 8.dp)
                )
            }
            Text(
                text = styledText,
                style = TextStyle(
                    lineHeight = baseLineHeight,
                    textAlign = paragraph.alignment.toComposeTextAlign(),
                    textIndent = textIndent
                ),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ReadOnlyTableBlock(
    table: TableBlock,
    textScale: Float,
    inkColor: Color,
    isNight: Boolean
) {
    val colCount = table.columnCount.coerceAtLeast(1)
    val rowCount = table.rows.size
    if (rowCount == 0) return

    val weights = table.resolvedColumnWeights
    val totalWeight = weights.sum().coerceAtLeast(1f)
    val borderColor = if (isNight) Color(0xFF4C566A) else Color(table.borders.colorArgb)
    val borderWidthDp = table.borders.widthDp.dp

    data class ReadCellPlacement(
        val r: Int,
        val c: Int,
        val rowSpan: Int,
        val colSpan: Int,
        val isHeaderRow: Boolean,
        val cell: com.example.domain.model.TableCellModel
    )

    val placements = remember(table) {
        buildList {
            table.rows.forEachIndexed { rIdx, row ->
                row.cells.forEachIndexed { cIdx, cell ->
                    if (!cell.isMergedContinuation) {
                        add(
                            ReadCellPlacement(
                                r = rIdx,
                                c = cIdx,
                                rowSpan = cell.rowSpan.coerceIn(1, rowCount - rIdx),
                                colSpan = cell.colSpan.coerceIn(1, colCount - cIdx),
                                isHeaderRow = row.isHeaderRow,
                                cell = cell
                            )
                        )
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        if (table.caption.isNotBlank()) {
            Text(
                text = table.caption,
                color = inkColor,
                fontWeight = FontWeight.Bold,
                fontSize = (12f * textScale).sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 6.dp)
            )
        }

        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (table.borders.style == TableBorderStyle.OUTSIDE_ONLY) {
                        Modifier.border(borderWidthDp, borderColor)
                    } else Modifier
                ),
            content = {
                placements.forEach { p ->
                    val bgColor = when {
                        isNight && p.isHeaderRow -> Color(0xFF283142)
                        isNight && table.bandedRows && p.r % 2 == 1 -> Color(0xFF222833)
                        isNight -> Color.Transparent
                        p.cell.backgroundColorArgb != null -> Color(p.cell.backgroundColorArgb)
                        p.isHeaderRow -> Color(0xFFF2F4F8)
                        table.bandedRows && p.r % 2 == 1 -> Color(0xFFF7F9FC)
                        else -> Color.Transparent
                    }
                    Box(
                        modifier = Modifier
                            .background(bgColor)
                            .drawBehind {
                                if (table.borders.style == TableBorderStyle.ALL_GRID) {
                                    val stroke = borderWidthDp.toPx()
                                    val effect = if (table.borders.lineType == TableBorderLineType.DASHED) {
                                        PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                                    } else null
                                    drawRect(
                                        color = borderColor,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                                            width = stroke,
                                            pathEffect = effect
                                        )
                                    )
                                } else if (table.borders.style == TableBorderStyle.HORIZONTAL_ONLY) {
                                    val stroke = borderWidthDp.toPx()
                                    drawLine(borderColor, Offset(0f, size.height), Offset(size.width, size.height), stroke)
                                    if (p.r == 0) {
                                        drawLine(borderColor, Offset(0f, 0f), Offset(size.width, 0f), stroke)
                                    }
                                }
                            }
                            .padding(
                                horizontal = table.cellPadding.horizontalDp.dp,
                                vertical = table.cellPadding.verticalDp.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = p.cell.text,
                            color = if (isNight) inkColor else Color(p.cell.textColorArgb),
                            fontSize = (p.cell.fontSizePt * textScale * 0.92f).sp,
                            fontWeight = if (p.cell.isBold) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (p.cell.isItalic) FontStyle.Italic else FontStyle.Normal,
                            textAlign = p.cell.alignment.toComposeTextAlign(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        ) { measurables, constraints ->
            val totalW = constraints.maxWidth.coerceAtLeast(120)
            val colWidths = IntArray(colCount) { idx ->
                ((weights[idx] / totalWeight) * totalW).roundToInt().coerceAtLeast(24)
            }
            val colX = IntArray(colCount + 1)
            for (c in 0 until colCount) colX[c + 1] = colX[c] + colWidths[c]

            val minRowH = 28.dp.roundToPx()
            val rowHeights = IntArray(rowCount) { minRowH }

            // Measure single-row cells first to determine base row heights
            val firstPass = measurables.mapIndexed { idx, measurable ->
                val p = placements[idx]
                val cellW = (colX[p.c + p.colSpan] - colX[p.c]).coerceAtLeast(24)
                val placeable = measurable.measure(Constraints(minWidth = cellW, maxWidth = cellW))
                if (p.rowSpan == 1) {
                    rowHeights[p.r] = max(rowHeights[p.r], placeable.height)
                }
                placeable
            }
            // Ensure multi-row spans fit cleanly
            placements.forEachIndexed { idx, p ->
                if (p.rowSpan > 1) {
                    val spanH = (0 until p.rowSpan).sumOf { rowHeights[p.r + it] }
                    val needed = firstPass[idx].height
                    if (needed > spanH) {
                        rowHeights[p.r + p.rowSpan - 1] += (needed - spanH)
                    }
                }
            }

            val rowY = IntArray(rowCount + 1)
            for (r in 0 until rowCount) rowY[r + 1] = rowY[r] + rowHeights[r]

            val finalPlaceables = measurables.mapIndexed { idx, measurable ->
                val p = placements[idx]
                val cellW = (colX[p.c + p.colSpan] - colX[p.c]).coerceAtLeast(24)
                val cellH = (rowY[p.r + p.rowSpan] - rowY[p.r]).coerceAtLeast(minRowH)
                measurable.measure(Constraints.fixed(cellW, cellH))
            }

            layout(colX[colCount], rowY[rowCount]) {
                finalPlaceables.forEachIndexed { idx, placeable ->
                    val p = placements[idx]
                    placeable.placeRelative(colX[p.c], rowY[p.r])
                }
            }
        }
    }
}

private fun computeReadOnlyListIndices(blocks: List<DocumentBlock>): Map<String, Int> {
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
