package com.example.domain.engine

import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorders
import com.example.domain.model.TableCellModel
import com.example.domain.model.TableCellPadding
import com.example.domain.model.TableRowModel
import com.example.domain.model.TextAlignment
import kotlin.math.max
import kotlin.math.min

data class TableCellPosition(
    val rowIndex: Int,
    val colIndex: Int,
    val cell: TableCellModel
)

/**
 * Contiguous, span-normalized rectangular selection of cells inside a [TableBlock].
 */
data class TableCellRange(
    val startRow: Int,
    val endRow: Int,
    val startCol: Int,
    val endCol: Int
) {
    val rowCount: Int get() = (endRow - startRow + 1).coerceAtLeast(0)
    val colCount: Int get() = (endCol - startCol + 1).coerceAtLeast(0)
    val isMultiCell: Boolean get() = rowCount > 1 || colCount > 1

    fun contains(row: Int, col: Int): Boolean =
        row in startRow..endRow && col in startCol..endCol

    fun intersectsSpan(row: Int, col: Int, rowSpan: Int, colSpan: Int): Boolean {
        val spanEndRow = row + rowSpan.coerceAtLeast(1) - 1
        val spanEndCol = col + colSpan.coerceAtLeast(1) - 1
        return row <= endRow && spanEndRow >= startRow && col <= endCol && spanEndCol >= startCol
    }
}

/**
 * Pure domain engine for complex 2D table manipulation:
 * - Insert/delete rows and columns at arbitrary indices while preserving spans
 * - Merge rectangular regions (merge right, merge down, or arbitrary 2D cell range)
 * - Split merged cells cleanly back into 1x1 editable cells
 * - Border configuration, cell shading, padding, and column weight distribution
 */
object TableEngine {

    private const val MAX_ROWS = 12
    private const val MAX_COLS = 6
    private const val HEADER_BG_ARGB = 0xFFF2F4F8L

    fun createTable(
        rowCount: Int,
        colCount: Int,
        caption: String = "",
        includeHeader: Boolean = true,
        bandedRows: Boolean = false,
        borders: TableBorders = TableBorders(),
        cellPadding: TableCellPadding = TableCellPadding.NORMAL
    ): TableBlock {
        val safeRows = rowCount.coerceIn(1, MAX_ROWS)
        val safeCols = colCount.coerceIn(1, MAX_COLS)
        val rows = (0 until safeRows).map { r ->
            val isHeader = includeHeader && r == 0
            TableRowModel(
                isHeaderRow = isHeader,
                cells = (0 until safeCols).map { c ->
                    TableCellModel(
                        text = if (isHeader) "Col ${c + 1}" else "",
                        isBold = isHeader,
                        alignment = TextAlignment.CENTER,
                        backgroundColorArgb = if (isHeader) HEADER_BG_ARGB else null
                    )
                }
            )
        }
        return TableBlock(
            caption = caption,
            rows = rows,
            borders = borders,
            columnWeights = List(safeCols) { 1f },
            cellPadding = cellPadding,
            bandedRows = bandedRows
        )
    }

    fun locateCell(table: TableBlock, cellId: String): TableCellPosition? {
        table.rows.forEachIndexed { r, row ->
            row.cells.forEachIndexed { c, cell ->
                if (cell.id == cellId) {
                    return if (cell.mergedIntoCellId != null) {
                        locateCell(table, cell.mergedIntoCellId)
                    } else {
                        TableCellPosition(r, c, cell)
                    }
                }
            }
        }
        return null
    }

    fun canMergeRight(table: TableBlock, cellId: String): Boolean {
        val pos = locateCell(table, cellId) ?: return false
        val nextCol = pos.colIndex + pos.cell.colSpan
        return nextCol < table.columnCount
    }

    fun canMergeDown(table: TableBlock, cellId: String): Boolean {
        val pos = locateCell(table, cellId) ?: return false
        val nextRow = pos.rowIndex + pos.cell.rowSpan
        return nextRow < table.rows.size
    }

    fun canSplitCell(table: TableBlock, cellId: String): Boolean {
        val pos = locateCell(table, cellId) ?: return false
        return pos.cell.isMergedAnchor
    }

    /**
     * Resolves a strictly rectangular, span-expanded [TableCellRange] spanning from [anchorCellId]
     * to [endCellId] (or just [anchorCellId] if [endCellId] is null).
     */
    fun resolveRange(
        table: TableBlock,
        anchorCellId: String,
        endCellId: String? = null
    ): TableCellRange? {
        val p1 = locateCell(table, anchorCellId) ?: return null
        val p2 = endCellId?.let { locateCell(table, it) } ?: p1

        var top = min(p1.rowIndex, p2.rowIndex)
        var bottom = max(p1.rowIndex + p1.cell.rowSpan - 1, p2.rowIndex + p2.cell.rowSpan - 1)
        var left = min(p1.colIndex, p2.colIndex)
        var right = max(p1.colIndex + p1.cell.colSpan - 1, p2.colIndex + p2.cell.colSpan - 1)

        var changed = true
        while (changed) {
            changed = false
            for (r in top..bottom) {
                for (c in left..right) {
                    val slot = table.rows.getOrNull(r)?.cells?.getOrNull(c) ?: continue
                    val anchorPos = if (slot.mergedIntoCellId != null) {
                        locateCell(table, slot.mergedIntoCellId)
                    } else {
                        TableCellPosition(r, c, slot)
                    } ?: continue

                    val aTop = anchorPos.rowIndex
                    val aBottom = anchorPos.rowIndex + anchorPos.cell.rowSpan - 1
                    val aLeft = anchorPos.colIndex
                    val aRight = anchorPos.colIndex + anchorPos.cell.colSpan - 1

                    if (aTop < top) { top = aTop; changed = true }
                    if (aBottom > bottom) { bottom = aBottom; changed = true }
                    if (aLeft < left) { left = aLeft; changed = true }
                    if (aRight > right) { right = aRight; changed = true }
                }
            }
        }

        return TableCellRange(
            startRow = top.coerceIn(0, (table.rows.size - 1).coerceAtLeast(0)),
            endRow = bottom.coerceIn(0, (table.rows.size - 1).coerceAtLeast(0)),
            startCol = left.coerceIn(0, (table.columnCount - 1).coerceAtLeast(0)),
            endCol = right.coerceIn(0, (table.columnCount - 1).coerceAtLeast(0))
        )
    }

    /**
     * Collects all visible (non-continuation) anchor cell IDs contained within [range].
     */
    fun collectAnchorCellIdsInRange(table: TableBlock, range: TableCellRange): Set<String> {
        val ids = linkedSetOf<String>()
        for (r in range.startRow..range.endRow) {
            val row = table.rows.getOrNull(r) ?: continue
            for (c in range.startCol..range.endCol) {
                val cell = row.cells.getOrNull(c) ?: continue
                if (!cell.isMergedContinuation) {
                    ids.add(cell.id)
                } else if (cell.mergedIntoCellId != null) {
                    ids.add(cell.mergedIntoCellId)
                }
            }
        }
        return ids
    }

    fun canMergeSelection(table: TableBlock, range: TableCellRange): Boolean =
        collectAnchorCellIdsInRange(table, range).size >= 2

    fun canSplitSelection(table: TableBlock, range: TableCellRange): Boolean {
        val anchorIds = collectAnchorCellIdsInRange(table, range)
        return table.rows.any { row ->
            row.cells.any { cell -> cell.id in anchorIds && cell.isMergedAnchor }
        }
    }

    /**
     * Splits every merged cell contained in [range] back into individual 1x1 cells.
     */
    fun splitRange(table: TableBlock, range: TableCellRange): TableBlock {
        val mergedAnchors = collectAnchorCellIdsInRange(table, range).filter { id ->
            locateCell(table, id)?.cell?.isMergedAnchor == true
        }
        if (mergedAnchors.isEmpty()) return table
        var working = table
        for (anchorId in mergedAnchors) {
            working = splitCell(working, anchorId)
        }
        return working
    }

    /**
     * Clears only the text content of all cells within [range] while preserving table structure,
     * spans, borders, alignment, and shading.
     */
    fun clearCellsContent(table: TableBlock, range: TableCellRange): TableBlock {
        val targetIds = collectAnchorCellIdsInRange(table, range)
        if (targetIds.isEmpty()) return table
        return table.copy(
            rows = table.rows.map { row ->
                row.copy(
                    cells = row.cells.map { cell ->
                        if (cell.id in targetIds) cell.copy(text = "") else cell
                    }
                )
            }
        )
    }

    /**
     * Deletes all rows spanned by [range] safely (preserving at least 1 row so the table is never destroyed).
     */
    fun deleteRowsInRange(table: TableBlock, range: TableCellRange): TableBlock {
        if (table.rows.size <= 1) return table
        val safeStart = range.startRow.coerceIn(0, table.rows.lastIndex)
        val safeEnd = range.endRow.coerceIn(safeStart, table.rows.lastIndex)
        var working = table
        // Delete bottom-to-top so indices stay valid; stop if only 1 row remains
        for (r in safeEnd downTo safeStart) {
            if (working.rows.size <= 1) break
            working = deleteRow(working, rowIndex = r)
        }
        return working
    }

    /**
     * Deletes all columns spanned by [range] safely (preserving at least 1 column so the table is never destroyed).
     */
    fun deleteColumnsInRange(table: TableBlock, range: TableCellRange): TableBlock {
        if (table.columnCount <= 1) return table
        val safeStart = range.startCol.coerceIn(0, table.columnCount - 1)
        val safeEnd = range.endCol.coerceIn(safeStart, table.columnCount - 1)
        var working = table
        // Delete right-to-left so indices stay valid; stop if only 1 column remains
        for (c in safeEnd downTo safeStart) {
            if (working.columnCount <= 1) break
            working = deleteColumn(working, colIndex = c)
        }
        return working
    }

    /**
     * Applies background shading to every cell within [range].
     */
    fun updateRangeShading(table: TableBlock, range: TableCellRange, colorArgb: Long?): TableBlock {
        val targetIds = collectAnchorCellIdsInRange(table, range)
        if (targetIds.isEmpty()) return table
        return table.copy(
            rows = table.rows.map { row ->
                row.copy(
                    cells = row.cells.map { cell ->
                        if (cell.id in targetIds) cell.copy(backgroundColorArgb = colorArgb) else cell
                    }
                )
            }
        )
    }

    /**
     * Applies text alignment to every cell within [range].
     */
    fun updateRangeAlignment(table: TableBlock, range: TableCellRange, alignment: TextAlignment): TableBlock {
        val targetIds = collectAnchorCellIdsInRange(table, range)
        if (targetIds.isEmpty()) return table
        return table.copy(
            rows = table.rows.map { row ->
                row.copy(
                    cells = row.cells.map { cell ->
                        if (cell.id in targetIds) cell.copy(alignment = alignment) else cell
                    }
                )
            }
        )
    }

    /**
     * Applies an arbitrary cell-level style mutation (bold, italic, color, size) to every cell within [range].
     */
    fun updateRangeCells(
        table: TableBlock,
        range: TableCellRange,
        transform: (TableCellModel) -> TableCellModel
    ): TableBlock {
        val targetIds = collectAnchorCellIdsInRange(table, range)
        if (targetIds.isEmpty()) return table
        return table.copy(
            rows = table.rows.map { row ->
                row.copy(
                    cells = row.cells.map { cell ->
                        if (cell.id in targetIds) transform(cell) else cell
                    }
                )
            }
        )
    }

    /**
     * Merges the selected cell with its immediate right neighbor (expanding cleanly across any intersecting spans).
     */
    fun mergeRight(table: TableBlock, cellId: String): TableBlock {
        val pos = locateCell(table, cellId) ?: return table
        val targetCol = pos.colIndex + pos.cell.colSpan
        if (targetCol >= table.columnCount) return table
        val neighbor = table.rows[pos.rowIndex].cells.getOrNull(targetCol) ?: return table
        return mergeRange(table, pos.cell.id, neighbor.id)
    }

    /**
     * Merges the selected cell with the cell immediately below it.
     */
    fun mergeDown(table: TableBlock, cellId: String): TableBlock {
        val pos = locateCell(table, cellId) ?: return table
        val targetRow = pos.rowIndex + pos.cell.rowSpan
        if (targetRow >= table.rows.size) return table
        val neighbor = table.rows[targetRow].cells.getOrNull(pos.colIndex) ?: return table
        return mergeRange(table, pos.cell.id, neighbor.id)
    }

    /**
     * Merges any rectangular region bounded by [firstCellId] and [secondCellId].
     * Automatically expands the bounding box to include any partially overlapping merged regions
     * so the 2D table grid stays strictly rectangular and valid.
     */
    fun mergeRange(table: TableBlock, firstCellId: String, secondCellId: String): TableBlock {
        val p1 = locateCell(table, firstCellId) ?: return table
        val p2 = locateCell(table, secondCellId) ?: return table

        var top = min(p1.rowIndex, p2.rowIndex)
        var bottom = max(p1.rowIndex + p1.cell.rowSpan - 1, p2.rowIndex + p2.cell.rowSpan - 1)
        var left = min(p1.colIndex, p2.colIndex)
        var right = max(p1.colIndex + p1.cell.colSpan - 1, p2.colIndex + p2.cell.colSpan - 1)

        // Fixed-point expansion if any cell inside the box belongs to a span sticking outside
        var changed = true
        while (changed) {
            changed = false
            for (r in top..bottom) {
                for (c in left..right) {
                    val slot = table.rows.getOrNull(r)?.cells?.getOrNull(c) ?: continue
                    val anchorPos = if (slot.mergedIntoCellId != null) {
                        locateCell(table, slot.mergedIntoCellId)
                    } else {
                        TableCellPosition(r, c, slot)
                    } ?: continue

                    val aTop = anchorPos.rowIndex
                    val aBottom = anchorPos.rowIndex + anchorPos.cell.rowSpan - 1
                    val aLeft = anchorPos.colIndex
                    val aRight = anchorPos.colIndex + anchorPos.cell.colSpan - 1

                    if (aTop < top) { top = aTop; changed = true }
                    if (aBottom > bottom) { bottom = aBottom; changed = true }
                    if (aLeft < left) { left = aLeft; changed = true }
                    if (aRight > right) { right = aRight; changed = true }
                }
            }
        }

        val newRowSpan = bottom - top + 1
        val newColSpan = right - left + 1
        if (newRowSpan == 1 && newColSpan == 1) return table

        // Combine non-blank text from all distinct anchors inside the merged region
        val mergedTexts = mutableListOf<String>()
        val seenIds = mutableSetOf<String>()
        for (r in top..bottom) {
            for (c in left..right) {
                val cell = table.rows[r].cells[c]
                if (!cell.isMergedContinuation && seenIds.add(cell.id) && cell.text.isNotBlank()) {
                    mergedTexts.add(cell.text.trim())
                }
            }
        }

        val anchorCell = table.rows[top].cells[left]
        val updatedAnchor = anchorCell.copy(
            text = mergedTexts.joinToString(" "),
            rowSpan = newRowSpan,
            colSpan = newColSpan,
            mergedIntoCellId = null
        )

        val updatedRows = table.rows.mapIndexed { r, row ->
            if (r !in top..bottom) row
            else row.copy(
                cells = row.cells.mapIndexed { c, cell ->
                    when {
                        r == top && c == left -> updatedAnchor
                        c in left..right -> cell.copy(
                            text = "",
                            rowSpan = 1,
                            colSpan = 1,
                            mergedIntoCellId = updatedAnchor.id
                        )
                        else -> cell
                    }
                }
            )
        }

        return table.copy(rows = updatedRows)
    }

    /**
     * Splits a merged cell back into individual 1x1 editable cells.
     */
    fun splitCell(table: TableBlock, cellId: String): TableBlock {
        val pos = locateCell(table, cellId) ?: return table
        if (!pos.cell.isMergedAnchor) return table

        val anchorId = pos.cell.id
        val updatedRows = table.rows.map { row ->
            row.copy(
                cells = row.cells.map { cell ->
                    when {
                        cell.id == anchorId -> cell.copy(rowSpan = 1, colSpan = 1, mergedIntoCellId = null)
                        cell.mergedIntoCellId == anchorId -> cell.copy(
                            text = "",
                            rowSpan = 1,
                            colSpan = 1,
                            mergedIntoCellId = null,
                            isBold = row.isHeaderRow,
                            backgroundColorArgb = if (row.isHeaderRow) HEADER_BG_ARGB else null
                        )
                        else -> cell
                    }
                }
            )
        }
        return table.copy(rows = updatedRows)
    }

    /**
     * Inserts a new row above or below [anchorRowIndex], cleanly stretching any vertical spans crossing the boundary.
     */
    fun insertRow(
        table: TableBlock,
        anchorRowIndex: Int? = null,
        insertBelow: Boolean = true
    ): TableBlock {
        if (table.rows.size >= MAX_ROWS) return table
        val cols = table.columnCount.coerceAtLeast(1)
        val rawIndex = anchorRowIndex ?: (table.rows.size - 1)
        val insertAt = if (insertBelow) (rawIndex + 1).coerceIn(0, table.rows.size) else rawIndex.coerceIn(0, table.rows.size)

        val newCells = MutableList(cols) {
            TableCellModel(text = "", alignment = TextAlignment.CENTER)
        }

        // Check if any vertical span from rows above insertAt crosses down into insertAt
        val adjustedRows = table.rows.mapIndexed { r, row ->
            if (r >= insertAt) return@mapIndexed row
            row.copy(
                cells = row.cells.mapIndexed { c, cell ->
                    if (!cell.isMergedContinuation && cell.rowSpan > 1 && r + cell.rowSpan > insertAt) {
                        for (spanCol in c until min(cols, c + cell.colSpan)) {
                            newCells[spanCol] = newCells[spanCol].copy(mergedIntoCellId = cell.id)
                        }
                        cell.copy(rowSpan = cell.rowSpan + 1)
                    } else cell
                }
            )
        }.toMutableList()

        adjustedRows.add(insertAt, TableRowModel(cells = newCells, isHeaderRow = false))
        return table.copy(rows = adjustedRows)
    }

    /**
     * Deletes a row safely, unmerging or shrinking any vertical spans anchored on or crossing [rowIndex].
     */
    fun deleteRow(table: TableBlock, rowIndex: Int? = null): TableBlock {
        if (table.rows.size <= 1) return table
        val targetRow = (rowIndex ?: (table.rows.size - 1)).coerceIn(0, table.rows.lastIndex)

        // First split any merged cells that touch targetRow so remaining rows stay 100% consistent
        var working = table
        val touchingAnchors = working.rows[targetRow].cells
            .mapNotNull { cell ->
                val id = cell.mergedIntoCellId ?: cell.id
                locateCell(working, id)?.takeIf { it.cell.rowSpan > 1 }?.cell?.id
            }
            .distinct()

        for (anchorId in touchingAnchors) {
            working = splitCell(working, anchorId)
        }

        val remaining = working.rows.filterIndexed { index, _ -> index != targetRow }
        return working.copy(rows = remaining)
    }

    /**
     * Inserts a column before or after [anchorColIndex], preserving spanning cells cleanly.
     */
    fun insertColumn(
        table: TableBlock,
        anchorColIndex: Int? = null,
        insertAfter: Boolean = true
    ): TableBlock {
        val cols = table.columnCount
        if (cols >= MAX_COLS) return table
        val rawIndex = anchorColIndex ?: (cols - 1).coerceAtLeast(0)
        val insertAt = if (insertAfter) (rawIndex + 1).coerceIn(0, cols) else rawIndex.coerceIn(0, cols)

        val updatedRows = table.rows.map { row ->
            val cells = row.cells.toMutableList()
            var newCell = TableCellModel(
                text = if (row.isHeaderRow) "Col ${cols + 1}" else "",
                isBold = row.isHeaderRow,
                alignment = TextAlignment.CENTER,
                backgroundColorArgb = if (row.isHeaderRow) HEADER_BG_ARGB else null
            )

            // If a horizontal span crosses insertAt, extend it
            for (c in 0 until insertAt) {
                val cell = cells[c]
                if (!cell.isMergedContinuation && cell.colSpan > 1 && c + cell.colSpan > insertAt) {
                    cells[c] = cell.copy(colSpan = cell.colSpan + 1)
                    newCell = newCell.copy(text = "", mergedIntoCellId = cell.id)
                    break
                } else if (cell.mergedIntoCellId != null) {
                    val anchorPos = locateCell(table, cell.mergedIntoCellId)
                    if (anchorPos != null && anchorPos.colIndex + anchorPos.cell.colSpan > insertAt) {
                        newCell = newCell.copy(text = "", mergedIntoCellId = anchorPos.cell.id)
                        break
                    }
                }
            }

            cells.add(insertAt, newCell)
            row.copy(cells = cells)
        }

        val updatedWeights = table.resolvedColumnWeights.toMutableList().apply {
            add(insertAt, 1f)
        }

        return table.copy(rows = updatedRows, columnWeights = updatedWeights)
    }

    /**
     * Deletes a column safely, splitting any horizontal spans touching [colIndex] first.
     */
    fun deleteColumn(table: TableBlock, colIndex: Int? = null): TableBlock {
        val cols = table.columnCount
        if (cols <= 1) return table
        val targetCol = (colIndex ?: (cols - 1)).coerceIn(0, cols - 1)

        var working = table
        val touchingAnchors = working.rows
            .mapNotNull { row -> row.cells.getOrNull(targetCol) }
            .mapNotNull { cell ->
                val id = cell.mergedIntoCellId ?: cell.id
                locateCell(working, id)?.takeIf { it.cell.colSpan > 1 }?.cell?.id
            }
            .distinct()

        for (anchorId in touchingAnchors) {
            working = splitCell(working, anchorId)
        }

        val updatedRows = working.rows.map { row ->
            row.copy(cells = row.cells.filterIndexed { index, _ -> index != targetCol })
        }
        val updatedWeights = working.resolvedColumnWeights.filterIndexed { index, _ -> index != targetCol }

        return working.copy(rows = updatedRows, columnWeights = updatedWeights)
    }

    fun updateBorders(table: TableBlock, borders: TableBorders): TableBlock =
        table.copy(borders = borders)

    fun updateCellPadding(table: TableBlock, padding: TableCellPadding): TableBlock =
        table.copy(cellPadding = padding)

    fun updateCellShading(table: TableBlock, cellId: String, colorArgb: Long?): TableBlock {
        val anchorId = locateCell(table, cellId)?.cell?.id ?: cellId
        return table.copy(
            rows = table.rows.map { row ->
                row.copy(cells = row.cells.map { cell ->
                    if (cell.id == anchorId) cell.copy(backgroundColorArgb = colorArgb) else cell
                })
            }
        )
    }

    fun adjustColumnWeight(table: TableBlock, colIndex: Int, delta: Float): TableBlock {
        val weights = table.resolvedColumnWeights.toMutableList()
        if (colIndex !in weights.indices) return table
        weights[colIndex] = (weights[colIndex] + delta).coerceIn(0.45f, 2.8f)
        return table.copy(columnWeights = weights)
    }

    fun distributeColumnsEvenly(table: TableBlock): TableBlock {
        val cols = table.columnCount.coerceAtLeast(1)
        return table.copy(columnWeights = List(cols) { 1f })
    }
}
