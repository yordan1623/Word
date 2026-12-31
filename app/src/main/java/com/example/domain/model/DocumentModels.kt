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
    HEADING_3("Título 3", "Título 3"),
    HEADING_4("Título 4", "Título 4"),
    HEADING_5("Título 5", "Título 5"),
    QUOTE("Cita", "“Cita”")
}

enum class ListStyleType {
    NONE,
    BULLET,
    NUMBERED
}

enum class MarginPreset(
    val labelEs: String,
    val horizontalCm: Float,
    val verticalCm: Float,
    val horizontalDp: Float,
    val verticalDp: Float,
    val rulerStartInch: Float,
    val rulerEndInch: Float
) {
    // Classic Microsoft Word standard margins (2.5 cm top/bottom, 3.0 cm left/right)
    NORMAL("Normal", 3.0f, 2.5f, 42f, 35f, 0.5f, 5.5f),
    APA_ONE_INCH("APA (2,54 cm)", 2.54f, 2.54f, 36f, 36f, 0.5f, 5.5f),
    NARROW("Estrecho", 1.27f, 1.27f, 18f, 18f, 0.25f, 5.75f),
    MODERATE("Moderado", 1.91f, 2.54f, 27f, 36f, 0.4f, 5.6f),
    WIDE("Ancho", 5.08f, 2.54f, 64f, 36f, 0.85f, 5.15f)
}

enum class PageOrientation(val labelEs: String) {
    PORTRAIT("Vertical"),
    LANDSCAPE("Horizontal")
}

/**
 * Standard print & word-processing paper formats with exact physical dimensions (mm & pt)
 * and portrait height-to-width aspect ratios. Default document format is ISO A4 (1:1.414).
 */
enum class PageSizePreset(
    val shortLabelEs: String,
    val labelEs: String,
    val dimensionsSubtitleEs: String,
    val widthMm: Float,
    val heightMm: Float,
    val widthPt: Float,
    val heightPt: Float,
    val contentHeightBudgetDp: Float
) {
    A4(
        shortLabelEs = "A4",
        labelEs = "A4 (210 × 297 mm)",
        dimensionsSubtitleEs = "210 × 297 mm · 595.3 × 841.9 pt · 1:1.414",
        widthMm = 210.0f,
        heightMm = 297.0f,
        widthPt = 595.28f,
        heightPt = 841.89f,
        contentHeightBudgetDp = 505f
    ),
    LETTER(
        shortLabelEs = "Carta",
        labelEs = "Carta (215.9 × 279.4 mm)",
        dimensionsSubtitleEs = "8.5 × 11 in · 612 × 792 pt · 1:1.294",
        widthMm = 215.9f,
        heightMm = 279.4f,
        widthPt = 612.0f,
        heightPt = 792.0f,
        contentHeightBudgetDp = 475f
    ),
    LEGAL(
        shortLabelEs = "Legal",
        labelEs = "Legal (215.9 × 355.6 mm)",
        dimensionsSubtitleEs = "8.5 × 14 in · 612 × 1008 pt · 1:1.647",
        widthMm = 215.9f,
        heightMm = 355.6f,
        widthPt = 612.0f,
        heightPt = 1008.0f,
        contentHeightBudgetDp = 605f
    ),
    EXECUTIVE(
        shortLabelEs = "Ejecutivo",
        labelEs = "Ejecutivo (184.15 × 266.7 mm)",
        dimensionsSubtitleEs = "7.25 × 10.5 in · 522 × 756 pt · 1:1.448",
        widthMm = 184.15f,
        heightMm = 266.7f,
        widthPt = 522.0f,
        heightPt = 756.0f,
        contentHeightBudgetDp = 454f
    ),
    A5(
        shortLabelEs = "A5",
        labelEs = "A5 (148 × 210 mm)",
        dimensionsSubtitleEs = "148 × 210 mm · 419.5 × 595.3 pt · 1:1.419",
        widthMm = 148.0f,
        heightMm = 210.0f,
        widthPt = 419.53f,
        heightPt = 595.28f,
        contentHeightBudgetDp = 357f
    );

    /** Portrait width / height ratio (e.g., A4 = 0.7071 -> 1:1.414). */
    val aspectRatio: Float
        get() = widthMm / heightMm

    /** Portrait height / width ratio (e.g., A4 = 1.414, Letter = 1.294, Legal = 1.647, Executive = 1.448, A5 = 1.419). */
    val heightToWidthRatio: Float
        get() = heightMm / widthMm

    /**
     * Proportional margin scaling factor relative to A4 width (210 mm) so compact
     * formats like A5 and Executive preserve generous writable area.
     */
    val marginScaleFactor: Float
        get() = (widthMm / 210.0f).coerceIn(0.68f, 1.0f)

    fun effectiveWidthMm(orientation: PageOrientation): Float =
        if (orientation == PageOrientation.LANDSCAPE) heightMm else widthMm

    fun effectiveHeightMm(orientation: PageOrientation): Float =
        if (orientation == PageOrientation.LANDSCAPE) widthMm else heightMm

    fun effectiveWidthCm(orientation: PageOrientation): Float =
        effectiveWidthMm(orientation) / 10f

    fun effectiveHeightCm(orientation: PageOrientation): Float =
        effectiveHeightMm(orientation) / 10f

    fun effectiveWidthPt(orientation: PageOrientation): Float =
        if (orientation == PageOrientation.LANDSCAPE) heightPt else widthPt

    fun effectiveHeightPt(orientation: PageOrientation): Float =
        if (orientation == PageOrientation.LANDSCAPE) widthPt else heightPt

    fun effectiveAspectRatio(orientation: PageOrientation): Float =
        effectiveWidthPt(orientation) / effectiveHeightPt(orientation)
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
    val format: TextStyleFormat = TextStyleFormat(),
    val citationSourceId: String? = null,
    val citationPage: String? = null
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

enum class ImageWrapMode(
    val labelEs: String,
    val shortLabelEs: String,
    val descriptionEs: String
) {
    IN_LINE(
        labelEs = "En línea con el texto",
        shortLabelEs = "En línea",
        descriptionEs = "Fluye como un elemento dentro del párrafo"
    ),
    SQUARE(
        labelEs = "Cuadrado",
        shortLabelEs = "Cuadrado",
        descriptionEs = "El texto rodea la imagen en un contorno rectangular"
    ),
    TIGHT(
        labelEs = "Estrecho",
        shortLabelEs = "Estrecho",
        descriptionEs = "El texto se ajusta de cerca al contorno de la imagen"
    ),
    IN_FRONT(
        labelEs = "Delante del texto",
        shortLabelEs = "Delante",
        descriptionEs = "Flota sobre el texto sin desplazar el contenido"
    ),
    BEHIND(
        labelEs = "Detrás del texto",
        shortLabelEs = "Detrás",
        descriptionEs = "Se ubica detrás del texto como fondo o marca de agua"
    );

    val isFloating: Boolean
        get() = this != IN_LINE

    val wrapsAdjacentText: Boolean
        get() = this == SQUARE || this == TIGHT
}

data class ImageBlock(
    override val id: String = UUID.randomUUID().toString(),
    val localFilePath: String,
    val caption: String = "",
    val naturalWidthPx: Int = 800,
    val naturalHeightPx: Int = 600,
    val widthDp: Float = 200f,
    val heightDp: Float = 150f,
    val lockAspectRatio: Boolean = true,
    val wrapMode: ImageWrapMode = ImageWrapMode.IN_LINE,
    val alignment: TextAlignment = TextAlignment.CENTER,
    val offsetXFraction: Float = 0.08f,
    val offsetYDp: Float = 24f,
    val wrapMarginDp: Float = 12f,
    val opacity: Float = 1.0f
) : DocumentBlock {
    val naturalAspectRatio: Float
        get() = if (naturalHeightPx > 0) {
            (naturalWidthPx.toFloat() / naturalHeightPx.toFloat()).coerceIn(0.2f, 5.0f)
        } else {
            1.333f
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
    val pageSize: PageSizePreset = PageSizePreset.A4,
    val showRulers: Boolean = true,
    val themePreset: DocumentThemePreset = DocumentThemePreset.OFFICE_CLASSIC,
    val pageBackgroundArgb: Long = 0xFFFFFFFFL,
    val leftMarginDp: Float? = null,
    val rightMarginDp: Float? = null,
    val topMarginDp: Float? = null,
    val bottomMarginDp: Float? = null,
    val showPageNumbers: Boolean = false,
    val pageNumberPosition: PageNumberPosition = PageNumberPosition.BOTTOM_RIGHT
) {
    companion object {
        const val POINTS_PER_CM = 28.346457f
        private const val REFERENCE_CANVAS_WIDTH_DP = 360f
    }

    val effectiveWidthPt: Float
        get() = pageSize.effectiveWidthPt(orientation)

    val effectiveHeightPt: Float
        get() = pageSize.effectiveHeightPt(orientation)

    private val effectiveMarginScale: Float
        get() = if (marginPreset == MarginPreset.APA_ONE_INCH) 1.0f else pageSize.marginScaleFactor

    val resolvedLeftMarginDp: Float
        get() = (leftMarginDp ?: (marginPreset.horizontalDp * effectiveMarginScale)).coerceIn(8f, 110f)

    val resolvedRightMarginDp: Float
        get() = (rightMarginDp ?: (marginPreset.horizontalDp * effectiveMarginScale)).coerceIn(8f, 110f)

    val resolvedTopMarginDp: Float
        get() = (topMarginDp ?: (marginPreset.verticalDp * effectiveMarginScale)).coerceIn(8f, 110f)

    val resolvedBottomMarginDp: Float
        get() = (bottomMarginDp ?: (marginPreset.verticalDp * effectiveMarginScale)).coerceIn(8f, 110f)

    val resolvedLeftMarginCm: Float
        get() = if (leftMarginDp != null) {
            (leftMarginDp / REFERENCE_CANVAS_WIDTH_DP) * pageSize.effectiveWidthCm(orientation)
        } else {
            marginPreset.horizontalCm * effectiveMarginScale
        }

    val resolvedRightMarginCm: Float
        get() = if (rightMarginDp != null) {
            (rightMarginDp / REFERENCE_CANVAS_WIDTH_DP) * pageSize.effectiveWidthCm(orientation)
        } else {
            marginPreset.horizontalCm * effectiveMarginScale
        }

    val resolvedTopMarginCm: Float
        get() = if (topMarginDp != null) {
            (topMarginDp / REFERENCE_CANVAS_WIDTH_DP) * pageSize.effectiveWidthCm(orientation)
        } else {
            marginPreset.verticalCm * effectiveMarginScale
        }

    val resolvedBottomMarginCm: Float
        get() = if (bottomMarginDp != null) {
            (bottomMarginDp / REFERENCE_CANVAS_WIDTH_DP) * pageSize.effectiveWidthCm(orientation)
        } else {
            marginPreset.verticalCm * effectiveMarginScale
        }

    val resolvedLeftMarginPt: Float
        get() = (resolvedLeftMarginCm * POINTS_PER_CM).coerceIn(22f, effectiveWidthPt * 0.34f)

    val resolvedRightMarginPt: Float
        get() = (resolvedRightMarginCm * POINTS_PER_CM).coerceIn(22f, effectiveWidthPt * 0.34f)

    val resolvedTopMarginPt: Float
        get() = (resolvedTopMarginCm * POINTS_PER_CM).coerceIn(22f, effectiveHeightPt * 0.32f)

    val resolvedBottomMarginPt: Float
        get() = (resolvedBottomMarginCm * POINTS_PER_CM).coerceIn(22f, effectiveHeightPt * 0.32f)

    val usableWidthPt: Float
        get() = (effectiveWidthPt - resolvedLeftMarginPt - resolvedRightMarginPt).coerceAtLeast(160f)

    val usableHeightPt: Float
        get() = (effectiveHeightPt - resolvedTopMarginPt - resolvedBottomMarginPt).coerceAtLeast(180f)

    val hasCustomMargins: Boolean
        get() = leftMarginDp != null || rightMarginDp != null || topMarginDp != null || bottomMarginDp != null
}

data class DocumentModel(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Documento1.docx",
    val language: String = "Español (España)",
    val pageSetup: PageSetup = PageSetup(),
    val blocks: List<DocumentBlock> = emptyList(),
    val academicConfig: AcademicDocumentConfig = AcademicDocumentConfig(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    /**
     * Returns true when the document already contains any user-visible content
     * (non-blank paragraph text, tables, images, dividers, or a table of contents).
     */
    fun hasAnyContent(): Boolean = blocks.any { block ->
        when (block) {
            is ParagraphBlock -> block.plainText.isNotBlank()
            is TableBlock -> true
            is ImageBlock -> true
            is DividerBlock -> true
            is TableOfContentsBlock -> true
            is PageBreakBlock -> false
        }
    }
}

data class DocumentSummary(
    val id: String,
    val title: String,
    val language: String = "Español (España)",
    val previewSnippet: String,
    val wordCount: Int,
    val pageCount: Int = 1,
    val tableCount: Int = 0,
    val isPinned: Boolean = false,
    val academicFormat: AcademicFormatStyle = AcademicFormatStyle.NONE,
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
