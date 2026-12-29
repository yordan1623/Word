package com.example.domain.engine

import com.example.domain.model.ListStyleType
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TextRun
import com.example.domain.model.TextStyleFormat
import com.example.ui.theme.DocumentFonts
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Pure domain formatting engine completely decoupled from UI text widgets.
 * Handles inline span splitting, run normalization, style presets, and structural editing.
 */
object FormattingEngine {

    private const val HEADING_BLUE = 0xFF1F497DL
    private const val SUBTITLE_SLATE = 0xFF535D6BL
    private const val BODY_INK = 0xFF1A1C20L
    private const val QUOTE_INK = 0xFF3E4B5BL

    fun normalizeRuns(runs: List<TextRun>, fallbackFormat: TextStyleFormat = TextStyleFormat()): List<TextRun> {
        if (runs.isEmpty()) return listOf(TextRun("", fallbackFormat))
        val merged = mutableListOf<TextRun>()
        for (run in runs) {
            if (run.text.isEmpty() && runs.size > 1) continue
            val last = merged.lastOrNull()
            if (
                last != null &&
                last.format == run.format &&
                last.citationSourceId == run.citationSourceId &&
                last.citationPage == run.citationPage &&
                last.citationSourceId == null
            ) {
                merged[merged.lastIndex] = last.copy(text = last.text + run.text)
            } else {
                merged.add(run)
            }
        }
        return if (merged.isEmpty()) listOf(TextRun("", fallbackFormat)) else merged
    }

    /**
     * Updates a paragraph's plain text while preserving existing inline runs via cursor-anchored
     * prefix/suffix diffing so newly typed characters always inherit [activeTypingFormat] at the
     * exact insertion point (even when typing duplicate characters adjacent to existing text).
     */
    fun updateParagraphText(
        paragraph: ParagraphBlock,
        newText: String,
        activeTypingFormat: TextStyleFormat,
        newCursorOffset: Int? = null
    ): ParagraphBlock {
        val oldText = paragraph.plainText
        if (oldText == newText) return paragraph
        if (newText.isEmpty()) {
            return paragraph.copy(runs = listOf(TextRun("", activeTypingFormat)))
        }
        if (oldText.isEmpty()) {
            return paragraph.copy(runs = listOf(TextRun(newText, activeTypingFormat)))
        }

        val minLen = min(oldText.length, newText.length)
        val insertedDelta = (newText.length - oldText.length).coerceAtLeast(0)
        // Anchor prefix upper-bound to the pre-insertion caret position when inserting text
        val prefixLimit = if (newCursorOffset != null && insertedDelta > 0) {
            (newCursorOffset - insertedDelta).coerceIn(0, minLen)
        } else {
            minLen
        }

        // Longest common prefix up to cursor anchor
        var prefixLen = 0
        while (prefixLen < prefixLimit && oldText[prefixLen] == newText[prefixLen]) {
            prefixLen++
        }

        // Longest common suffix without overlapping prefix
        var suffixLen = 0
        val maxSuffix = min(oldText.length - prefixLen, newText.length - prefixLen)
        while (
            suffixLen < maxSuffix &&
            oldText[oldText.length - 1 - suffixLen] == newText[newText.length - 1 - suffixLen]
        ) {
            suffixLen++
        }

        val oldMiddleEnd = oldText.length - suffixLen
        val insertedText = newText.substring(prefixLen, newText.length - suffixLen)

        val beforeRuns = sliceRuns(paragraph.runs, 0, prefixLen)
        val afterRuns = sliceRuns(paragraph.runs, oldMiddleEnd, oldText.length)
        val result = mutableListOf<TextRun>()
        result.addAll(beforeRuns)
        if (insertedText.isNotEmpty()) {
            result.add(TextRun(insertedText, activeTypingFormat))
        }
        result.addAll(afterRuns)

        return paragraph.copy(runs = normalizeRuns(result, activeTypingFormat))
    }

    /**
     * Applies a character-level formatting transform to [startOffset, endOffset).
     * When the selection is collapsed (start == end), applies to the entire paragraph.
     */
    fun applyInlineFormat(
        paragraph: ParagraphBlock,
        startOffset: Int,
        endOffset: Int,
        transform: (TextStyleFormat) -> TextStyleFormat
    ): ParagraphBlock {
        val totalLen = paragraph.plainText.length
        val safeStart = min(startOffset, endOffset).coerceIn(0, totalLen)
        val safeEnd = max(startOffset, endOffset).coerceIn(0, totalLen)

        if (totalLen == 0 || safeStart == safeEnd) {
            val updated = paragraph.runs.map { run ->
                run.copy(format = transform(run.format))
            }
            return paragraph.copy(runs = normalizeRuns(updated))
        }

        val before = sliceRuns(paragraph.runs, 0, safeStart)
        val selected = sliceRuns(paragraph.runs, safeStart, safeEnd).map { run ->
            run.copy(format = transform(run.format))
        }
        val after = sliceRuns(paragraph.runs, safeEnd, totalLen)

        return paragraph.copy(runs = normalizeRuns(before + selected + after))
    }

    fun transformCase(
        paragraph: ParagraphBlock,
        startOffset: Int,
        endOffset: Int
    ): ParagraphBlock {
        val plain = paragraph.plainText
        if (plain.isBlank()) return paragraph
        val safeStart = min(startOffset, endOffset).coerceIn(0, plain.length)
        val safeEnd = max(startOffset, endOffset).coerceIn(0, plain.length)
        val effectiveStart = if (safeStart == safeEnd) 0 else safeStart
        val effectiveEnd = if (safeStart == safeEnd) plain.length else safeEnd

        val target = plain.substring(effectiveStart, effectiveEnd)
        val isAllUpper = target.any { it.isLetter() } && target == target.uppercase(Locale.getDefault())
        val isAllLower = target.any { it.isLetter() } && target == target.lowercase(Locale.getDefault())

        val transformFn: (String) -> String = when {
            isAllUpper -> { s -> s.lowercase(Locale.getDefault()) }
            isAllLower -> { s ->
                s.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
                }
            }
            else -> { s -> s.uppercase(Locale.getDefault()) }
        }

        val before = sliceRuns(paragraph.runs, 0, effectiveStart)
        val selected = sliceRuns(paragraph.runs, effectiveStart, effectiveEnd).map { run ->
            run.copy(text = transformFn(run.text))
        }
        val after = sliceRuns(paragraph.runs, effectiveEnd, plain.length)

        return paragraph.copy(runs = normalizeRuns(before + selected + after))
    }

    fun clearFormatting(
        paragraph: ParagraphBlock,
        startOffset: Int,
        endOffset: Int
    ): ParagraphBlock {
        val defaultFmt = TextStyleFormat()
        val updated = applyInlineFormat(paragraph, startOffset, endOffset) { defaultFmt }
        return if (startOffset == endOffset) {
            updated.copy(
                styleType = ParagraphStyleType.NORMAL,
                listType = ListStyleType.NONE,
                indentLevel = 0,
                firstLineIndentDp = 0f,
                lineSpacing = 1.15f
            )
        } else {
            updated
        }
    }

    fun stylePresetFormat(styleType: ParagraphStyleType): TextStyleFormat = when (styleType) {
        ParagraphStyleType.HEADING_1 -> TextStyleFormat(
            fontFamily = DocumentFonts.CALIBRI,
            fontSizePt = 19f,
            isBold = true,
            textColorArgb = HEADING_BLUE
        )
        ParagraphStyleType.HEADING_2 -> TextStyleFormat(
            fontFamily = DocumentFonts.CALIBRI,
            fontSizePt = 14.5f,
            isBold = true,
            textColorArgb = BODY_INK
        )
        ParagraphStyleType.HEADING_3 -> TextStyleFormat(
            fontFamily = DocumentFonts.CALIBRI,
            fontSizePt = 13f,
            isBold = true,
            isItalic = true,
            textColorArgb = BODY_INK
        )
        ParagraphStyleType.HEADING_4 -> TextStyleFormat(
            fontFamily = DocumentFonts.CALIBRI,
            fontSizePt = 12f,
            isBold = true,
            textColorArgb = BODY_INK
        )
        ParagraphStyleType.HEADING_5 -> TextStyleFormat(
            fontFamily = DocumentFonts.CALIBRI,
            fontSizePt = 12f,
            isBold = true,
            isItalic = true,
            textColorArgb = BODY_INK
        )
        ParagraphStyleType.SUBTITLE -> TextStyleFormat(
            fontFamily = DocumentFonts.CALIBRI,
            fontSizePt = 13.5f,
            isItalic = true,
            textColorArgb = SUBTITLE_SLATE
        )
        ParagraphStyleType.QUOTE -> TextStyleFormat(
            fontFamily = DocumentFonts.MERRIWEATHER,
            fontSizePt = 11.5f,
            isItalic = true,
            textColorArgb = QUOTE_INK
        )
        ParagraphStyleType.NORMAL -> TextStyleFormat(
            fontFamily = DocumentFonts.CALIBRI,
            fontSizePt = 12f,
            isBold = false,
            isItalic = false,
            textColorArgb = BODY_INK
        )
    }

    fun applyStylePreset(
        paragraph: ParagraphBlock,
        styleType: ParagraphStyleType
    ): ParagraphBlock {
        val preset = stylePresetFormat(styleType)
        val updatedRuns = paragraph.runs.map { it.copy(format = preset) }
        val spaceBefore = when (styleType) {
            ParagraphStyleType.HEADING_1 -> 2f
            ParagraphStyleType.HEADING_2 -> 10f
            ParagraphStyleType.HEADING_3 -> 8f
            ParagraphStyleType.HEADING_4, ParagraphStyleType.HEADING_5 -> 6f
            ParagraphStyleType.SUBTITLE -> 4f
            ParagraphStyleType.QUOTE -> 6f
            ParagraphStyleType.NORMAL -> 0f
        }
        val spaceAfter = when (styleType) {
            ParagraphStyleType.HEADING_1 -> 8f
            ParagraphStyleType.HEADING_2 -> 5f
            ParagraphStyleType.HEADING_3, ParagraphStyleType.HEADING_4, ParagraphStyleType.HEADING_5 -> 4f
            ParagraphStyleType.SUBTITLE -> 8f
            ParagraphStyleType.QUOTE -> 8f
            ParagraphStyleType.NORMAL -> 6f
        }
        val indent = if (styleType == ParagraphStyleType.QUOTE) 1 else paragraph.indentLevel
        val firstLine = if (styleType == ParagraphStyleType.HEADING_4 || styleType == ParagraphStyleType.HEADING_5) {
            18f
        } else {
            paragraph.firstLineIndentDp
        }
        return paragraph.copy(
            runs = normalizeRuns(updatedRuns, preset),
            styleType = styleType,
            spaceBeforeDp = spaceBefore,
            spaceAfterDp = spaceAfter,
            indentLevel = indent,
            firstLineIndentDp = firstLine
        )
    }

    fun extractFormatAt(paragraph: ParagraphBlock, offset: Int): TextStyleFormat {
        if (paragraph.runs.isEmpty()) return TextStyleFormat()
        val safeOffset = offset.coerceIn(0, paragraph.plainText.length)
        if (safeOffset == 0) {
            return paragraph.runs.first().format
        }
        var cursor = 0
        for (run in paragraph.runs) {
            val end = cursor + run.text.length
            if (safeOffset <= end && (safeOffset > cursor || run.text.isEmpty() || cursor == 0)) {
                return run.format
            }
            cursor = end
        }
        return paragraph.runs.last().format
    }

    /**
     * Resolves the toolbar/ribbon formatting state for either a collapsed caret or an active
     * character selection range `[startOffset, endOffset)` (forward or backward).
     *
     * - Collapsed caret (`start == end`): inspects the character immediately preceding the caret
     *   (or the first run at offset 0), matching Word / Google Docs caret affinity.
     * - Range selection (`start != end`): boolean toggles (Bold, Italic, Underline, Strikethrough)
     *   are active only when ALL selected characters share that attribute; uniform script/highlight
     *   are preserved and primary font metrics come from the first selected run.
     */
    fun extractFormatForSelection(
        paragraph: ParagraphBlock,
        startOffset: Int,
        endOffset: Int
    ): TextStyleFormat {
        if (paragraph.runs.isEmpty()) return TextStyleFormat()
        val totalLen = paragraph.plainText.length
        val safeStart = min(startOffset, endOffset).coerceIn(0, totalLen)
        val safeEnd = max(startOffset, endOffset).coerceIn(0, totalLen)

        if (safeStart == safeEnd) {
            return extractFormatAt(paragraph, safeStart)
        }

        val selectedRuns = sliceRuns(paragraph.runs, safeStart, safeEnd)
            .filter { it.text.isNotEmpty() }
        if (selectedRuns.isEmpty()) {
            return extractFormatAt(paragraph, safeStart)
        }

        val first = selectedRuns.first().format
        if (selectedRuns.size == 1) {
            return first
        }

        return TextStyleFormat(
            fontFamily = first.fontFamily,
            fontSizePt = first.fontSizePt,
            isBold = selectedRuns.all { it.format.isBold },
            isItalic = selectedRuns.all { it.format.isItalic },
            isUnderline = selectedRuns.all { it.format.isUnderline },
            isStrikethrough = selectedRuns.all { it.format.isStrikethrough },
            script = if (selectedRuns.all { it.format.script == first.script }) {
                first.script
            } else {
                com.example.domain.model.TextScript.NONE
            },
            letterSpacingSp = first.letterSpacingSp,
            textColorArgb = first.textColorArgb,
            highlightColorArgb = if (selectedRuns.all { it.format.highlightColorArgb == first.highlightColorArgb }) {
                first.highlightColorArgb
            } else {
                null
            }
        )
    }

    fun splitParagraph(
        paragraph: ParagraphBlock,
        cursorOffset: Int,
        activeTypingFormat: TextStyleFormat? = null
    ): Pair<ParagraphBlock, ParagraphBlock> {
        val plain = paragraph.plainText
        val safeOffset = cursorOffset.coerceIn(0, plain.length)
        val fallbackFormat = activeTypingFormat ?: extractFormatAt(paragraph, safeOffset)

        val firstRuns = normalizeRuns(sliceRuns(paragraph.runs, 0, safeOffset), fallbackFormat)
        val secondRuns = normalizeRuns(sliceRuns(paragraph.runs, safeOffset, plain.length), fallbackFormat)

        val nextStyle = if (paragraph.styleType == ParagraphStyleType.HEADING_1 ||
            paragraph.styleType == ParagraphStyleType.HEADING_2 ||
            paragraph.styleType == ParagraphStyleType.HEADING_3 ||
            paragraph.styleType == ParagraphStyleType.HEADING_4 ||
            paragraph.styleType == ParagraphStyleType.HEADING_5 ||
            paragraph.styleType == ParagraphStyleType.SUBTITLE
        ) {
            ParagraphStyleType.NORMAL
        } else {
            paragraph.styleType
        }

        val secondFormattedRuns = if (secondRuns.size == 1 && secondRuns.first().text.isEmpty() && nextStyle == ParagraphStyleType.NORMAL) {
            val emptyNextFmt = if (paragraph.styleType == ParagraphStyleType.NORMAL && activeTypingFormat != null) {
                activeTypingFormat
            } else {
                stylePresetFormat(ParagraphStyleType.NORMAL)
            }
            listOf(TextRun("", emptyNextFmt))
        } else {
            secondRuns
        }

        val first = paragraph.copy(runs = firstRuns)
        val second = ParagraphBlock(
            runs = secondFormattedRuns,
            styleType = nextStyle,
            alignment = paragraph.alignment,
            listType = paragraph.listType,
            lineSpacing = paragraph.lineSpacing,
            indentLevel = paragraph.indentLevel,
            firstLineIndentDp = paragraph.firstLineIndentDp,
            spaceBeforeDp = 0f,
            spaceAfterDp = 6f
        )
        return first to second
    }

    fun mergeParagraphs(first: ParagraphBlock, second: ParagraphBlock): Pair<ParagraphBlock, Int> {
        val joinOffset = first.plainText.length
        val combinedRuns = normalizeRuns(first.runs + second.runs)
        return first.copy(runs = combinedRuns) to joinOffset
    }

    fun sliceRuns(runs: List<TextRun>, start: Int, end: Int): List<TextRun> {
        if (start >= end) return emptyList()
        val result = mutableListOf<TextRun>()
        var cursor = 0
        for (run in runs) {
            val runStart = cursor
            val runEnd = cursor + run.text.length
            cursor = runEnd

            if (runEnd <= start) continue
            if (runStart >= end) break

            val sliceStart = max(0, start - runStart)
            val sliceEnd = min(run.text.length, end - runStart)
            if (sliceEnd > sliceStart) {
                val keptIntact = sliceStart == 0 && sliceEnd == run.text.length
                result.add(
                    run.copy(
                        text = run.text.substring(sliceStart, sliceEnd),
                        citationSourceId = if (keptIntact) run.citationSourceId else null,
                        citationPage = if (keptIntact) run.citationPage else null
                    )
                )
            }
        }
        return result
    }
}
