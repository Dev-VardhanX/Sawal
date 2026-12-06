package com.devvardhan.sawal.domain.importer

/**
 * Splits raw pasted text into neutral [ImportBlock.Paragraph] lines, enforcing [ImportLimits.MAX_PASTED_CHARS].
 */
object TextBlockReader {

    fun read(rawText: String): DocumentReadResult {
        val truncated = rawText.length > ImportLimits.MAX_PASTED_CHARS
        val bounded = if (truncated) {
            rawText.substring(0, ImportLimits.MAX_PASTED_CHARS)
        } else {
            rawText
        }

        val normalized = bounded
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace('\u00A0', ' ')
            .replace("\u200B", "")

        val blocks = normalized.lineSequence()
            .map { line -> line.trimEnd() }
            .filter { line -> line.isNotBlank() }
            .map { line -> ImportBlock.Paragraph(text = line) }
            .toList()

        return DocumentReadResult(
            blocks = blocks,
            imagesSkipped = 0,
            warnings = if (truncated) listOf(ImportWarning.PASTED_TEXT_TRUNCATED) else emptyList(),
        )
    }
}
