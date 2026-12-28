package com.example.domain.engine

import java.util.Locale

/**
 * Pure domain processor for voice-to-text dictation transcripts.
 * Handles BCP-47 locale resolution from document language labels, spoken punctuation commands,
 * natural spacing around insertion offsets, sentence capitalization, and new-paragraph triggers.
 */
object DictationTextProcessor {

    data class InsertionResult(
        val updatedText: String,
        val newCursorOffset: Int,
        val splitIntoNewParagraph: Boolean = false
    )

    private val leadingPunctuationChars = setOf('.', ',', ';', ':', '?', '!', ')', ']', '»')

    /**
     * Maps the document's human-readable language label to a BCP-47 locale tag for Android SpeechRecognizer.
     */
    fun resolveLocaleTag(documentLanguage: String): String {
        val normalized = documentLanguage.lowercase(Locale.ROOT)
        return when {
            normalized.contains("méxico") || normalized.contains("mexico") -> "es-MX"
            normalized.contains("latino") -> "es-419"
            normalized.contains("español") || normalized.contains("spanish") -> "es-ES"
            normalized.contains("english (uk)") -> "en-GB"
            normalized.contains("english") || normalized.contains("inglés") -> "en-US"
            normalized.contains("français") || normalized.contains("francés") -> "fr-FR"
            normalized.contains("português") || normalized.contains("portugués") -> "pt-BR"
            normalized.contains("deutsch") || normalized.contains("alemán") -> "de-DE"
            normalized.contains("italiano") -> "it-IT"
            else -> Locale.getDefault().toLanguageTag().ifBlank { "es-ES" }
        }
    }

    /**
     * Applies spoken punctuation replacements (Spanish & English) and cleans redundant whitespace.
     */
    fun normalizeSpokenText(rawTranscript: String): String {
        val trimmed = rawTranscript.trim()
        if (trimmed.isEmpty()) return ""

        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower == "nuevo párrafo" || lower == "punto y aparte" || lower == "new paragraph") {
            return "\n"
        }

        var processed = trimmed
        val replacements = listOf(
            Regex("""\b(punto y coma)\b""", RegexOption.IGNORE_CASE) to ";",
            Regex("""\b(dos puntos)\b""", RegexOption.IGNORE_CASE) to ":",
            Regex("""\b(punto final|punto|period)\b""", RegexOption.IGNORE_CASE) to ".",
            Regex("""\b(coma|comma)\b""", RegexOption.IGNORE_CASE) to ",",
            Regex("""\b(signo de interrogación|question mark)\b""", RegexOption.IGNORE_CASE) to "?",
            Regex("""\b(signo de exclamación|exclamation mark)\b""", RegexOption.IGNORE_CASE) to "!"
        )
        for ((pattern, symbol) in replacements) {
            processed = pattern.replace(processed, symbol)
        }
        // Clean spaces immediately before punctuation marks
        processed = processed.replace(Regex("""\s+([.,;:?!])"""), "$1")
        return processed.trim()
    }

    /**
     * Inserts [rawTranscript] cleanly into [existingText] between [selectionStart] and [selectionEnd],
     * automatically managing spacing, sentence capitalization, and paragraph-break voice commands.
     */
    fun insertTranscript(
        existingText: String,
        selectionStart: Int,
        selectionEnd: Int,
        rawTranscript: String,
        locale: Locale = Locale.getDefault()
    ): InsertionResult {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, existingText.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, existingText.length)

        val normalized = normalizeSpokenText(rawTranscript)
        if (normalized.isEmpty()) {
            return InsertionResult(existingText, end, splitIntoNewParagraph = false)
        }
        if (normalized == "\n") {
            return InsertionResult(existingText, end, splitIntoNewParagraph = true)
        }

        val prefix = existingText.substring(0, start)
        val suffix = existingText.substring(end)

        val trimmedPrefix = prefix.trimEnd()
        val shouldCapitalize = trimmedPrefix.isEmpty() ||
            trimmedPrefix.endsWith('.') ||
            trimmedPrefix.endsWith('?') ||
            trimmedPrefix.endsWith('!')

        val casedSpoken = if (shouldCapitalize && normalized.first().isLetter()) {
            normalized.replaceFirstChar { ch -> ch.titlecase(locale) }
        } else {
            normalized
        }

        val needsLeadingSpace = prefix.isNotEmpty() &&
            !prefix.last().isWhitespace() &&
            casedSpoken.first() !in leadingPunctuationChars

        val needsTrailingSpace = suffix.isNotEmpty() &&
            !suffix.first().isWhitespace() &&
            suffix.first() !in leadingPunctuationChars

        val insertion = buildString {
            if (needsLeadingSpace) append(' ')
            append(casedSpoken)
            if (needsTrailingSpace) append(' ')
        }

        val combined = prefix + insertion + suffix
        val newCursor = prefix.length + (if (needsLeadingSpace) 1 else 0) + casedSpoken.length
        return InsertionResult(
            updatedText = combined,
            newCursorOffset = newCursor.coerceIn(0, combined.length),
            splitIntoNewParagraph = false
        )
    }
}
