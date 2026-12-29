package com.example.presentation.responsive

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.DocumentModel
import com.example.domain.model.DocumentPage
import com.example.domain.model.DocumentStats
import com.example.domain.model.DocumentSummary
import com.example.domain.model.ImageBlock
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableBlock
import com.example.domain.model.TableOfContentsBlock
import com.example.presentation.state.TabletSidePanelTab
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBluePrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class OutlineEntry(
    val blockId: String,
    val title: String,
    val subtitle: String,
    val indentLevel: Int,
    val kind: OutlineKind
)

private enum class OutlineKind {
    TOC,
    HEADING_1,
    HEADING_2,
    TABLE,
    IMAGE
}

/**
 * Adaptive Tablet Side Panel shown beside the Document Canvas on wide / landscape tablet screens.
 * Provides instant navigation across Document Outline + Page Jumps and Local Recent Files without
 * leaving the active editing session or losing cursor state.
 */
@Composable
fun TabletWorkspaceSidePanel(
    widthDp: Dp,
    activeTab: TabletSidePanelTab,
    document: DocumentModel,
    pages: List<DocumentPage>,
    stats: DocumentStats,
    currentPageNumber: Int,
    activeBlockId: String?,
    recentDocuments: List<DocumentSummary>,
    onSelectTab: (TabletSidePanelTab) -> Unit,
    onJumpToBlock: (String) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onOpenDocument: (String) -> Unit,
    onNewDocument: () -> Unit,
    onClosePanel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current

    val outlineEntries = remember(document.blocks) {
        buildList {
            var tableIndex = 0
            var imageIndex = 0
            document.blocks.forEach { block ->
                when (block) {
                    is ParagraphBlock -> {
                        val txt = block.plainText.trim()
                        if (txt.isNotEmpty()) {
                            when (block.styleType) {
                                ParagraphStyleType.HEADING_1 -> add(
                                    OutlineEntry(block.id, txt, "Título 1", 0, OutlineKind.HEADING_1)
                                )
                                ParagraphStyleType.HEADING_2 -> add(
                                    OutlineEntry(block.id, txt, "Título 2", 1, OutlineKind.HEADING_2)
                                )
                                ParagraphStyleType.HEADING_3 -> add(
                                    OutlineEntry(block.id, txt, "Título 3", 2, OutlineKind.HEADING_2)
                                )
                                ParagraphStyleType.HEADING_4 -> add(
                                    OutlineEntry(block.id, txt, "Título 4", 2, OutlineKind.HEADING_2)
                                )
                                ParagraphStyleType.HEADING_5 -> add(
                                    OutlineEntry(block.id, txt, "Título 5", 2, OutlineKind.HEADING_2)
                                )
                                else -> Unit
                            }
                        }
                    }
                    is TableBlock -> {
                        tableIndex++
                        val label = block.caption.ifBlank { "Tabla $tableIndex (${block.rows.size}×${block.columnCount})" }
                        add(OutlineEntry(block.id, label, "${block.rows.size} filas · ${block.columnCount} col.", 1, OutlineKind.TABLE))
                    }
                    is TableOfContentsBlock -> {
                        val subtitle = if (block.isOutdated) {
                            "${block.entries.size} entradas · Desactualizada"
                        } else {
                            "${block.entries.size} entradas · Índice automático"
                        }
                        add(OutlineEntry(block.id, block.title, subtitle, 0, OutlineKind.TOC))
                    }
                    is ImageBlock -> {
                        imageIndex++
                        val label = block.caption.ifBlank { "Imagen $imageIndex" }
                        add(OutlineEntry(block.id, label, block.wrapMode.labelEs, 1, OutlineKind.IMAGE))
                    }
                    else -> Unit
                }
            }
        }
    }

    Row(
        modifier = modifier
            .width(widthDp)
            .fillMaxHeight()
            .background(palette.ribbonSurface)
            .testTag("tablet_workspace_side_panel")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            // Side Panel Tab Switcher Header (Esquema | Archivos + Close)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.ribbonSurfaceElevated)
                    .padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TabletSidePanelTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) palette.ribbonActiveBg else palette.ribbonSurface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) palette.ribbonActiveBorder else palette.ribbonBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectTab(tab) }
                                .testTag("side_panel_tab_${tab.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (tab == TabletSidePanelTab.OUTLINE) {
                                        Icons.AutoMirrored.Filled.FormatListBulleted
                                    } else {
                                        Icons.Filled.FolderOpen
                                    },
                                    contentDescription = stringResource(
                                        if (tab == TabletSidePanelTab.OUTLINE) {
                                            R.string.cd_side_panel_outline
                                        } else {
                                            R.string.cd_side_panel_files
                                        }
                                    ),
                                    tint = if (selected) palette.ribbonAccentText else palette.ribbonIconMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = tab.labelEs,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) palette.ribbonAccentText else palette.ribbonIconDefault,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onClosePanel,
                    modifier = Modifier.testTag("close_tablet_side_panel")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_toggle_side_panel),
                        tint = palette.ribbonIconMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            HorizontalDivider(color = palette.ribbonBorder, thickness = 1.dp)

            when (activeTab) {
                TabletSidePanelTab.OUTLINE -> {
                    OutlineAndPagesPane(
                        document = document,
                        pages = pages,
                        stats = stats,
                        currentPageNumber = currentPageNumber,
                        activeBlockId = activeBlockId,
                        outlineEntries = outlineEntries,
                        onJumpToBlock = onJumpToBlock,
                        onJumpToPage = onJumpToPage,
                        modifier = Modifier.weight(1f)
                    )
                }
                TabletSidePanelTab.FILES -> {
                    RecentFilesSidePane(
                        currentDocumentId = document.id,
                        recentDocuments = recentDocuments,
                        onOpenDocument = onOpenDocument,
                        onNewDocument = onNewDocument,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        VerticalDivider(thickness = 1.dp, color = palette.ribbonBorder)
    }
}

@Composable
private fun OutlineAndPagesPane(
    document: DocumentModel,
    pages: List<DocumentPage>,
    stats: DocumentStats,
    currentPageNumber: Int,
    activeBlockId: String?,
    outlineEntries: List<OutlineEntry>,
    onJumpToBlock: (String) -> Unit,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val setup = document.pageSetup

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Live Canvas & Page Format Summary Card
        item(key = "canvas_summary") {
            Surface(
                color = palette.ribbonSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.ribbonBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "HOJA Y FORMATO",
                        color = palette.ribbonAccentText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )
                    Text(
                        text = "${setup.pageSize.shortLabelEs} · ${setup.orientation.labelEs}",
                        color = palette.ribbonIconDefault,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${setup.pageSize.dimensionsSubtitleEs} · ${stats.wordCount} pal. · ${stats.readingTimeMinutes} min",
                        color = palette.ribbonIconMuted,
                        fontSize = 11.sp,
                        maxLines = 2
                    )
                }
            }
        }

        // Quick Page Jump Strip
        if (pages.isNotEmpty()) {
            item(key = "pages_header") {
                Text(
                    text = "PÁGINAS (${pages.size})",
                    color = palette.ribbonIconMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                )
            }
            item(key = "pages_chips") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    pages.chunked(4).forEach { rowPages ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowPages.forEach { page ->
                                val isCurrent = page.pageNumber == currentPageNumber
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (isCurrent) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCurrent) palette.ribbonActiveBorder else palette.ribbonBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable { onJumpToPage(page.pageNumber) }
                                        .testTag("side_panel_page_${page.pageNumber}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "P${page.pageNumber}",
                                            color = if (isCurrent) palette.ribbonAccentText else palette.ribbonIconDefault,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            repeat(4 - rowPages.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Document Outline (Headings, Tables, Images)
        item(key = "outline_header") {
            Text(
                text = "ESQUEMA DEL DOCUMENTO",
                color = palette.ribbonIconMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
            )
        }

        if (outlineEntries.isEmpty()) {
            item(key = "outline_empty") {
                Text(
                    text = "Aplica estilos Título 1 o Título 2, o inserta tablas e imágenes para navegar por el esquema.",
                    color = palette.ribbonIconMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                )
            }
        } else {
            items(outlineEntries, key = { "outline_${it.blockId}" }) { entry ->
                val isSelected = entry.blockId == activeBlockId
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) palette.ribbonActiveBorder else palette.ribbonBorder.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (entry.indentLevel * 10).dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onJumpToBlock(entry.blockId) }
                        .testTag("outline_item_${entry.blockId}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 9.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        val icon = when (entry.kind) {
                            OutlineKind.TOC -> Icons.AutoMirrored.Filled.FormatListBulleted
                            OutlineKind.TABLE -> Icons.Filled.TableChart
                            OutlineKind.IMAGE -> Icons.Filled.Image
                            else -> Icons.Filled.Description
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) palette.ribbonAccentText else palette.ribbonIconMuted,
                            modifier = Modifier.size(15.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                color = if (isSelected) palette.ribbonAccentText else palette.ribbonIconDefault,
                                fontSize = if (entry.kind == OutlineKind.HEADING_1) 12.5.sp else 11.5.sp,
                                fontWeight = if (entry.kind == OutlineKind.HEADING_1 || isSelected) {
                                    FontWeight.SemiBold
                                } else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = entry.subtitle,
                                color = palette.ribbonIconMuted,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentFilesSidePane(
    currentDocumentId: String,
    recentDocuments: List<DocumentSummary>,
    onOpenDocument: (String) -> Unit,
    onNewDocument: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val dateFormat = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "new_doc_quick") {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = WordBluePrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(9.dp))
                    .clickable(onClick = onNewDocument)
                    .testTag("side_panel_new_document")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Nuevo documento",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        item(key = "recent_files_header") {
            Text(
                text = "DOCUMENTOS LOCALES (${recentDocuments.size})",
                color = palette.ribbonIconMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
            )
        }

        items(recentDocuments, key = { "side_doc_${it.id}" }) { doc ->
            val isCurrent = doc.id == currentDocumentId
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isCurrent) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
                border = BorderStroke(
                    1.dp,
                    if (isCurrent) palette.ribbonActiveBorder else palette.ribbonBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (!isCurrent) onOpenDocument(doc.id)
                    }
                    .testTag("side_panel_doc_${doc.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = null,
                        tint = if (isCurrent) palette.ribbonAccentText else palette.ribbonIconMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = doc.title,
                            color = if (isCurrent) palette.ribbonAccentText else palette.ribbonIconDefault,
                            fontSize = 12.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${dateFormat.format(Date(doc.updatedAt))} · ${doc.wordCount} pal.",
                            color = palette.ribbonIconMuted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (doc.isPinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Fijado",
                            tint = palette.ribbonAccentText,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}
