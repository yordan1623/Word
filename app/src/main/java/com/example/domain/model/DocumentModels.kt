package com.example.domain.model

import com.example.ui.theme.DocumentFonts
import java.util.UUID

enum class TextScript {
    NONE,
    SUBSCRIPT,
    SUPERSCRIPT
}

enum class TextAlignment(val labelEs: String) {
    LEFT("Izquierda"),
    CENTER("Centrar"),
    RIGHT("Derecha"),
    JUSTIFY("Justificar")
}

enum class ParagraphStyleType(val labelEs: String, val previewText: String) {
    HEADING_1("Título 1", "Título 1"),
    NORMAL("Normal", "AaBBCal"),
    SUBTITLE("Subtítulo", "Subtítulo"),
    HEADING_2("Título 2", "Título 2"),
    QUOTE("Cita", "“Cita”")
}

enum class ListStyleType {
    NONE,
    BULLET,
    NUMBERED
}

enum class MarginPreset(
    val labelEs: String,
    val horizontalDp: Float,
    val verticalDp: Float,
    val rulerStartInch: Float,
    val rulerEndInch: Float
) {
    NORMAL("Normal", 28f, 30f, 0.5f, 5.5f),
    NARROW("Estrecho", 14f, 16f, 0.25f, 5.75f),
    MODERATE("Moderado", 20f, 26f, 0.4f, 5.6f),
    WIDE("Ancho", 40f, 34f, 0.85f, 5.15f)
}

enum class PageOrientation(val labelEs: String) {
    PORTRAIT("Vertical"),
    LANDSCAPE("Horizontal")
}

enum class PageSizePreset(val labelEs: String, val contentHeightBudgetDp: Float, val aspectRatio: Float) {
    LETTER("Carta (8.5\" × 11\")", 470f, 0.772f),
    A4("A4 (210 × 297 mm)", 500f, 0.707f),
    LEGAL("Oficio (8.5\" × 14\")", 580f, 0.607f)
}

enum class ViewLayoutMode(val labelEs: String) {
    PRINT_LAYOUT("Diseño de impresión"),
    CONTINUOUS_FLOW("Flujo continuo")
}

enum class DocumentThemePreset(
    val labelEs: String,
    val primaryHeadingArgb: Long,
    val accentBorderArgb: Long,
    val headerFillArgb: Long,
    val fontFamily: String
) {
    OFFICE_CLASSIC("Clásico", 0xFF1F497DL, 0xFF3E4551L, 0xFFF2F4F8L, DocumentFonts.CALIBRI),
    MODERN_TEAL("Moderno", 0xFF00695CL, 0xFF00695CL, 0xFFE6F4F1L, DocumentFonts.INTER),
    ACADEMIC_SERIF("Académico", 0xFF7B1F32L, 0xFF6B3A44L, 0xFFF7EEF0L, DocumentFonts.MERRIWEATHER),
    GRAPHITE_EXEC("Grafito", 0xFF2E3A48L, 0xFF37474FL, 0xFFECEFF3L, DocumentFonts.INTER)
}

data class TextStyleFormat(
    val fontFamily: String = DocumentFonts.CALIBRI,
    val fontSizePt: Float = 12f,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val isStrikethrough: Boolean = false,
    val script: TextScript = TextScript.NONE,
    val letterSpacingSp: Float = 0f,
    val textColorArgb: Long = 0xFF1A1C20L,
    val highlightColorArgb: Long? = null
)

data class TextRun(
    val text: String,
    val format: TextStyleFormat = TextStyleFormat()
)

sealed interface DocumentBlock {
    val id: String
}

data class ParagraphBlock(
    override val id: String = UUID.randomUUID().toString(),
    val runs: List<TextRun> = listOf(TextRun("")),
    val styleType: ParagraphStyleType = ParagraphStyleType.NORMAL,
    val alignment: TextAlignment = TextAlignment.LEFT,
    val listType: ListStyleType = ListStyleType.NONE,
    val lineSpacing: Float = 1.15f,
    val indentLevel: Int = 0,
    val firstLineIndentDp: Float = 0f,
    val leftIndentDp: Float = 0f,
    val rightIndentDp: Float = 0f,
    val spaceBeforeDp: Float = 0f,
    val spaceAfterDp: Float = 6f
) : DocumentBlock {
    val plainText: String
        get() = runs.joinToString(separator = "") { it.text }
}

enum class TableBorderStyle(val labelEs: String) {
    ALL_GRID("Todos"),
    OUTSIDE_ONLY("Exterior"),
    HORIZONTAL_ONLY("Horizontales"),
    NONE("Sin bordes")
}

enum class TableBorderLineType(val labelEs: String) {
    SOLID("Sólido"),
    DASHED("Discontinuo"),
    DOUBLE("Doble")
}

enum class TableCellPadding(val labelEs: String, val horizontalDp: Float, val verticalDp: Float) {
    COMPACT("Compacto", 4f, 4f),
    NORMAL("Normal", 6f, 7f),
    RELAXED("Amplio", 10f, 11f)
}

data class TableBorders(
    val style: TableBorderStyle = TableBorderStyle.ALL_GRID,
    val lineType: TableBorderLineType = TableBorderLineType.SOLID,
    val widthDp: Float = 1f,
    val colorArgb: Long = 0xFF3E4551L
)

data class TableCellModel(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val alignment: TextAlignment = TextAlignment.CENTER,
    val backgroundColorArgb: Long? = null,
    val textColorArgb: Long = 0xFF1A1C20L,
    val fontSizePt: Float = 12f,
    val colSpan: Int = 1,
    val rowSpan: Int = 1,
    val mergedIntoCellId: String? = null
) {
    val isMergedContinuation: Boolean
        get() = mergedIntoCellId != null

    val isMergedAnchor: Boolean
        get() = !isMergedContinuation && (colSpan > 1 || rowSpan > 1)
}

data class TableRowModel(
    val id: String = UUID.randomUUID().toString(),
    val cells: List<TableCellModel>,
    val isHeaderRow: Boolean = false
)

data class TableBlock(
    override val id: String = UUID.randomUUID().toString(),
    val caption: String = "",
    val rows: List<TableRowModel>,
    val borders: TableBorders = TableBorders(),
    val columnWeights: List<Float> = emptyList(),
    val cellPadding: TableCellPadding = TableCellPadding.NORMAL,
    val bandedRows: Boolean = false
) : DocumentBlock {
    val columnCount: Int
        get() = rows.maxOfOrNull { it.cells.size } ?: 0

    val resolvedColumnWeights: List<Float>
        get() {
            val cols = columnCount.coerceAtLeast(1)
            return if (columnWeights.size == cols && columnWeights.all { it > 0.1f }) {
                columnWeights
            } else {
                List(cols) { 1f }
            }
        }
}

data class PageBreakBlock(
    override val id: String = UUID.randomUUID().toString()
) : DocumentBlock

data class DividerBlock(
    override val id: String = UUID.randomUUID().toString()
) : DocumentBlock

data class PageSetup(
    val marginPreset: MarginPreset = MarginPreset.NORMAL,
    val orientation: PageOrientation = PageOrientation.PORTRAIT,
    val pageSize: PageSizePreset = PageSizePreset.LETTER,
    val showRulers: Boolean = true,
    val themePreset: DocumentThemePreset = DocumentThemePreset.OFFICE_CLASSIC,
    val pageBackgroundArgb: Long = 0xFFFFFFFFL,
    val leftMarginDp: Float? = null,
    val rightMarginDp: Float? = null,
    val topMarginDp: Float? = null,
    val bottomMarginDp: Float? = null
) {
    val resolvedLeftMarginDp: Float
        get() = (leftMarginDp ?: marginPreset.horizontalDp).coerceIn(8f, 110f)

    val resolvedRightMarginDp: Float
        get() = (rightMarginDp ?: marginPreset.horizontalDp).coerceIn(8f, 110f)

    val resolvedTopMarginDp: Float
        get() = (topMarginDp ?: marginPreset.verticalDp).coerceIn(8f, 110f)

    val resolvedBottomMarginDp: Float
        get() = (bottomMarginDp ?: marginPreset.verticalDp).coerceIn(8f, 110f)

    val hasCustomMargins: Boolean
        get() = leftMarginDp != null || rightMarginDp != null || topMarginDp != null || bottomMarginDp != null
}

data class DocumentModel(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Documento1.docx",
    val language: String = "Español (España)",
    val pageSetup: PageSetup = PageSetup(),
    val blocks: List<DocumentBlock> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class DocumentSummary(
    val id: String,
    val title: String,
    val language: String = "Español (España)",
    val previewSnippet: String,
    val wordCount: Int,
    val pageCount: Int = 1,
    val tableCount: Int = 0,
    val isPinned: Boolean = false,
    val updatedAt: Long
)

data class DocumentRevisionSummary(
    val id: String,
    val documentId: String,
    val label: String,
    val wordCount: Int,
    val createdAt: Long
)

data class DocumentStats(
    val wordCount: Int,
    val charCount: Int,
    val charNoSpacesCount: Int,
    val paragraphCount: Int,
    val tableCount: Int,
    val pageCount: Int,
    val readingTimeMinutes: Int
)

data class DocumentPage(
    val pageNumber: Int,
    val totalPages: Int,
    val blocks: List<DocumentBlock>
)

data class SearchMatch(
    val blockId: String,
    val cellId: String? = null,
    val startIndex: Int,
    val endIndex: Int
)

data class ProofingIssue(
    val blockId: String,
    val snippet: String,
    val suggestion: String,
    val reason: String
)
