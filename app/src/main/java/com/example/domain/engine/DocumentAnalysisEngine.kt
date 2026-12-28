package com.example.domain.engine

import com.example.domain.model.DocumentModel
import com.example.domain.model.DocumentStats
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ProofingIssue
import com.example.domain.model.SearchMatch
import com.example.domain.model.TableBlock
import com.example.domain.model.ViewLayoutMode
import kotlin.math.ceil

/**
 * Pure domain document statistics, search/replace, and local proofing analysis engine.
 */
object DocumentAnalysisEngine {

    private val wordRegex = Regex("\\b[\\p{L}\\p{N}]+(?:['-][\\p{L}\\p{N}]+)*\\b")
    private val repeatedWordRegex = Regex("\\b([\\p{L}]{2,})\\s+\\1\\b", RegexOption.IGNORE_CASE)
    private val doubleSpaceRegex = Regex(" {2,}")

    fun computeStats(document: DocumentModel, viewMode: ViewLayoutMode = ViewLayoutMode.PRINT_LAYOUT): DocumentStats {
        var words = 0
        var chars = 0
        var charsNoSpaces = 0
        var paragraphs = 0
        var tables = 0

        for (block in document.blocks) {
            when (block) {
                is ParagraphBlock -> {
                    paragraphs++
                    val text = block.plainText
                    words += countWords(text)
                    chars += text.length
                    charsNoSpaces += text.count { !it.isWhitespace() }
                }
                is TableBlock -> {
                    tables++
                    if (block.caption.isNotBlank()) {
                        words += countWords(block.caption)
                        chars += block.caption.length
                        charsNoSpaces += block.caption.count { !it.isWhitespace() }
                    }
                    for (row in block.rows) {
                        for (cell in row.cells) {
                            words += countWords(cell.text)
                            chars += cell.text.length
                            charsNoSpaces += cell.text.count { !it.isWhitespace() }
                        }
                    }
                }
                else -> Unit
            }
        }

        val pageCount = PaginationEngine.paginate(document, viewMode).size
        val readingTimeMinutes = if (words == 0) 0 else ceil(words / 200.0).toInt().coerceAtLeast(1)

        return DocumentStats(
            wordCount = words,
            charCount = chars,
            charNoSpacesCount = charsNoSpaces,
            paragraphCount = paragraphs,
            tableCount = tables,
            pageCount = pageCount,
            readingTimeMinutes = readingTimeMinutes
        )
    }

    fun countWords(text: String): Int {
        if (text.isBlank()) return 0
        return wordRegex.findAll(text).count()
    }

    fun extractPreviewSnippet(document: DocumentModel): String {
        val text = document.blocks
            .filterIsInstance<ParagraphBlock>()
            .map { it.plainText.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" • ")
        return if (text.length > 90) text.take(90) + "…" else text.ifEmpty { "Documento vacío" }
    }

    fun findMatches(document: DocumentModel, query: String): List<SearchMatch> {
        if (query.isBlank()) return emptyList()
        val matches = mutableListOf<SearchMatch>()
        val lowerQuery = query.lowercase()

        for (block in document.blocks) {
            when (block) {
                is ParagraphBlock -> {
                    val lowerText = block.plainText.lowercase()
                    var idx = lowerText.indexOf(lowerQuery)
                    while (idx >= 0) {
                        matches.add(SearchMatch(block.id, null, idx, idx + query.length))
                        idx = lowerText.indexOf(lowerQuery, idx + query.length)
                    }
                }
                is TableBlock -> {
                    for (row in block.rows) {
                        for (cell in row.cells) {
                            val lowerCell = cell.text.lowercase()
                            var idx = lowerCell.indexOf(lowerQuery)
                            while (idx >= 0) {
                                matches.add(SearchMatch(block.id, cell.id, idx, idx + query.length))
                                idx = lowerCell.indexOf(lowerQuery, idx + query.length)
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        return matches
    }

    fun replaceAll(document: DocumentModel, query: String, replacement: String): Pair<DocumentModel, Int> {
        if (query.isBlank()) return document to 0
        var count = 0
        val regex = Regex(Regex.escape(query), RegexOption.IGNORE_CASE)

        val updatedBlocks = document.blocks.map { block ->
            when (block) {
                is ParagraphBlock -> {
                    val updatedRuns = block.runs.map { run ->
                        val localMatches = regex.findAll(run.text).count()
                        if (localMatches > 0) {
                            count += localMatches
                            run.copy(text = regex.replace(run.text, Regex.escapeReplacement(replacement)))
                        } else {
                            run
                        }
                    }
                    block.copy(runs = FormattingEngine.normalizeRuns(updatedRuns))
                }
                is TableBlock -> {
                    val updatedRows = block.rows.map { row ->
                        row.copy(cells = row.cells.map { cell ->
                            val localMatches = regex.findAll(cell.text).count()
                            if (localMatches > 0) {
                                count += localMatches
                                cell.copy(text = regex.replace(cell.text, Regex.escapeReplacement(replacement)))
                            } else {
                                cell
                            }
                        })
                    }
                    block.copy(rows = updatedRows)
                }
                else -> block
            }
        }

        return document.copy(blocks = updatedBlocks) to count
    }

    fun analyzeProofing(document: DocumentModel): List<ProofingIssue> {
        val issues = mutableListOf<ProofingIssue>()
        for (block in document.blocks) {
            if (block !is ParagraphBlock) continue
            val text = block.plainText
            if (text.isBlank()) continue

            repeatedWordRegex.findAll(text).forEach { match ->
                issues.add(
                    ProofingIssue(
                        blockId = block.id,
                        snippet = match.value,
                        suggestion = match.groupValues[1],
                        reason = "Palabra repetida consecutivamente"
                    )
                )
            }
            if (doubleSpaceRegex.containsMatchIn(text)) {
                issues.add(
                    ProofingIssue(
                        blockId = block.id,
                        snippet = text.take(40),
                        suggestion = text.replace(doubleSpaceRegex, " "),
                        reason = "Espacios múltiples detectados"
                    )
                )
            }
            val trimmed = text.trimStart()
            if (trimmed.isNotEmpty() && trimmed.first().isLowerCase() && trimmed.length > 4) {
                issues.add(
                    ProofingIssue(
                        blockId = block.id,
                        snippet = trimmed.take(28),
                        suggestion = trimmed.replaceFirstChar { it.uppercase() },
                        reason = "El párrafo comienza en minúscula"
                    )
                )
            }
        }
        return issues
    }
}
