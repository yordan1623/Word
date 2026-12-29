package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BorderAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.engine.TableCellRange
import com.example.domain.engine.TableEngine
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderLineType
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableBorders
import com.example.domain.model.TableCellModel
import com.example.domain.model.TextAlignment
import com.example.ui.theme.DocumentFonts
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBluePrimary
import kotlin.math.max
import kotlin.math.roundToInt

data class TableEditorCallbacks(
    val onSelectCell: (blockId: String, cellId: String) -> Unit,
    val onSelectCellRange: (blockId: String, anchorCellId: String, endCellId: String) -> Unit,
    val onClearRangeSelection: (blockId: String) -> Unit,
    val onCaptionChange: (blockId: String, newCaption: String) -> Unit,
    val onCellTextChange: (blockId: String, rowId: String, cellId: String, newText: String) -> Unit,
    val onClearCellsContent: (blockId: String) -> Unit,
    val onInsertRowAbove: (blockId: String) -> Unit,
    val onInsertRowBelow: (blockId: String) -> Unit,
    val onDeleteRow: (blockId: String) -> Unit,
    val onInsertColumnLeft: (blockId: String) -> Unit,
    val onInsertColumnRight: (blockId: String) -> Unit,
    val onDeleteColumn: (blockId: String) -> Unit,
    val onMergeRight: (blockId: String) -> Unit,
    val onMergeDown: (blockId: String) -> Unit,
    val onMergeRange: (blockId: String, firstCellId: String, secondCellId: String) -> Unit,
    val onMergeSelectedRange: (blockId: String) -> Unit,
    val onSplitCell: (blockId: String) -> Unit,
    val onApplyRangeAlignment: (blockId: String, alignment: TextAlignment) -> Unit,
    val onOpenBordersDialog: (blockId: String) -> Unit,
    val onToggleHeaderRow: (blockId: String) -> Unit,
    val onToggleBandedRows: (blockId: String) -> Unit,
    val onAdjustColumnWidth: (blockId: String, delta: Float) -> Unit,
    val onDistributeColumns: (blockId: String) -> Unit,
    val onDeleteTable: (blockId: String) -> Unit,
    val onDeselectTable: () -> Unit = {}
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
) {
    fun hitTestCellId(xPx: Float, yPx: Float): String? {
        if (colLefts.size < 2 || rowTops.size < 2) return null
        val clampedX = xPx.coerceIn(0f, (colLefts.last() - 1).coerceAtLeast(0).toFloat())
        val clampedY = yPx.coerceIn(0f, (rowTops.last() - 1).coerceAtLeast(0).toFloat())
        var hitCol = colLefts.lastIndex - 1
        for (c in 0 until colLefts.lastIndex) {
            if (clampedX >= colLefts[c] && clampedX <= colLefts[c + 1]) {
                hitCol = c
                break
            }
        }
        var hitRow = rowTops.lastIndex - 1
        for (r in 0 until rowTops.lastIndex) {
            if (clampedY >= rowTops[r] && clampedY <= rowTops[r + 1]) {
                hitRow = r
                break
            }
        }
        return placements.firstOrNull { spec ->
            hitRow in spec.rowIndex until (spec.rowIndex + spec.rowSpan) &&
                hitCol in spec.colIndex until (spec.colIndex + spec.colSpan)
        }?.cell?.id
    }
}

@Composable
fun TableBlockEditor(
    table: TableBlock,
    zoomScale: Float,
    isTableSelected: Boolean,
    selectedCellId: String?,
    selectedRangeEndCellId: String?,
    callbacks: TableEditorCallbacks,
    modifier: Modifier = Modifier
) {
    // Explicit range-select mode: lets users tap or drag across cells to build a contiguous multi-cell range
    var isRangeSelectMode by remember(table.id, isTableSelected) { mutableStateOf(false) }
    var showDeleteMenu by remember(table.id, isTableSelected) { mutableStateOf(false) }
    var showDeleteTableConfirm by remember(table.id) { mutableStateOf(false) }

    val activeCellId = selectedCellId?.takeIf { it != "caption" }
    val activeRange = remember(table, activeCellId, selectedRangeEndCellId, isTableSelected) {
        if (!isTableSelected || activeCellId == null) null
        else TableEngine.resolveRange(table, activeCellId, selectedRangeEndCellId)
    }
    val selectedAnchorIds = remember(table, activeRange) {
        activeRange?.let { TableEngine.collectAnchorCellIdsInRange(table, it) } ?: emptySet()
    }
    val hasMultiCellRange = activeRange != null && selectedAnchorIds.size >= 2

    val canMergeSelection = remember(table, activeRange) {
        activeRange != null && TableEngine.canMergeSelection(table, activeRange)
    }
    val canMergeRight = remember(table, activeCellId) {
        activeCellId != null && TableEngine.canMergeRight(table, activeCellId)
    }
    val canMergeDown = remember(table, activeCellId) {
        activeCellId != null && TableEngine.canMergeDown(table, activeCellId)
    }
    val canSplit = remember(table, activeRange, activeCellId) {
        when {
            activeRange != null -> TableEngine.canSplitSelection(table, activeRange)
            activeCellId != null -> TableEngine.canSplitCell(table, activeCellId)
            else -> false
        }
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

    // Reset transient sub-menus immediately whenever the table loses selection
    LaunchedEffect(isTableSelected) {
        if (!isTableSelected) {
            isRangeSelectMode = false
            showDeleteMenu = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = (6f * zoomScale).dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { /* Absorb taps inside table & floating bar so outer canvas detector does not close it */ })
            }
            .testTag("table_block_${table.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Contextual Desktop-Class Table Design & Layout Bar when focused
        val palette = LocalWordPalette.current
        AnimatedVisibility(
            visible = isTableSelected,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { /* Absorb taps inside floating table toolbar */ })
                    }
                    .testTag("table_floating_toolbar"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.ribbonSurface,
                    border = BorderStroke(1.dp, palette.ribbonActiveBorder.copy(alpha = 0.65f)),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        // Row 1: Structure (Rows & Columns) + Multi-Cell Range Selection
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TableToolChip(
                                label = if (isRangeSelectMode) "Fin rango" else "Selec. rango",
                                icon = Icons.Filled.SelectAll,
                                tag = "table_select_range_mode",
                                active = isRangeSelectMode || hasMultiCellRange,
                                enabled = activeCellId != null
                            ) {
                                isRangeSelectMode = !isRangeSelectMode
                            }
                            TableToolChip(
                                label = "Combinar",
                                icon = Icons.AutoMirrored.Filled.CallMerge,
                                tag = "table_merge_selection",
                                active = canMergeSelection,
                                enabled = canMergeSelection
                            ) {
                                isRangeSelectMode = false
                                callbacks.onMergeSelectedRange(table.id)
                            }
                            TableToolChip(
                                label = "Dividir",
                                icon = Icons.AutoMirrored.Filled.CallSplit,
                                tag = "table_split_cell",
                                enabled = canSplit
                            ) {
                                isRangeSelectMode = false
                                callbacks.onSplitCell(table.id)
                            }
                            TableToolChip("+ Fila ↑", Icons.Filled.Add, "table_add_row_above") {
                                callbacks.onInsertRowAbove(table.id)
                            }
                            TableToolChip("+ Fila ↓", Icons.Filled.Add, "table_add_row_below") {
                                callbacks.onInsertRowBelow(table.id)
                            }
                            TableToolChip("+ Col ←", Icons.Filled.ViewColumn, "table_add_col_left") {
                                callbacks.onInsertColumnLeft(table.id)
                            }
                            TableToolChip("+ Col →", Icons.Filled.ViewColumn, "table_add_col_right") {
                                callbacks.onInsertColumnRight(table.id)
                            }
                            TableToolChip("Cerrar", Icons.Filled.Close, "table_floating_toolbar_close") {
                                isRangeSelectMode = false
                                showDeleteMenu = false
                                callbacks.onDeselectTable()
                            }
                        }

                        // Row 2: Quick Adjacent Merge, Borders & Shading, Style, Widths & Safe Differentiated Delete Menu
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
                                isRangeSelectMode = false
                                callbacks.onMergeRight(table.id)
                            }
                            TableToolChip(
                                label = "Unir ↓",
                                icon = Icons.AutoMirrored.Filled.CallMerge,
                                tag = "table_merge_down",
                                enabled = canMergeDown
                            ) {
                                isRangeSelectMode = false
                                callbacks.onMergeDown(table.id)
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

                            // Safe Differentiated Delete Dropdown (never destroys the whole table on single click)
                            Box {
                                TableToolChip(
                                    label = "Borrar",
                                    icon = Icons.Filled.DeleteOutline,
                                    trailingIcon = Icons.Filled.ArrowDropDown,
                                    tag = "table_delete_menu_button",
                                    isDanger = true
                                ) {
                                    showDeleteMenu = true
                                }

                                val rowDelCount = (activeRange?.rowCount ?: 1).coerceAtMost((table.rows.size - 1).coerceAtLeast(0))
                                val colDelCount = (activeRange?.colCount ?: 1).coerceAtMost((table.columnCount - 1).coerceAtLeast(0))
                                val clearCount = selectedAnchorIds.size.coerceAtLeast(1)

                                DropdownMenu(
                                    expanded = showDeleteMenu,
                                    onDismissRequest = { showDeleteMenu = false },
                                    modifier = Modifier.testTag("table_delete_dropdown")
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = if (clearCount > 1) {
                                                        "Borrar contenido ($clearCount celdas)"
                                                    } else {
                                                        "Borrar contenido de celda"
                                                    },
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = "Mantiene la estructura de la tabla",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                contentDescription = stringResource(R.string.cd_table_clear_cells)
                                            )
                                        },
                                        enabled = activeCellId != null,
                                        onClick = {
                                            showDeleteMenu = false
                                            callbacks.onClearCellsContent(table.id)
                                        },
                                        modifier = Modifier.testTag("table_delete_clear_content")
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (rowDelCount > 1) {
                                                    "Eliminar filas seleccionadas ($rowDelCount)"
                                                } else {
                                                    "Eliminar fila"
                                                }
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.TableRows,
                                                contentDescription = stringResource(R.string.cd_table_delete_row)
                                            )
                                        },
                                        enabled = table.rows.size > 1,
                                        onClick = {
                                            showDeleteMenu = false
                                            isRangeSelectMode = false
                                            callbacks.onDeleteRow(table.id)
                                        },
                                        modifier = Modifier.testTag("table_delete_row_option")
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (colDelCount > 1) {
                                                    "Eliminar columnas seleccionadas ($colDelCount)"
                                                } else {
                                                    "Eliminar columna"
                                                }
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.ViewColumn,
                                                contentDescription = stringResource(R.string.cd_table_delete_col)
                                            )
                                        },
                                        enabled = table.columnCount > 1,
                                        onClick = {
                                            showDeleteMenu = false
                                            isRangeSelectMode = false
                                            callbacks.onDeleteColumn(table.id)
                                        },
                                        modifier = Modifier.testTag("table_delete_col_option")
                                    )
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Eliminar tabla completa…",
                                                color = MaterialTheme.colorScheme.error,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteForever,
                                                contentDescription = stringResource(R.string.cd_table_delete_whole),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showDeleteMenu = false
                                            showDeleteTableConfirm = true
                                        },
                                        modifier = Modifier.testTag("table_delete_whole_option")
                                    )
                                }
                            }
                        }
                    }
                }

                // Visual Selection Range Banner & Group Formatting Actions
                AnimatedVisibility(visible = isRangeSelectMode || hasMultiCellRange) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = palette.ribbonActiveBg.copy(alpha = if (palette.isDark) 0.9f else 0.72f),
                        border = BorderStroke(1.dp, palette.ribbonActiveBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("table_range_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (hasMultiCellRange) {
                                        "Rango seleccionado: ${activeRange!!.rowCount}×${activeRange.colCount} (${selectedAnchorIds.size} celdas)"
                                    } else {
                                        "Modo selección de rango: toca o arrastra hasta la celda final."
                                    },
                                    color = palette.ribbonAccentText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        isRangeSelectMode = false
                                        callbacks.onClearRangeSelection(table.id)
                                    },
                                    modifier = Modifier.testTag("table_range_clear_selection")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.cd_close),
                                        tint = palette.ribbonAccentText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            if (hasMultiCellRange) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    TableToolChip(
                                        label = "Combinar",
                                        icon = Icons.AutoMirrored.Filled.CallMerge,
                                        tag = "table_range_merge_btn",
                                        active = true,
                                        enabled = canMergeSelection
                                    ) {
                                        isRangeSelectMode = false
                                        callbacks.onMergeSelectedRange(table.id)
                                    }
                                    if (canSplit) {
                                        TableToolChip(
                                            label = "Dividir",
                                            icon = Icons.AutoMirrored.Filled.CallSplit,
                                            tag = "table_range_split_btn"
                                        ) {
                                            isRangeSelectMode = false
                                            callbacks.onSplitCell(table.id)
                                        }
                                    }
                                    TableToolChip(
                                        label = "Limpiar",
                                        icon = Icons.AutoMirrored.Filled.Backspace,
                                        tag = "table_range_clear_btn"
                                    ) {
                                        callbacks.onClearCellsContent(table.id)
                                    }
                                    TableToolChip(
                                        label = "Izq",
                                        icon = Icons.AutoMirrored.Filled.FormatAlignLeft,
                                        tag = "table_range_align_left"
                                    ) {
                                        callbacks.onApplyRangeAlignment(table.id, TextAlignment.LEFT)
                                    }
                                    TableToolChip(
                                        label = "Centro",
                                        icon = Icons.Filled.FormatAlignCenter,
                                        tag = "table_range_align_center"
                                    ) {
                                        callbacks.onApplyRangeAlignment(table.id, TextAlignment.CENTER)
                                    }
                                    TableToolChip(
                                        label = "Der",
                                        icon = Icons.AutoMirrored.Filled.FormatAlignRight,
                                        tag = "table_range_align_right"
                                    ) {
                                        callbacks.onApplyRangeAlignment(table.id, TextAlignment.RIGHT)
                                    }
                                    TableToolChip(
                                        label = "Sombreado",
                                        icon = Icons.Filled.BorderAll,
                                        tag = "table_range_shading_btn"
                                    ) {
                                        callbacks.onOpenBordersDialog(table.id)
                                    }
                                }
                            }
                        }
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

        // True 2D Custom Layout Grid supporting arbitrary rowSpan & colSpan, drag-to-select & corner range handles
        ComplexTableGrid(
            table = table,
            visibleCells = visibleCells,
            zoomScale = zoomScale,
            isTableSelected = isTableSelected,
            selectedCellId = activeCellId,
            activeRange = activeRange,
            selectedAnchorIds = selectedAnchorIds,
            isRangeSelectMode = isRangeSelectMode,
            onCellTap = { tappedCellId ->
                if (isRangeSelectMode && activeCellId != null) {
                    callbacks.onSelectCellRange(table.id, activeCellId, tappedCellId)
                } else {
                    callbacks.onSelectCell(table.id, tappedCellId)
                }
            },
            onSelectRange = { anchorId, endId ->
                callbacks.onSelectCellRange(table.id, anchorId, endId)
            },
            onCellTextChange = { rowId, cellId, newText ->
                callbacks.onCellTextChange(table.id, rowId, cellId, newText)
            }
        )
    }

    // Explicit Confirmation Dialog before deleting the entire table
    if (showDeleteTableConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteTableConfirm = false },
            title = { Text("¿Eliminar tabla completa?") },
            text = {
                Text(
                    "Se eliminará toda la tabla (${table.rows.size}×${table.columnCount}) junto con su contenido. " +
                        "Si solo deseas vaciar las celdas o quitar una fila/columna, usa las opciones específicas en Borrar."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteTableConfirm = false
                        callbacks.onDeleteTable(table.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_whole_table")
                ) {
                    Text("Eliminar tabla")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showDeleteTableConfirm = false },
                    modifier = Modifier.testTag("cancel_delete_whole_table")
                ) {
                    Text("Cancelar")
                }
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
    activeRange: TableCellRange?,
    selectedAnchorIds: Set<String>,
    isRangeSelectMode: Boolean,
    onCellTap: (cellId: String) -> Unit,
    onSelectRange: (anchorCellId: String, endCellId: String) -> Unit,
    onCellTextChange: (rowId: String, cellId: String, newText: String) -> Unit
) {
    val palette = LocalWordPalette.current
    val density = LocalDensity.current
    val rowCount = table.rows.size.coerceAtLeast(1)
    val colCount = table.columnCount.coerceAtLeast(1)
    val colWeights = table.resolvedColumnWeights
    val padH = (table.cellPadding.horizontalDp * zoomScale).dp
    val padV = (table.cellPadding.verticalDp * zoomScale).dp

    var geometry by remember(table, zoomScale) {
        mutableStateOf<MeasuredTableGeometry?>(null)
    }

    val latestGeometry by rememberUpdatedState(geometry)
    val latestOnSelectRange by rememberUpdatedState(onSelectRange)
    val latestSelectedCellId by rememberUpdatedState(selectedCellId)
    val latestActiveRange by rememberUpdatedState(activeRange)

    Box(modifier = Modifier.fillMaxWidth()) {
        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isRangeSelectMode) {
                        Modifier.pointerInput(table.id, isRangeSelectMode) {
                            var dragStartCellId: String? = null
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    val geo = latestGeometry ?: return@detectDragGestures
                                    dragStartCellId = geo.hitTestCellId(startOffset.x, startOffset.y)
                                    val hit = dragStartCellId
                                    if (hit != null) {
                                        latestOnSelectRange(hit, hit)
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val geo = latestGeometry ?: return@detectDragGestures
                                    val anchor = dragStartCellId ?: latestSelectedCellId ?: return@detectDragGestures
                                    val currentHit = geo.hitTestCellId(change.position.x, change.position.y)
                                    if (currentHit != null) {
                                        latestOnSelectRange(anchor, currentHit)
                                    }
                                }
                            )
                        }
                    } else Modifier
                )
                .drawWithContent {
                    drawContent()
                    val geo = geometry ?: return@drawWithContent
                    drawTableBorders(
                        borders = table.borders,
                        geometry = geo,
                        zoomScale = zoomScale,
                        isTableSelected = isTableSelected,
                        selectedCellId = selectedCellId,
                        activeRange = activeRange,
                        darkBorderOverride = if (palette.isDark) palette.paperTableBorder else null,
                        selectionBorderColor = palette.ribbonActiveBorder
                    )
                },
            content = {
                visibleCells.forEach { item ->
                    val cell = item.cell
                    val isFocused = isTableSelected && selectedCellId == cell.id
                    val isInSelectedRange = isTableSelected && cell.id in selectedAnchorIds
                    val isMultiSelection = selectedAnchorIds.size >= 2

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
                        isInSelectedRange && isMultiSelection ->
                            palette.ribbonActiveBorder.copy(alpha = if (palette.isDark) 0.34f else 0.22f)
                        isFocused ->
                            palette.ribbonActiveBg.copy(alpha = if (palette.isDark) 0.72f else 0.42f)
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
                            enabled = !isRangeSelectMode,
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
                                    if (state.isFocused && !isRangeSelectMode) {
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

        // Interactive Corner Drag Handles for direct touch range expansion/shrinking (always accessible when a cell is selected)
        val geo = geometry
        if (isTableSelected && geo != null && activeRange != null) {
            val maxCol = geo.colLefts.lastIndex
            val maxRow = geo.rowTops.lastIndex
            val selLeft = geo.colLefts[activeRange.startCol.coerceIn(0, maxCol)]
            val selRight = geo.colLefts[(activeRange.endCol + 1).coerceIn(0, maxCol)]
            val selTop = geo.rowTops[activeRange.startRow.coerceIn(0, maxRow)]
            val selBottom = geo.rowTops[(activeRange.endRow + 1).coerceIn(0, maxRow)]

            val handleBoxPx = with(density) { 48.dp.roundToPx() }
            val halfHandle = handleBoxPx / 2

            // Bottom-Right End Corner Handle (drag across any cells to extend/shrink selection)
            TableRangeCornerHandle(
                centerXPx = selRight,
                centerYPx = selBottom,
                halfHandlePx = halfHandle,
                borderColor = palette.ribbonActiveBorder,
                tag = "table_range_end_handle",
                onDragAtGridPosition = { gridX, gridY ->
                    val currentGeo = latestGeometry ?: return@TableRangeCornerHandle
                    val currentRange = latestActiveRange ?: return@TableRangeCornerHandle
                    val anchorCell = table.rows
                        .getOrNull(currentRange.startRow)?.cells
                        ?.getOrNull(currentRange.startCol)
                        ?.let { it.mergedIntoCellId ?: it.id }
                        ?: latestSelectedCellId
                        ?: return@TableRangeCornerHandle
                    val targetCellId = currentGeo.hitTestCellId(gridX, gridY) ?: return@TableRangeCornerHandle
                    latestOnSelectRange(anchorCell, targetCellId)
                }
            )

            // Top-Left Start Corner Handle (when multi-cell range is active, allows dragging the start corner too)
            if (selectedAnchorIds.size >= 2) {
                TableRangeCornerHandle(
                    centerXPx = selLeft,
                    centerYPx = selTop,
                    halfHandlePx = halfHandle,
                    borderColor = palette.ribbonActiveBorder,
                    tag = "table_range_start_handle",
                    onDragAtGridPosition = { gridX, gridY ->
                        val currentGeo = latestGeometry ?: return@TableRangeCornerHandle
                        val currentRange = latestActiveRange ?: return@TableRangeCornerHandle
                        val fixedEndCell = table.rows
                            .getOrNull(currentRange.endRow)?.cells
                            ?.getOrNull(currentRange.endCol)
                            ?.let { it.mergedIntoCellId ?: it.id }
                            ?: return@TableRangeCornerHandle
                        val targetStartCellId = currentGeo.hitTestCellId(gridX, gridY) ?: return@TableRangeCornerHandle
                        latestOnSelectRange(targetStartCellId, fixedEndCell)
                    }
                )
            }
        }
    }
}

@Composable
private fun TableRangeCornerHandle(
    centerXPx: Int,
    centerYPx: Int,
    halfHandlePx: Int,
    borderColor: Color,
    tag: String,
    onDragAtGridPosition: (gridX: Float, gridY: Float) -> Unit
) {
    val latestCenterX by rememberUpdatedState(centerXPx)
    val latestCenterY by rememberUpdatedState(centerYPx)
    val latestOnDrag by rememberUpdatedState(onDragAtGridPosition)

    Box(
        modifier = Modifier
            .offset { IntOffset(centerXPx - halfHandlePx, centerYPx - halfHandlePx) }
            .size(48.dp)
            .pointerInput(tag) {
                var accumX = 0f
                var accumY = 0f
                detectDragGestures(
                    onDragStart = {
                        accumX = latestCenterX.toFloat()
                        accumY = latestCenterY.toFloat()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumX += dragAmount.x
                        accumY += dragAmount.y
                        latestOnDrag(accumX, accumY)
                    }
                )
            }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(13.dp)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape)
                .border(2.2.dp, borderColor, CircleShape)
        )
    }
}

private fun DrawScope.drawTableBorders(
    borders: TableBorders,
    geometry: MeasuredTableGeometry,
    zoomScale: Float,
    isTableSelected: Boolean,
    selectedCellId: String?,
    activeRange: TableCellRange?,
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

    // Crisp selection highlight rectangle around the entire selected cell or contiguous multi-cell range
    if (isTableSelected) {
        if (activeRange != null) {
            val left = colLefts[activeRange.startCol.coerceIn(0, maxCol)].toFloat()
            val right = colLefts[(activeRange.endCol + 1).coerceIn(0, maxCol)].toFloat()
            val top = rowTops[activeRange.startRow.coerceIn(0, maxRow)].toFloat()
            val bottom = rowTops[(activeRange.endRow + 1).coerceIn(0, maxRow)].toFloat()
            drawRect(
                color = selectionBorderColor,
                topLeft = Offset(left + 1f, top + 1f),
                size = Size((right - left - 2f).coerceAtLeast(1f), (bottom - top - 2f).coerceAtLeast(1f)),
                style = Stroke(width = 2.2.dp.toPx())
            )
        } else if (selectedCellId != null) {
            val focusedSpec = geometry.placements.firstOrNull { it.cell.id == selectedCellId }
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
    trailingIcon: ImageVector? = null,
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
        if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
