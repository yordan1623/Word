package com.example.domain.engine

import com.example.domain.model.AcademicDocumentConfig
import com.example.domain.model.AcademicFormatStyle
import com.example.domain.model.AcademicSource
import com.example.domain.model.AcademicSourceType
import com.example.domain.model.ApaCoverPageData
import com.example.domain.model.DocumentBlock
import com.example.domain.model.DocumentModel
import com.example.domain.model.MarginPreset
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.PageNumberPosition
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSetup
import com.example.domain.model.PageSizePreset
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.domain.model.TextStyleFormat
import com.example.ui.theme.DocumentFonts
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

data class ParsedAuthorName(
    val surname: String,
    val givenNames: List<String>
) {
    fun apaBibliographyFormat(): String {
        if (givenNames.isEmpty()) return surname
        val initials = givenNames
            .filter { it.isNotBlank() }
            .joinToString(" ") { "${it.first().uppercaseChar()}." }
        return if (initials.isBlank()) surname else "$surname, $initials"
    }

    fun vancouverFormat(): String {
        if (givenNames.isEmpty()) return surname
        val initials = givenNames
            .filter { it.isNotBlank() }
            .joinToString("") { it.first().uppercaseChar().toString() }
        return if (initials.isBlank()) surname else "$surname $initials"
    }
}

data class CitationOccurrence(
    val blockId: String,
    val runIndex: Int,
    val sourceId: String,
    val renderedText: String,
    val snippet: String,
    val sequenceNumber: Int?
)

data class SourceValidationResult(
    val fieldErrors: Map<String, String> = emptyMap()
) {
    val isValid: Boolean get() = fieldErrors.isEmpty()
}

/**
 * Offline Academic Formatting, Citation & Auto-Reference Engine supporting APA 7 and Vancouver.
 * Dynamically updates in-text citation numbering/labels and the References section whenever
 * citations are added, moved, deleted, or when switching styles.
 */
object AcademicCitationEngine {

    const val AUTO_REF_PREFIX = "auto_ref_"
    const val AUTO_REF_PAGEBREAK_ID = "auto_ref_pagebreak"
    const val AUTO_REF_HEADING_ID = "auto_ref_heading"
    const val APA_COVER_PREFIX = "apa_cover_"
    const val APA_COVER_PAGEBREAK_ID = "apa_cover_pagebreak"

    /** Exact 0.5-inch hanging indent in logical points/dp (36 pt = 720 twips = 1.27 cm). */
    const val APA_HANGING_INDENT_DP = 36f
    const val APA_DOUBLE_LINE_SPACING = 2.0f

    fun isAutoReferenceBlock(block: DocumentBlock): Boolean = block.id.startsWith(AUTO_REF_PREFIX)

    fun isApaCoverBlock(block: DocumentBlock): Boolean = block.id.startsWith(APA_COVER_PREFIX)

    fun validateSource(source: AcademicSource): SourceValidationResult {
        val errors = linkedMapOf<String, String>()
        if (source.authors.trim().isEmpty()) {
            errors["authors"] = "Ingresa al menos un autor o entidad (ej. García, María)."
        }
        if (source.title.trim().isEmpty()) {
            errors["title"] = "Ingresa el título de la fuente."
        }
        val cleanYear = source.year.trim()
        if (cleanYear.isNotEmpty() && !cleanYear.equals("s. f.", ignoreCase = true) && !Regex("^\\d{4}$").matches(cleanYear)) {
            errors["year"] = "Usa un año de 4 dígitos (ej. 2024) o déjalo vacío."
        }
        when (source.type) {
            AcademicSourceType.BOOK -> {
                if (source.containerOrPublisher.trim().isEmpty()) {
                    errors["containerOrPublisher"] = "Ingresa la editorial del libro."
                }
            }
            AcademicSourceType.ARTICLE -> {
                if (source.containerOrPublisher.trim().isEmpty()) {
                    errors["containerOrPublisher"] = "Ingresa el nombre de la revista."
                }
            }
            AcademicSourceType.WEB_PAGE -> {
                if (source.urlOrDoi.trim().isEmpty()) {
                    errors["urlOrDoi"] = "Ingresa la URL de la página web."
                }
            }
            AcademicSourceType.THESIS -> {
                if (source.containerOrPublisher.trim().isEmpty()) {
                    errors["containerOrPublisher"] = "Ingresa la universidad o institución."
                }
            }
        }
        return SourceValidationResult(errors)
    }

    fun parseAuthors(rawAuthors: String): List<ParsedAuthorName> {
        val entries = rawAuthors
            .split(';', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (entries.isEmpty()) return listOf(ParsedAuthorName("Anónimo", emptyList()))

        return entries.map { entry ->
            if (entry.contains(',')) {
                val parts = entry.split(',', limit = 2)
                val surname = parts[0].trim().ifEmpty { "Anónimo" }
                val given = parts.getOrNull(1)
                    ?.trim()
                    ?.split(Regex("\\s+"))
                    ?.filter { it.isNotBlank() }
                    ?: emptyList()
                ParsedAuthorName(surname = surname, givenNames = given)
            } else {
                val tokens = entry.split(Regex("\\s+")).filter { it.isNotBlank() }
                if (tokens.size == 1) {
                    ParsedAuthorName(surname = tokens[0], givenNames = emptyList())
                } else {
                    ParsedAuthorName(
                        surname = tokens.last(),
                        givenNames = tokens.dropLast(1)
                    )
                }
            }
        }
    }

    fun createAcademicDocument(
        style: AcademicFormatStyle,
        title: String,
        coverPage: ApaCoverPageData = ApaCoverPageData(),
        includeCoverPage: Boolean = (style == AcademicFormatStyle.APA_7)
    ): DocumentModel {
        val now = System.currentTimeMillis()
        val cleanTitle = if (title.endsWith(".docx", ignoreCase = true)) title else "$title.docx"
        val resolvedCover = coverPage.copy(
            paperTitle = coverPage.paperTitle.ifBlank { cleanTitle.removeSuffix(".docx") },
            date = coverPage.date.ifBlank { PeruvianDocumentGenerator.defaultTodaySpanish() }
        )
        val bodyFmt = academicBodyFormat(style)
        val headingFmt = academicHeadingFormat(ParagraphStyleType.HEADING_1, style)

        val initialBodyBlocks = mutableListOf<DocumentBlock>()
        if (style == AcademicFormatStyle.APA_7) {
            initialBodyBlocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun(resolvedCover.paperTitle, headingFmt)),
                    styleType = ParagraphStyleType.HEADING_1,
                    alignment = TextAlignment.CENTER,
                    lineSpacing = APA_DOUBLE_LINE_SPACING,
                    spaceBeforeDp = 0f,
                    spaceAfterDp = 6f
                )
            )
            initialBodyBlocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun("Escribe aquí la introducción del trabajo académico.", bodyFmt)),
                    styleType = ParagraphStyleType.NORMAL,
                    alignment = TextAlignment.LEFT,
                    lineSpacing = APA_DOUBLE_LINE_SPACING,
                    firstLineIndentDp = APA_HANGING_INDENT_DP,
                    spaceBeforeDp = 0f,
                    spaceAfterDp = 0f
                )
            )
        } else if (style == AcademicFormatStyle.VANCOUVER) {
            initialBodyBlocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun(resolvedCover.paperTitle, headingFmt)),
                    styleType = ParagraphStyleType.HEADING_1,
                    alignment = TextAlignment.LEFT,
                    lineSpacing = 1.5f,
                    spaceBeforeDp = 2f,
                    spaceAfterDp = 8f
                )
            )
            initialBodyBlocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun("Escribe aquí el desarrollo del manuscrito e inserta citas numéricas desde la pestaña Referencias.", bodyFmt)),
                    styleType = ParagraphStyleType.NORMAL,
                    alignment = TextAlignment.LEFT,
                    lineSpacing = 1.5f,
                    spaceBeforeDp = 0f,
                    spaceAfterDp = 8f
                )
            )
        } else {
            initialBodyBlocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun("", bodyFmt)),
                    styleType = ParagraphStyleType.NORMAL
                )
            )
        }

        val baseDoc = DocumentModel(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            language = "Español (Perú)",
            pageSetup = PageSetup(
                marginPreset = if (style == AcademicFormatStyle.APA_7) MarginPreset.APA_ONE_INCH else MarginPreset.NORMAL,
                orientation = PageOrientation.PORTRAIT,
                pageSize = PageSizePreset.A4,
                showPageNumbers = style != AcademicFormatStyle.NONE,
                pageNumberPosition = if (style == AcademicFormatStyle.APA_7) {
                    PageNumberPosition.TOP_RIGHT
                } else {
                    PageNumberPosition.BOTTOM_RIGHT
                }
            ),
            blocks = initialBodyBlocks,
            academicConfig = AcademicDocumentConfig(
                style = style,
                coverPage = resolvedCover,
                includeCoverPage = style == AcademicFormatStyle.APA_7 && includeCoverPage,
                sources = emptyList()
            ),
            createdAt = now,
            updatedAt = now
        )

        return applyAcademicFormat(
            document = baseDoc,
            style = style,
            coverPage = resolvedCover,
            includeCoverPage = style == AcademicFormatStyle.APA_7 && includeCoverPage
        )
    }

    /**
     * Applies or switches the academic style (APA 7, Vancouver, or Standard) on an existing document,
     * preserving user text while updating margins, double spacing, page numbers, cover page,
     * in-text citations, and the automatic References list.
     */
    fun applyAcademicFormat(
        document: DocumentModel,
        style: AcademicFormatStyle,
        coverPage: ApaCoverPageData = document.academicConfig.coverPage,
        includeCoverPage: Boolean = if (style == AcademicFormatStyle.APA_7) document.academicConfig.includeCoverPage else false
    ): DocumentModel {
        val updatedConfig = document.academicConfig.copy(
            style = style,
            coverPage = coverPage,
            includeCoverPage = style == AcademicFormatStyle.APA_7 && includeCoverPage
        )

        val updatedPageSetup = when (style) {
            AcademicFormatStyle.APA_7 -> document.pageSetup.copy(
                marginPreset = MarginPreset.APA_ONE_INCH,
                leftMarginDp = null,
                rightMarginDp = null,
                topMarginDp = null,
                bottomMarginDp = null,
                showPageNumbers = true,
                pageNumberPosition = PageNumberPosition.TOP_RIGHT
            )
            AcademicFormatStyle.VANCOUVER -> document.pageSetup.copy(
                showPageNumbers = true,
                pageNumberPosition = PageNumberPosition.BOTTOM_RIGHT
            )
            AcademicFormatStyle.NONE -> document.pageSetup
        }

        // Remove previous auto-generated APA cover blocks so they are regenerated cleanly if enabled
        val withoutCover = document.blocks.filterNot { isApaCoverBlock(it) }
        val styledBody = withoutCover.map { block ->
            if (block is ParagraphBlock && !isAutoReferenceBlock(block)) {
                when (style) {
                    AcademicFormatStyle.APA_7 -> {
                        val isHeading = block.styleType in listOf(
                            ParagraphStyleType.HEADING_1,
                            ParagraphStyleType.HEADING_2,
                            ParagraphStyleType.HEADING_3,
                            ParagraphStyleType.HEADING_4,
                            ParagraphStyleType.HEADING_5
                        )
                        if (isHeading) {
                            applyAcademicHeadingStyle(block, block.styleType, AcademicFormatStyle.APA_7)
                        } else {
                            block.copy(
                                lineSpacing = APA_DOUBLE_LINE_SPACING,
                                spaceBeforeDp = 0f,
                                spaceAfterDp = 0f
                            )
                        }
                    }
                    else -> block
                }
            } else {
                block
            }
        }

        val combinedBlocks = if (style == AcademicFormatStyle.APA_7 && updatedConfig.includeCoverPage) {
            buildApaStudentCoverBlocks(updatedConfig.coverPage, document.title) + styledBody
        } else {
            styledBody
        }

        return synchronizeDocument(
            document.copy(
                pageSetup = updatedPageSetup,
                blocks = combinedBlocks,
                academicConfig = updatedConfig
            )
        )
    }

    fun applyAcademicHeadingStyle(
        paragraph: ParagraphBlock,
        styleType: ParagraphStyleType,
        academicStyle: AcademicFormatStyle
    ): ParagraphBlock {
        if (academicStyle != AcademicFormatStyle.APA_7) {
            return FormattingEngine.applyStylePreset(paragraph, styleType)
        }
        val fmt = academicHeadingFormat(styleType, AcademicFormatStyle.APA_7)
        val updatedRuns = paragraph.runs.map { it.copy(format = fmt) }
        val alignment = when (styleType) {
            ParagraphStyleType.HEADING_1 -> TextAlignment.CENTER
            else -> TextAlignment.LEFT
        }
        val firstLine = when (styleType) {
            ParagraphStyleType.HEADING_4, ParagraphStyleType.HEADING_5 -> APA_HANGING_INDENT_DP
            else -> 0f
        }
        return paragraph.copy(
            runs = FormattingEngine.normalizeRuns(updatedRuns, fmt),
            styleType = styleType,
            alignment = alignment,
            lineSpacing = APA_DOUBLE_LINE_SPACING,
            firstLineIndentDp = firstLine,
            leftIndentDp = 0f,
            spaceBeforeDp = 0f,
            spaceAfterDp = 0f
        )
    }

    fun buildApaStudentCoverBlocks(cover: ApaCoverPageData, fallbackDocTitle: String): List<DocumentBlock> {
        val title = cover.paperTitle.trim().ifEmpty { fallbackDocTitle.removeSuffix(".docx") }
        val student = cover.studentName.trim().ifEmpty { "Nombre del estudiante" }
        val institution = cover.institution.trim().ifEmpty { "Universidad / Facultad" }
        val course = cover.course.trim().ifEmpty { "Curso / Asignatura" }
        val instructor = cover.instructor.trim().ifEmpty { "Docente" }
        val date = cover.date.trim().ifEmpty { PeruvianDocumentGenerator.defaultTodaySpanish() }

        val coverTitleFmt = academicBodyFormat(AcademicFormatStyle.APA_7).copy(isBold = true)
        val coverBodyFmt = academicBodyFormat(AcademicFormatStyle.APA_7)

        return listOf(
            ParagraphBlock(
                id = "${APA_COVER_PREFIX}spacer_top",
                runs = listOf(TextRun("", coverBodyFmt)),
                alignment = TextAlignment.CENTER,
                lineSpacing = APA_DOUBLE_LINE_SPACING,
                spaceBeforeDp = 52f,
                spaceAfterDp = 0f
            ),
            ParagraphBlock(
                id = "${APA_COVER_PREFIX}title",
                runs = listOf(TextRun(title, coverTitleFmt)),
                styleType = ParagraphStyleType.HEADING_1,
                alignment = TextAlignment.CENTER,
                lineSpacing = APA_DOUBLE_LINE_SPACING,
                spaceBeforeDp = 0f,
                spaceAfterDp = 18f
            ),
            ParagraphBlock(
                id = "${APA_COVER_PREFIX}student",
                runs = listOf(TextRun(student, coverBodyFmt)),
                alignment = TextAlignment.CENTER,
                lineSpacing = APA_DOUBLE_LINE_SPACING,
                spaceBeforeDp = 0f,
                spaceAfterDp = 0f
            ),
            ParagraphBlock(
                id = "${APA_COVER_PREFIX}institution",
                runs = listOf(TextRun(institution, coverBodyFmt)),
                alignment = TextAlignment.CENTER,
                lineSpacing = APA_DOUBLE_LINE_SPACING,
                spaceBeforeDp = 0f,
                spaceAfterDp = 0f
            ),
            ParagraphBlock(
                id = "${APA_COVER_PREFIX}course",
                runs = listOf(TextRun(course, coverBodyFmt)),
                alignment = TextAlignment.CENTER,
                lineSpacing = APA_DOUBLE_LINE_SPACING,
                spaceBeforeDp = 0f,
                spaceAfterDp = 0f
            ),
            ParagraphBlock(
                id = "${APA_COVER_PREFIX}instructor",
                runs = listOf(TextRun(instructor, coverBodyFmt)),
                alignment = TextAlignment.CENTER,
                lineSpacing = APA_DOUBLE_LINE_SPACING,
                spaceBeforeDp = 0f,
                spaceAfterDp = 0f
            ),
            ParagraphBlock(
                id = "${APA_COVER_PREFIX}date",
                runs = listOf(TextRun(date, coverBodyFmt)),
                alignment = TextAlignment.CENTER,
                lineSpacing = APA_DOUBLE_LINE_SPACING,
                spaceBeforeDp = 0f,
                spaceAfterDp = 0f
            ),
            PageBreakBlock(id = APA_COVER_PAGEBREAK_ID)
        )
    }

    /**
     * Inserts a tracked in-text citation at [cursorOffset] inside [blockId] and immediately
     * synchronizes numbering and the automatic References section.
     */
    fun insertCitation(
        document: DocumentModel,
        blockId: String,
        cursorOffset: Int,
        sourceId: String,
        pageNumber: String? = null
    ): Pair<DocumentModel, Int> {
        val source = document.academicConfig.sources.firstOrNull { it.id == sourceId }
            ?: return document to cursorOffset
        val effectiveStyle = if (document.academicConfig.style == AcademicFormatStyle.NONE) {
            AcademicFormatStyle.APA_7
        } else {
            document.academicConfig.style
        }
        val cleanPage = pageNumber?.trim()?.takeIf { it.isNotEmpty() }

        var insertedEndOffset = cursorOffset
        val updatedBlocks = document.blocks.map { blk ->
            if (blk is ParagraphBlock && blk.id == blockId && !isAutoReferenceBlock(blk)) {
                val plain = blk.plainText
                val safeOffset = cursorOffset.coerceIn(0, plain.length)
                val baseFormat = FormattingEngine.extractFormatAt(blk, safeOffset)
                val needsLeadingSpace = safeOffset > 0 && !plain[safeOffset - 1].isWhitespace() && plain[safeOffset - 1] != '('
                val beforeRuns = sliceRunsForInsert(blk.runs, 0, safeOffset)
                val afterRuns = sliceRunsForInsert(blk.runs, safeOffset, plain.length)

                val placeholderText = if (effectiveStyle == AcademicFormatStyle.VANCOUVER) "(?)" else "(${source.title})"
                val combined = mutableListOf<TextRun>()
                combined.addAll(beforeRuns)
                if (needsLeadingSpace) {
                    combined.add(TextRun(" ", baseFormat))
                }
                combined.add(
                    TextRun(
                        text = placeholderText,
                        format = baseFormat,
                        citationSourceId = source.id,
                        citationPage = cleanPage
                    )
                )
                combined.addAll(afterRuns)
                blk.copy(runs = FormattingEngine.normalizeRuns(combined, baseFormat))
            } else {
                blk
            }
        }

        val withStyle = document.copy(
            blocks = updatedBlocks,
            academicConfig = document.academicConfig.copy(style = effectiveStyle)
        )
        val synced = synchronizeDocument(withStyle)

        // Compute exact caret offset immediately after the inserted citation token
        val targetPara = synced.blocks.filterIsInstance<ParagraphBlock>().firstOrNull { it.id == blockId }
        if (targetPara != null) {
            var pos = 0
            for (r in targetPara.runs) {
                pos += r.text.length
                if (r.citationSourceId == sourceId && pos >= cursorOffset) {
                    insertedEndOffset = pos
                    break
                }
            }
        }
        return synced to insertedEndOffset
    }

    /**
     * Removes a specific citation run occurrence from [blockId] and automatically renumbers
     * remaining citations and rebuilds the References list.
     */
    fun removeCitationOccurrence(
        document: DocumentModel,
        blockId: String,
        runIndex: Int
    ): DocumentModel {
        val updatedBlocks = document.blocks.map { blk ->
            if (blk is ParagraphBlock && blk.id == blockId && runIndex in blk.runs.indices) {
                val mutable = blk.runs.toMutableList()
                val removed = mutable.removeAt(runIndex)
                // Clean up redundant double space left by removing an inline citation
                if (runIndex - 1 in mutable.indices && mutable[runIndex - 1].text.endsWith(" ")) {
                    val prev = mutable[runIndex - 1]
                    mutable[runIndex - 1] = prev.copy(text = prev.text.dropLast(1))
                }
                blk.copy(runs = FormattingEngine.normalizeRuns(mutable, removed.format))
            } else {
                blk
            }
        }
        return synchronizeDocument(document.copy(blocks = updatedBlocks))
    }

    /**
     * Moves a non-reference paragraph block up (-1) or down (+1) and immediately resynchronizes
     * citation numbering (e.g. Vancouver order-of-appearance) and References order.
     */
    fun moveBlockAndSynchronize(
        document: DocumentModel,
        blockId: String,
        directionDelta: Int
    ): DocumentModel {
        val bodyBlocks = document.blocks.filterNot { isAutoReferenceBlock(it) }.toMutableList()
        val idx = bodyBlocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return document
        val targetIdx = (idx + directionDelta).coerceIn(0, bodyBlocks.lastIndex)
        if (targetIdx == idx) return document
        // Never move above an APA cover page break
        val coverEndIdx = bodyBlocks.indexOfLast { isApaCoverBlock(it) }
        if (targetIdx <= coverEndIdx) return document

        val item = bodyBlocks.removeAt(idx)
        bodyBlocks.add(targetIdx, item)
        val refBlocks = document.blocks.filter { isAutoReferenceBlock(it) }
        return synchronizeDocument(document.copy(blocks = bodyBlocks + refBlocks))
    }

    /**
     * Lists every active citation occurrence in document reading order.
     */
    fun listCitationOccurrences(document: DocumentModel): List<CitationOccurrence> {
        val style = document.academicConfig.style
        val sourceMap = document.academicConfig.sources.associateBy { it.id }
        val vancouverNumbers = linkedMapOf<String, Int>()
        val result = mutableListOf<CitationOccurrence>()

        document.blocks
            .filterIsInstance<ParagraphBlock>()
            .filterNot { isAutoReferenceBlock(it) }
            .forEach { para ->
                para.runs.forEachIndexed { rIdx, run ->
                    val srcId = run.citationSourceId ?: return@forEachIndexed
                    if (srcId !in sourceMap) return@forEachIndexed
                    val num = if (style == AcademicFormatStyle.VANCOUVER) {
                        vancouverNumbers.getOrPut(srcId) { vancouverNumbers.size + 1 }
                    } else {
                        null
                    }
                    result.add(
                        CitationOccurrence(
                            blockId = para.id,
                            runIndex = rIdx,
                            sourceId = srcId,
                            renderedText = run.text,
                            snippet = para.plainText.trim().take(72),
                            sequenceNumber = num
                        )
                    )
                }
            }
        return result
    }

    /**
     * Core synchronization engine:
     * 1. Scans all non-reference blocks in reading order for tracked citation runs.
     * 2. Computes Vancouver sequential numbers (1, 2, 3... reusing same number on repeats) OR
     *    APA 7 author-year citations with automatic a/b disambiguation for same author+year.
     * 3. Updates every in-text citation run text automatically.
     * 4. Regenerates the automatic References section at the end of the document.
     */
    fun synchronizeDocument(document: DocumentModel): DocumentModel {
        val config = document.academicConfig
        val style = config.style
        val sourceMap = config.sources.associateBy { it.id }

        // Separate body blocks from previously generated auto-reference blocks
        val bodyBlocks = document.blocks.filterNot { isAutoReferenceBlock(it) }

        // Collect unique cited source IDs in exact order of first appearance
        val citedIdsInOrder = LinkedHashSet<String>()
        bodyBlocks.filterIsInstance<ParagraphBlock>().forEach { para ->
            para.runs.forEach { run ->
                val srcId = run.citationSourceId
                if (srcId != null && srcId in sourceMap) {
                    citedIdsInOrder.add(srcId)
                }
            }
        }

        if (style == AcademicFormatStyle.NONE) {
            return document.copy(blocks = bodyBlocks)
        }

        val citedSourcesInOrder = citedIdsInOrder.mapNotNull { sourceMap[it] }

        // Build per-source labels & ordered bibliography
        val vancouverNumberById = linkedMapOf<String, Int>()
        val apaDisambiguationById = mutableMapOf<String, String>()
        val orderedReferences: List<AcademicSource>

        if (style == AcademicFormatStyle.VANCOUVER) {
            citedSourcesInOrder.forEachIndexed { index, src ->
                vancouverNumberById[src.id] = index + 1
            }
            orderedReferences = citedSourcesInOrder
        } else {
            orderedReferences = citedSourcesInOrder.sortedWith(
                compareBy<AcademicSource>(
                    { normalizeForSort(apaAuthorSortKey(it)) },
                    { normalizedYearKey(it.year) },
                    { normalizeForSort(it.title) }
                )
            )
            // Detect APA 7 same-author + same-year collisions and assign a, b, c...
            val groupedByAuthorYear = orderedReferences.groupBy { src ->
                "${normalizeForSort(formatApaInTextAuthors(src))}|${normalizedYearKey(src.year)}"
            }
            groupedByAuthorYear.values.forEach { group ->
                if (group.size > 1) {
                    group.forEachIndexed { idx, src ->
                        apaDisambiguationById[src.id] = ('a' + idx).toString()
                    }
                }
            }
        }

        // Rewrite in-text citation runs in body blocks
        val updatedBodyBlocks = bodyBlocks.map { block ->
            if (block !is ParagraphBlock) {
                block
            } else {
                var changed = false
                val nextRuns = block.runs.mapNotNull { run ->
                    val srcId = run.citationSourceId
                    if (srcId == null) {
                        run
                    } else {
                        val src = sourceMap[srcId]
                        if (src == null) {
                            // Source was deleted -> strip citation cleanly
                            changed = true
                            null
                        } else {
                            val newCitationText = when (style) {
                                AcademicFormatStyle.VANCOUVER -> {
                                    val num = vancouverNumberById[srcId] ?: 1
                                    "($num)"
                                }
                                AcademicFormatStyle.APA_7 -> {
                                    formatApaInTextCitation(
                                        source = src,
                                        yearSuffix = apaDisambiguationById[srcId].orEmpty(),
                                        pageNumber = run.citationPage
                                    )
                                }
                                AcademicFormatStyle.NONE -> run.text
                            }
                            if (newCitationText != run.text) {
                                changed = true
                                run.copy(text = newCitationText)
                            } else {
                                run
                            }
                        }
                    }
                }
                if (changed) {
                    val fallbackFmt = block.runs.firstOrNull()?.format ?: academicBodyFormat(style)
                    block.copy(runs = FormattingEngine.normalizeRuns(nextRuns, fallbackFmt))
                } else {
                    block
                }
            }
        }

        val referenceBlocks = if (orderedReferences.isEmpty()) {
            emptyList()
        } else {
            buildReferenceBlocks(
                style = style,
                orderedSources = orderedReferences,
                apaDisambiguationById = apaDisambiguationById
            )
        }

        return document.copy(blocks = updatedBodyBlocks + referenceBlocks)
    }

    fun formatApaInTextCitation(
        source: AcademicSource,
        yearSuffix: String = "",
        pageNumber: String? = null
    ): String {
        val authorPart = formatApaInTextAuthors(source)
        val yearPart = normalizedYearDisplay(source.year) + yearSuffix
        val pagePart = pageNumber?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            val clean = raw.removePrefix("p.").removePrefix("pp.").trim()
            if (clean.contains('-') || clean.contains('–')) ", pp. $clean" else ", p. $clean"
        }.orEmpty()
        return "($authorPart, $yearPart$pagePart)"
    }

    fun formatApaReferenceRuns(
        source: AcademicSource,
        yearSuffix: String = "",
        baseFormat: TextStyleFormat = academicBodyFormat(AcademicFormatStyle.APA_7)
    ): List<TextRun> {
        val italicFmt = baseFormat.copy(isItalic = true)
        val runs = mutableListOf<TextRun>()
        val authorsText = formatApaBibliographyAuthors(source)
        val yearDisplay = normalizedYearDisplay(source.year) + yearSuffix
        val titleClean = source.title.trim().trimEnd('.')
        val container = source.containerOrPublisher.trim().trimEnd('.')
        val volOrEd = source.volumeOrEdition.trim()
        val issueOrCity = source.issueOrCity.trim()
        val pages = source.pages.trim()
        val url = source.urlOrDoi.trim()

        runs.add(TextRun("$authorsText ($yearDisplay). ", baseFormat))

        when (source.type) {
            AcademicSourceType.BOOK -> {
                runs.add(TextRun(titleClean, italicFmt))
                val edText = if (volOrEd.isNotEmpty()) " ($volOrEd)" else ""
                val publisherPart = if (container.isNotEmpty()) ". $container." else "."
                val urlPart = if (url.isNotEmpty()) " $url" else ""
                runs.add(TextRun("$edText$publisherPart$urlPart", baseFormat))
            }
            AcademicSourceType.ARTICLE -> {
                runs.add(TextRun("$titleClean. ", baseFormat))
                if (container.isNotEmpty()) {
                    runs.add(TextRun(container, italicFmt))
                }
                if (volOrEd.isNotEmpty()) {
                    runs.add(TextRun(", ", baseFormat))
                    runs.add(TextRun(volOrEd, italicFmt))
                }
                val issuePart = if (issueOrCity.isNotEmpty()) "($issueOrCity)" else ""
                val pagesPart = if (pages.isNotEmpty()) ", $pages" else ""
                val urlPart = if (url.isNotEmpty()) " $url" else ""
                runs.add(TextRun("$issuePart$pagesPart.$urlPart", baseFormat))
            }
            AcademicSourceType.WEB_PAGE -> {
                runs.add(TextRun(titleClean, italicFmt))
                val sitePart = if (container.isNotEmpty()) ". $container." else "."
                val urlPart = if (url.isNotEmpty()) " $url" else ""
                runs.add(TextRun("$sitePart$urlPart", baseFormat))
            }
            AcademicSourceType.THESIS -> {
                runs.add(TextRun(titleClean, italicFmt))
                val degree = volOrEd.ifEmpty { "Tesis de grado" }
                val instPart = if (container.isNotEmpty()) " [$degree, $container]." else " [$degree]."
                val urlPart = if (url.isNotEmpty()) " $url" else ""
                runs.add(TextRun("$instPart$urlPart", baseFormat))
            }
        }

        return FormattingEngine.normalizeRuns(runs, baseFormat)
    }

    fun formatVancouverReferenceText(
        source: AcademicSource,
        number: Int
    ): String {
        val authorsText = formatVancouverAuthors(source)
        val titleClean = source.title.trim().trimEnd('.')
        val container = source.containerOrPublisher.trim().trimEnd('.')
        val volOrEd = source.volumeOrEdition.trim()
        val issueOrCity = source.issueOrCity.trim()
        val pages = source.pages.trim()
        val year = source.year.trim().ifEmpty { "s. f." }
        val url = source.urlOrDoi.trim()
        val access = source.accessDate.trim()

        val body = when (source.type) {
            AcademicSourceType.BOOK -> {
                val edPart = if (volOrEd.isNotEmpty()) " $volOrEd." else ""
                val pubPart = buildString {
                    if (issueOrCity.isNotEmpty()) append(" $issueOrCity:")
                    if (container.isNotEmpty()) append(" $container;")
                    append(" $year.")
                }
                "$authorsText. $titleClean.$edPart$pubPart"
            }
            AcademicSourceType.ARTICLE -> {
                val journalPart = if (container.isNotEmpty()) " $container." else ""
                val volIssuePages = buildString {
                    append(" $year")
                    if (volOrEd.isNotEmpty()) {
                        append(";$volOrEd")
                        if (issueOrCity.isNotEmpty()) append("($issueOrCity)")
                    }
                    if (pages.isNotEmpty()) append(":$pages")
                    append(".")
                }
                val urlPart = if (url.isNotEmpty()) " Disponible en: $url" else ""
                "$authorsText. $titleClean.$journalPart$volIssuePages$urlPart"
            }
            AcademicSourceType.WEB_PAGE -> {
                val sitePart = if (container.isNotEmpty()) " $container;" else ""
                val citedPart = if (access.isNotEmpty()) " [citado $access]" else ""
                val urlPart = if (url.isNotEmpty()) " Disponible en: $url" else ""
                "$authorsText. $titleClean [Internet].$sitePart $year$citedPart.$urlPart"
            }
            AcademicSourceType.THESIS -> {
                val degree = volOrEd.ifEmpty { "Tesis" }
                val locPart = buildString {
                    if (issueOrCity.isNotEmpty()) append(" $issueOrCity:")
                    if (container.isNotEmpty()) append(" $container;")
                    append(" $year.")
                }
                val urlPart = if (url.isNotEmpty()) " Disponible en: $url" else ""
                "$authorsText. $titleClean [$degree].$locPart$urlPart"
            }
        }

        return "$number. ${body.replace(Regex("\\s+"), " ").trim()}"
    }

    private fun buildReferenceBlocks(
        style: AcademicFormatStyle,
        orderedSources: List<AcademicSource>,
        apaDisambiguationById: Map<String, String>
    ): List<DocumentBlock> {
        val blocks = mutableListOf<DocumentBlock>()
        val bodyFmt = academicBodyFormat(style)

        if (style == AcademicFormatStyle.APA_7) {
            blocks.add(PageBreakBlock(id = AUTO_REF_PAGEBREAK_ID))
            blocks.add(
                ParagraphBlock(
                    id = AUTO_REF_HEADING_ID,
                    runs = listOf(TextRun("Referencias", bodyFmt.copy(isBold = true))),
                    styleType = ParagraphStyleType.HEADING_1,
                    alignment = TextAlignment.CENTER,
                    lineSpacing = APA_DOUBLE_LINE_SPACING,
                    spaceBeforeDp = 0f,
                    spaceAfterDp = 0f
                )
            )
            orderedSources.forEach { src ->
                val suffix = apaDisambiguationById[src.id].orEmpty()
                blocks.add(
                    ParagraphBlock(
                        id = "${AUTO_REF_PREFIX}${src.id}",
                        runs = formatApaReferenceRuns(src, suffix, bodyFmt),
                        styleType = ParagraphStyleType.NORMAL,
                        alignment = TextAlignment.LEFT,
                        lineSpacing = APA_DOUBLE_LINE_SPACING,
                        leftIndentDp = APA_HANGING_INDENT_DP,
                        firstLineIndentDp = -APA_HANGING_INDENT_DP,
                        spaceBeforeDp = 0f,
                        spaceAfterDp = 0f
                    )
                )
            }
        } else if (style == AcademicFormatStyle.VANCOUVER) {
            blocks.add(
                ParagraphBlock(
                    id = AUTO_REF_HEADING_ID,
                    runs = listOf(TextRun("Referencias", bodyFmt.copy(isBold = true, fontSizePt = 13f))),
                    styleType = ParagraphStyleType.HEADING_2,
                    alignment = TextAlignment.LEFT,
                    lineSpacing = 1.5f,
                    spaceBeforeDp = 14f,
                    spaceAfterDp = 6f
                )
            )
            orderedSources.forEachIndexed { idx, src ->
                blocks.add(
                    ParagraphBlock(
                        id = "${AUTO_REF_PREFIX}${src.id}",
                        runs = listOf(TextRun(formatVancouverReferenceText(src, idx + 1), bodyFmt)),
                        styleType = ParagraphStyleType.NORMAL,
                        alignment = TextAlignment.LEFT,
                        lineSpacing = 1.35f,
                        leftIndentDp = 18f,
                        firstLineIndentDp = -18f,
                        spaceBeforeDp = 0f,
                        spaceAfterDp = 4f
                    )
                )
            }
        }
        return blocks
    }

    fun academicBodyFormat(style: AcademicFormatStyle): TextStyleFormat = when (style) {
        AcademicFormatStyle.APA_7 -> TextStyleFormat(
            fontFamily = DocumentFonts.MERRIWEATHER,
            fontSizePt = 12f,
            isBold = false,
            isItalic = false,
            textColorArgb = 0xFF1A1C20L
        )
        AcademicFormatStyle.VANCOUVER -> TextStyleFormat(
            fontFamily = DocumentFonts.CALIBRI,
            fontSizePt = 11.5f,
            isBold = false,
            isItalic = false,
            textColorArgb = 0xFF1A1C20L
        )
        AcademicFormatStyle.NONE -> FormattingEngine.stylePresetFormat(ParagraphStyleType.NORMAL)
    }

    fun academicHeadingFormat(styleType: ParagraphStyleType, style: AcademicFormatStyle): TextStyleFormat {
        if (style != AcademicFormatStyle.APA_7) {
            return FormattingEngine.stylePresetFormat(styleType)
        }
        val base = academicBodyFormat(AcademicFormatStyle.APA_7)
        return when (styleType) {
            ParagraphStyleType.HEADING_1,
            ParagraphStyleType.HEADING_2,
            ParagraphStyleType.HEADING_4 -> base.copy(isBold = true, isItalic = false)
            ParagraphStyleType.HEADING_3,
            ParagraphStyleType.HEADING_5 -> base.copy(isBold = true, isItalic = true)
            else -> base
        }
    }

    private fun formatApaInTextAuthors(source: AcademicSource): String {
        val authors = parseAuthors(source.authors)
        return when (authors.size) {
            1 -> authors[0].surname
            2 -> "${authors[0].surname} y ${authors[1].surname}"
            else -> "${authors[0].surname} et al."
        }
    }

    private fun formatApaBibliographyAuthors(source: AcademicSource): String {
        val authors = parseAuthors(source.authors).map { it.apaBibliographyFormat() }
        return when (authors.size) {
            1 -> authors[0]
            2 -> "${authors[0]} y ${authors[1]}"
            else -> {
                val capped = if (authors.size > 20) authors.take(19) + listOf("...", authors.last()) else authors
                if (capped.contains("...")) {
                    capped.joinToString(", ").replace(", ..., ", ", ... ")
                } else {
                    "${capped.dropLast(1).joinToString(", ")}, y ${capped.last()}"
                }
            }
        }
    }

    private fun formatVancouverAuthors(source: AcademicSource): String {
        val authors = parseAuthors(source.authors).map { it.vancouverFormat() }
        return if (authors.size > 6) {
            "${authors.take(6).joinToString(", ")}, et al"
        } else {
            authors.joinToString(", ")
        }
    }

    private fun apaAuthorSortKey(source: AcademicSource): String {
        return parseAuthors(source.authors).joinToString(" ") { it.apaBibliographyFormat() }
    }

    private fun normalizedYearDisplay(year: String): String = year.trim().ifEmpty { "s. f." }

    private fun normalizedYearKey(year: String): String = year.trim().ifEmpty { "9999" }

    private fun normalizeForSort(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.forLanguageTag("es")), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    private fun sliceRunsForInsert(runs: List<TextRun>, start: Int, end: Int): List<TextRun> {
        if (start >= end) return emptyList()
        val result = mutableListOf<TextRun>()
        var cursor = 0
        for (run in runs) {
            val runStart = cursor
            val runEnd = cursor + run.text.length
            cursor = runEnd
            if (runEnd <= start) continue
            if (runStart >= end) break
            val s = maxOf(0, start - runStart)
            val e = minOf(run.text.length, end - runStart)
            if (e > s) {
                val sliced = run.text.substring(s, e)
                // Keep citationSourceId only if the citation run remained completely intact
                val keepCitation = s == 0 && e == run.text.length
                result.add(
                    run.copy(
                        text = sliced,
                        citationSourceId = if (keepCitation) run.citationSourceId else null,
                        citationPage = if (keepCitation) run.citationPage else null
                    )
                )
            }
        }
        return result
    }
}
