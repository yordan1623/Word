package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BorderAll
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.TableEngine
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderLineType
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableBorders
import com.example.domain.model.TableCellModel
import com.example.ui.theme.DocumentFonts
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBluePrimary
import kotlin.math.max
import kotlin.math.roundToInt

data class TableEditorCallbacks(
    val onSelectCell: (blockId: String, cellId: String) -> Unit,
    val onCaptionChange: (blockId: String, newCaption: String) -> Unit,
    val onCellTextChange: (blockId: String, rowId: String, cellId: String, newText: String) -> Unit,
    val onInsertRowAbove: (blockId: String) -> Unit,
    val onInsertRowBelow: (blockId: String) -> Unit,
    val onDeleteRow: (blockId: String) -> Unit,
    val onInsertColumnLeft: (blockId: String) -> Unit,
    val onInsertColumnRight: (blockId: String) -> Unit,
    val onDeleteColumn: (blockId: String) -> Unit,
    val onMergeRight: (blockId: String) -> Unit,
    val onMergeDown: (blockId: String) -> Unit,
    val onMergeRange: (blockId: String, firstCellId: String, secondCellId: String) -> Unit,
    val onSplitCell: (blockId: String) -> Unit,
    val onOpenBordersDialog: (blockId: String) -> Unit,
    val onToggleHeaderRow: (blockId: String) -> Unit,
    val onToggleBandedRows: (blockId: String) -> Unit,
    val onAdjustColumnWidth: (blockId: String, delta: Float) -> Unit,
    val onDistributeColumns: (blockId: String) -> Unit,
    val onDeleteTable: (blockId: String) -> Unit
)

private data class VisibleCellPlacement(
    val rowIndex: Int,
    val colIndex: Int,
    val rowSpan: Int,
    val colSpan: Int,
    val rowId: String,
    val isHeaderRow: Boolean,
    val cell: TableCellModel
)

private data class MeasuredTableGeometry(
    val colLefts: IntArray,
    val rowTops: IntArray,
    val placements: List<VisibleCellPlacement>
)

@Composable
fun TableBlockEditor(
    table: TableBlock,
    zoomScale: Float,
    isTableSelected: Boolean,
    selectedCellId: String?,
    callbacks: TableEditorCallbacks,
    modifier: Modifier = Modifier
) {
    // Interactive 2D range-merge mode: tap "Rango" then tap a second cell to merge any rectangle
    var rangeMergeAnchorCellId by remember(table.id, isTableSelected) { mutableStateOf<String?>(null) }

    val activeCellId = selectedCellId?.takeIf { it != "caption" }
    val canMergeRight = remember(table, activeCellId) {
        activeCellId != null && TableEngine.canMergeRight(table, activeCellId)
    }
    val canMergeDown = remember(table, activeCellId) {
        activeCellId != null && TableEngine.canMergeDown(table, activeCellId)
    }
    val canSplit = remember(table, activeCellId) {
        activeCellId != null && TableEngine.canSplitCell(table, activeCellId)
    }

    val visibleCells = remember(table) {
        buildList {
            table.rows.forEachIndexed { r, row ->
                row.cells.forEachIndexed { c, cell ->
                    if (!cell.isMergedContinuation) {
                        add(
                            VisibleCellPlacement(
                                rowIndex = r,
                                colIndex = c,
                                rowSpan = cell.rowSpan.coerceAtLeast(1),
                                colSpan = cell.colSpan.coerceAtLeast(1),
                                rowId = row.id,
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
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = (6f * zoomScale).dp)
            .testTag("table_block_${table.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Contextual Desktop-Class Table Design & Layout Bar when focused
        val palette = LocalWordPalette.current
        AnimatedVisibility(visible = isTableSelected) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = palette.ribbonSurface,
                    border = BorderStroke(1.dp, palette.ribbonActiveBorder.copy(alpha = 0.65f)),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        // Row 1: Structure (Rows & Columns) + Merge/Split
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TableToolChip("+ Fila ↑", Icons.Filled.Add, "table_add_row_above") {
                                callbacks.onInsertRowAbove(table.id)
                            }
                            TableToolChip("+ Fila ↓", Icons.Filled.Add, "table_add_row_below") {
                                callbacks.onInsertRowBelow(table.id)
                            }
                            TableToolChip("- Fila", Icons.Filled.Remove, "table_del_row") {
                                callbacks.onDeleteRow(table.id)
                            }
                            TableToolChip("+ Col ←", Icons.Filled.ViewColumn, "table_add_col_left") {
                                callbacks.onInsertColumnLeft(table.id)
                            }
                            TableToolChip("+ Col →", Icons.Filled.ViewColumn, "table_add_col_right") {
                                callbacks.onInsertColumnRight(table.id)
                            }
                            TableToolChip("- Col", Icons.Filled.Remove, "table_del_col") {
                                callbacks.onDeleteColumn(table.id)
                            }
                        }

                        // Row 2: Cell Merging, Borders Inspector, Shading, Widths & Delete
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TableToolChip(
                                label = "Unir →",
                                icon = Icons.AutoMirrored.Filled.CallMerge,
                                tag = "table_merge_right",
                                enabled = canMergeRight
                            ) {
                                rangeMergeAnchorCellId = null
                                callbacks.onMergeRight(table.id)
                            }
                            TableToolChip(
                                label = "Unir ↓",
                                icon = Icons.AutoMirrored.Filled.CallMerge,
                                tag = "table_merge_down",
                                enabled = canMergeDown
                            ) {
                                rangeMergeAnchorCellId = null
                                callbacks.onMergeDown(table.id)
                            }
                            TableToolChip(
                                label = if (rangeMergeAnchorCellId != null) "Cancelar" else "Rango",
                                icon = Icons.Filled.SelectAll,
                                tag = "table_merge_range_mode",
                                active = rangeMergeAnchorCellId != null,
                                enabled = activeCellId != null
                            ) {
                                rangeMergeAnchorCellId = if (rangeMergeAnchorCellId != null) null else activeCellId
                            }
                            TableToolChip(
                                label = "Dividir",
                                icon = Icons.AutoMirrored.Filled.CallSplit,
                                tag = "table_split_cell",
                                enabled = canSplit
                            ) {
                                rangeMergeAnchorCellId = null
                                callbacks.onSplitCell(table.id)
                            }
                            TableToolChip(
                                label = "Bordes",
                                icon = Icons.Filled.BorderAll,
                                tag = "table_borders_button",
                                active = true
                            ) {
                                callbacks.onOpenBordersDialog(table.id)
                            }
                            TableToolChip(
                                label = "Encab.",
                                icon = Icons.Filled.TableRows,
                                tag = "table_toggle_header",
                                active = table.rows.firstOrNull()?.isHeaderRow == true
                            ) {
                                callbacks.onToggleHeaderRow(table.id)
                            }
                            TableToolChip(
                                label = "Bandas",
                                icon = Icons.Filled.GridView,
                                tag = "table_toggle_bands",
                                active = table.bandedRows
                            ) {
                                callbacks.onToggleBandedRows(table.id)
                            }
                            TableToolChip(
                                label = "Col +",
                                icon = Icons.Filled.UnfoldMore,
                                tag = "table_widen_col",
                                enabled = activeCellId != null
                            ) {
                                callbacks.onAdjustColumnWidth(table.id, 0.25f)
                            }
                            TableToolChip(
                                label = "Col -",
                                icon = Icons.Filled.UnfoldLess,
                                tag = "table_narrow_col",
                                enabled = activeCellId != null
                            ) {
                                callbacks.onAdjustColumnWidth(table.id, -0.25f)
                            }
                            TableToolChip(
                                label = "Igualar",
                                icon = Icons.Filled.ViewColumn,
                                tag = "table_distribute_cols"
                            ) {
                                callbacks.onDistributeColumns(table.id)
                            }
                            TableToolChip(
                                label = "Borrar",
                                icon = Icons.Filled.DeleteOutline,
                                tag = "table_delete",
                                isDanger = true
                            ) {
                                callbacks.onDeleteTable(table.id)
                            }
                        }
                    }
                }

                // Visual guidance pill during 2D rectangular range-merge selection
                AnimatedVisibility(visible = rangeMergeAnchorCellId != null) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = WordBluePrimary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, WordBluePrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Modo fusión de rango: toca otra celda para fusionar toda el área rectangular.",
                            color = WordBluePrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Editable Centered Table Caption
        if (table.caption.isNotEmpty() || isTableSelected) {
            BasicTextField(
                value = table.caption,
                onValueChange = { callbacks.onCaptionChange(table.id, it) },
                textStyle = TextStyle(
                    fontFamily = DocumentFonts.resolve(DocumentFonts.CALIBRI),
                    fontSize = (13.5f * zoomScale).sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.paperInkPrimary,
                    textAlign = TextAlign.Center
                ),
                cursorBrush = SolidColor(palette.cursorColor),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = (6f * zoomScale).dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (table.caption.isEmpty()) {
                            Text(
                                text = "Título de la tabla...",
                                color = Color.Gray,
                                fontSize = (12f * zoomScale).sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) callbacks.onSelectCell(table.id, "caption") }
            )
        }

        // True 2D Custom Layout Grid supporting arbitrary rowSpan & colSpan + Precision Canvas Borders
        ComplexTableGrid(
            table = table,
            visibleCells = visibleCells,
            zoomScale = zoomScale,
            isTableSelected = isTableSelected,
            selectedCellId = activeCellId,
            rangeMergeAnchorCellId = rangeMergeAnchorCellId,
            onCellTap = { tappedCellId ->
                val anchor = rangeMergeAnchorCellId
                if (anchor != null && anchor != tappedCellId) {
                    callbacks.onMergeRange(table.id, anchor, tappedCellId)
                    rangeMergeAnchorCellId = null
                } else {
                    callbacks.onSelectCell(table.id, tappedCellId)
                }
            },
            onCellTextChange = { rowId, cellId, newText ->
                callbacks.onCellTextChange(table.id, rowId, cellId, newText)
            }
        )
    }
}

@Composable
private fun ComplexTableGrid(
    table: TableBlock,
    visibleCells: List<VisibleCellPlacement>,
    zoomScale: Float,
    isTableSelected: Boolean,
    selectedCellId: String?,
    rangeMergeAnchorCellId: String?,
    onCellTap: (cellId: String) -> Unit,
    onCellTextChange: (rowId: String, cellId: String, newText: String) -> Unit
) {
    val palette = LocalWordPalette.current
    val rowCount = table.rows.size.coerceAtLeast(1)
    val colCount = table.columnCount.coerceAtLeast(1)
    val colWeights = table.resolvedColumnWeights
    val padH = (table.cellPadding.horizontalDp * zoomScale).dp
    val padV = (table.cellPadding.verticalDp * zoomScale).dp

    var geometry by remember(table, zoomScale) {
        mutableStateOf<MeasuredTableGeometry?>(null)
    }

    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                val geo = geometry ?: return@drawWithContent
                drawTableBorders(
                    borders = table.borders,
                    geometry = geo,
                    zoomScale = zoomScale,
                    isTableSelected = isTableSelected,
                    selectedCellId = selectedCellId,
                    rangeMergeAnchorCellId = rangeMergeAnchorCellId,
                    darkBorderOverride = if (palette.isDark) palette.paperTableBorder else null,
                    selectionBorderColor = palette.ribbonActiveBorder
                )
            },
        content = {
            visibleCells.forEach { item ->
                val cell = item.cell
                val isFocused = isTableSelected && selectedCellId == cell.id
                val isRangeAnchor = isTableSelected && rangeMergeAnchorCellId == cell.id
                val defaultBg = when {
                    palette.isDark && item.isHeaderRow -> palette.paperTableHeaderBg
                    palette.isDark && table.bandedRows && item.rowIndex % 2 == 1 -> palette.paperTableBandBg
                    palette.isDark && cell.backgroundColorArgb != null -> Color(cell.backgroundColorArgb).copy(alpha = 0.22f)
                    palette.isDark -> palette.paperSurface
                    cell.backgroundColorArgb != null -> Color(cell.backgroundColorArgb)
                    item.isHeaderRow -> palette.paperTableHeaderBg
                    table.bandedRows && item.rowIndex % 2 == 1 -> palette.paperTableBandBg
                    else -> Color.White
                }
                val cellBg = when {
                    isRangeAnchor -> palette.ribbonActiveBorder.copy(alpha = 0.28f)
                    isFocused -> palette.ribbonActiveBg.copy(alpha = if (palette.isDark) 0.72f else 0.42f)
                    else -> defaultBg
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(cellBg)
                        .clickable { onCellTap(cell.id) }
                        .padding(horizontal = padH, vertical = padV),
                    contentAlignment = Alignment.Center
                ) {
                    BasicTextField(
                        value = cell.text,
                        onValueChange = { onCellTextChange(item.rowId, cell.id, it) },
                        textStyle = TextStyle(
                            fontFamily = DocumentFonts.resolve(DocumentFonts.CALIBRI),
                            fontSize = (cell.fontSizePt * zoomScale).sp,
                            fontWeight = if (cell.isBold || item.isHeaderRow) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (cell.isItalic) FontStyle.Italic else FontStyle.Normal,
                            color = adaptInkColorForNightCanvas(cell.textColorArgb, palette.isDark),
                            textAlign = cell.alignment.toComposeTextAlign()
                        ),
                        cursorBrush = SolidColor(palette.cursorColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { state ->
                                if (state.isFocused) {
                                    onCellTap(cell.id)
                                }
                            }
                            .testTag("table_cell_${cell.id}")
                    )
                }
            }
        }
    ) { measurables, constraints ->
        val totalWidth = constraints.maxWidth.coerceAtLeast(1)
        val totalWeight = colWeights.sum().coerceAtLeast(0.1f)

        val colLefts = IntArray(colCount + 1)
        var accWeight = 0f
        for (c in 0 until colCount) {
            colLefts[c] = ((accWeight / totalWeight) * totalWidth).roundToInt()
            accWeight += colWeights[c]
        }
        colLefts[colCount] = totalWidth

        val minRowHeightPx = (32f * zoomScale).dp.roundToPx()
        val rowHeights = IntArray(rowCount) { minRowHeightPx }

        // Pass 1: Measure natural heights of single-row cells to determine base row heights
        visibleCells.forEachIndexed { index, spec ->
            val endCol = (spec.colIndex + spec.colSpan).coerceAtMost(colCount)
            val spanWidth = (colLefts[endCol] - colLefts[spec.colIndex]).coerceAtLeast(1)
            val intrinsicH = measurables[index].maxIntrinsicHeight(spanWidth)
            if (spec.rowSpan == 1 && spec.rowIndex in 0 until rowCount) {
                rowHeights[spec.rowIndex] = max(rowHeights[spec.rowIndex], intrinsicH)
            }
        }

        // Pass 2: Ensure multi-row merged cells have enough cumulative height across their spanned rows
        visibleCells.forEachIndexed { index, spec ->
            if (spec.rowSpan > 1) {
                val endCol = (spec.colIndex + spec.colSpan).coerceAtMost(colCount)
                val spanWidth = (colLefts[endCol] - colLefts[spec.colIndex]).coerceAtLeast(1)
                val intrinsicH = measurables[index].maxIntrinsicHeight(spanWidth)
                val endRow = (spec.rowIndex + spec.rowSpan).coerceAtMost(rowCount)
                var currentSum = 0
                for (r in spec.rowIndex until endRow) currentSum += rowHeights[r]
                if (intrinsicH > currentSum && endRow > spec.rowIndex) {
                    val extraPerRow = ((intrinsicH - currentSum) + (endRow - spec.rowIndex - 1)) / (endRow - spec.rowIndex)
                    for (r in spec.rowIndex until endRow) {
                        rowHeights[r] += extraPerRow
                    }
                }
            }
        }

        val rowTops = IntArray(rowCount + 1)
        for (r in 0 until rowCount) {
            rowTops[r + 1] = rowTops[r] + rowHeights[r]
        }
        val totalHeight = rowTops[rowCount].coerceAtLeast(minRowHeightPx)

        // Pass 3: Measure every visible cell to its exact 2D merged rectangle
        val placeables = visibleCells.mapIndexed { index, spec ->
            val endCol = (spec.colIndex + spec.colSpan).coerceAtMost(colCount)
            val endRow = (spec.rowIndex + spec.rowSpan).coerceAtMost(rowCount)
            val w = (colLefts[endCol] - colLefts[spec.colIndex]).coerceAtLeast(1)
            val h = (rowTops[endRow] - rowTops[spec.rowIndex]).coerceAtLeast(1)
            measurables[index].measure(Constraints.fixed(w, h))
        }

        geometry = MeasuredTableGeometry(colLefts, rowTops, visibleCells)

        layout(totalWidth, totalHeight) {
            visibleCells.forEachIndexed { index, spec ->
                placeables[index].placeRelative(
                    x = colLefts[spec.colIndex],
                    y = rowTops[spec.rowIndex]
                )
            }
        }
    }
}

private fun DrawScope.drawTableBorders(
    borders: TableBorders,
    geometry: MeasuredTableGeometry,
    zoomScale: Float,
    isTableSelected: Boolean,
    selectedCellId: String?,
    rangeMergeAnchorCellId: String?,
    darkBorderOverride: Color? = null,
    selectionBorderColor: Color = WordBluePrimary
) {
    val colLefts = geometry.colLefts
    val rowTops = geometry.rowTops
    val widthPx = colLefts.last().toFloat()
    val heightPx = rowTops.last().toFloat()
    val strokePx = (borders.widthDp * zoomScale).dp.toPx().coerceAtLeast(1f)
    val borderColor = darkBorderOverride ?: Color(borders.colorArgb)
    val maxCol = colLefts.lastIndex
    val maxRow = rowTops.lastIndex

    when (borders.style) {
        TableBorderStyle.ALL_GRID -> {
            for (spec in geometry.placements) {
                val left = colLefts[spec.colIndex].toFloat()
                val right = colLefts[(spec.colIndex + spec.colSpan).coerceAtMost(maxCol)].toFloat()
                val top = rowTops[spec.rowIndex].toFloat()
                val bottom = rowTops[(spec.rowIndex + spec.rowSpan).coerceAtMost(maxRow)].toFloat()

                drawStyledLine(Offset(left, top), Offset(right, top), borderColor, strokePx, borders.lineType)
                drawStyledLine(Offset(left, bottom), Offset(right, bottom), borderColor, strokePx, borders.lineType)
                drawStyledLine(Offset(left, top), Offset(left, bottom), borderColor, strokePx, borders.lineType)
                drawStyledLine(Offset(right, top), Offset(right, bottom), borderColor, strokePx, borders.lineType)
            }
        }
        TableBorderStyle.OUTSIDE_ONLY -> {
            drawStyledLine(Offset(0f, 0f), Offset(widthPx, 0f), borderColor, strokePx, borders.lineType)
            drawStyledLine(Offset(0f, heightPx), Offset(widthPx, heightPx), borderColor, strokePx, borders.lineType)
            drawStyledLine(Offset(0f, 0f), Offset(0f, heightPx), borderColor, strokePx, borders.lineType)
            drawStyledLine(Offset(widthPx, 0f), Offset(widthPx, heightPx), borderColor, strokePx, borders.lineType)

            // Faint edit guide inside when table is actively selected
            if (isTableSelected) {
                drawGuideGrid(geometry, Color(0xFFBDC5D1).copy(alpha = 0.55f))
            }
        }
        TableBorderStyle.HORIZONTAL_ONLY -> {
            for (spec in geometry.placements) {
                val left = colLefts[spec.colIndex].toFloat()
                val right = colLefts[(spec.colIndex + spec.colSpan).coerceAtMost(maxCol)].toFloat()
                val top = rowTops[spec.rowIndex].toFloat()
                val bottom = rowTops[(spec.rowIndex + spec.rowSpan).coerceAtMost(maxRow)].toFloat()
                drawStyledLine(Offset(left, top), Offset(right, top), borderColor, strokePx, borders.lineType)
                drawStyledLine(Offset(left, bottom), Offset(right, bottom), borderColor, strokePx, borders.lineType)
            }
        }
        TableBorderStyle.NONE -> {
            if (isTableSelected) {
                drawGuideGrid(geometry, Color(0xFFA0AAB8).copy(alpha = 0.7f))
            }
        }
    }

    // Crisp selection highlight border around focused cell or range-merge anchor
    if (isTableSelected) {
        val highlightId = rangeMergeAnchorCellId ?: selectedCellId
        val focusedSpec = geometry.placements.firstOrNull { it.cell.id == highlightId }
        if (focusedSpec != null) {
            val left = colLefts[focusedSpec.colIndex].toFloat()
            val right = colLefts[(focusedSpec.colIndex + focusedSpec.colSpan).coerceAtMost(maxCol)].toFloat()
            val top = rowTops[focusedSpec.rowIndex].toFloat()
            val bottom = rowTops[(focusedSpec.rowIndex + focusedSpec.rowSpan).coerceAtMost(maxRow)].toFloat()
            drawRect(
                color = selectionBorderColor,
                topLeft = Offset(left + 1f, top + 1f),
                size = Size((right - left - 2f).coerceAtLeast(1f), (bottom - top - 2f).coerceAtLeast(1f)),
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

private fun DrawScope.drawGuideGrid(geometry: MeasuredTableGeometry, color: Color) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
    val maxCol = geometry.colLefts.lastIndex
    val maxRow = geometry.rowTops.lastIndex
    for (spec in geometry.placements) {
        val left = geometry.colLefts[spec.colIndex].toFloat()
        val right = geometry.colLefts[(spec.colIndex + spec.colSpan).coerceAtMost(maxCol)].toFloat()
        val top = geometry.rowTops[spec.rowIndex].toFloat()
        val bottom = geometry.rowTops[(spec.rowIndex + spec.rowSpan).coerceAtMost(maxRow)].toFloat()
        drawRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f)),
            style = Stroke(width = 0.75.dp.toPx(), pathEffect = dash)
        )
    }
}

private fun DrawScope.drawStyledLine(
    start: Offset,
    end: Offset,
    color: Color,
    strokePx: Float,
    lineType: TableBorderLineType
) {
    when (lineType) {
        TableBorderLineType.SOLID -> {
            drawLine(color = color, start = start, end = end, strokeWidth = strokePx)
        }
        TableBorderLineType.DASHED -> {
            drawLine(
                color = color,
                start = start,
                end = end,
                strokeWidth = strokePx,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()), 0f)
            )
        }
        TableBorderLineType.DOUBLE -> {
            val isHorizontal = start.y == end.y
            val thin = (strokePx * 0.65f).coerceAtLeast(0.8f)
            val gap = (strokePx * 0.9f).coerceAtLeast(1.6f)
            if (isHorizontal) {
                drawLine(color, Offset(start.x, start.y - gap), Offset(end.x, end.y - gap), thin)
                drawLine(color, Offset(start.x, start.y + gap), Offset(end.x, end.y + gap), thin)
            } else {
                drawLine(color, Offset(start.x - gap, start.y), Offset(end.x - gap, end.y), thin)
                drawLine(color, Offset(start.x + gap, start.y), Offset(end.x + gap, end.y), thin)
            }
        }
    }
}

@Composable
private fun TableToolChip(
    label: String,
    icon: ImageVector,
    tag: String,
    active: Boolean = false,
    enabled: Boolean = true,
    isDanger: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    val baseTint = when {
        isDanger -> MaterialTheme.colorScheme.error
        active -> palette.ribbonAccentText
        else -> palette.ribbonIconDefault
    }
    val tint = if (enabled) baseTint else baseTint.copy(alpha = 0.35f)
    val bgColor = when {
        !enabled -> palette.ribbonSurface
        active -> palette.ribbonActiveBg
        else -> palette.ribbonSurfaceElevated
    }

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(
                width = 1.dp,
                color = if (active && enabled) palette.ribbonActiveBorder else palette.ribbonBorder,
                shape = RoundedCornerShape(4.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
