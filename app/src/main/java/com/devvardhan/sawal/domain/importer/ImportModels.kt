package com.devvardhan.sawal.domain.importer

import com.devvardhan.sawal.domain.model.Question
import kotlinx.serialization.Serializable

object ImportLimits {
    const val MAX_FILE_BYTES: Long = 10L * 1024L * 1024L
    const val MAX_PASTED_CHARS: Int = 200_000
    const val MAX_QUESTIONS_PER_IMPORT: Int = 200
    const val MAX_PDF_TEXT_PAGES: Int = 50
    const val MAX_OCR_PAGES: Int = 10
    const val MAX_OCR_PHOTOS: Int = 6
    const val MAX_PARALLEL_SAVES: Int = 4
}

@Serializable
enum class ImportSourceKind {
    PASTE,
    DOCX,
    PDF,
    PHOTOS,
}

@Serializable
data class InlineRun(
    val text: String,
    val isBold: Boolean = false,
    val isUnderline: Boolean = false,
    val isHighlighted: Boolean = false,
    val isColored: Boolean = false,
) {
    val hasCorrectHint: Boolean
        get() = isBold || isUnderline || isHighlighted || isColored
}

@Serializable
data class TableCell(
    val text: String,
    val hasCorrectHint: Boolean = false,
)

sealed interface ImportBlock {
    data class Paragraph(
        val text: String,
        val runs: List<InlineRun> = emptyList(),
        val listLevel: Int? = null,
        val listId: String? = null,
    ) : ImportBlock

    data class TableRow(
        val cells: List<TableCell>,
    ) : ImportBlock
}

enum class ImportWarning {
    PASTED_TEXT_TRUNCATED,
    PDF_PAGES_TRUNCATED,
    OCR_PAGES_TRUNCATED,
    PHOTOS_TRUNCATED,
    QUESTIONS_CAPPED,
}

data class DocumentReadResult(
    val blocks: List<ImportBlock>,
    val imagesSkipped: Int = 0,
    val warnings: List<ImportWarning> = emptyList(),
    val usedOcrPages: Int = 0,
)

@Serializable
enum class ImportIssue(val isBlocking: Boolean) {
    EMPTY_QUESTION(true),
    MISSING_ANSWER(true),
    AMBIGUOUS_ANSWER(true),
    FEWER_THAN_TWO_OPTIONS(true),
    MORE_THAN_FOUR_OPTIONS(true),
    TOO_LONG(true),
    DUPLICATE_IN_FILE(false),
    DUPLICATE_IN_BANK(false),
}

@Serializable
data class ImportQuestionDraft(
    val draftId: String,
    val questionNumber: Int? = null,
    val body: String,
    val options: List<String>,
    val correctIndex: Int? = null,
    val explanation: String = "",
    val lockOptionOrder: Boolean = false,
    val sourceText: String = "",
    val issues: List<ImportIssue> = emptyList(),
    val isIncluded: Boolean = true,
    val hadAmbiguousHint: Boolean = false,
    val saveErrorMessage: String? = null,
    val hasUserEditedAnswer: Boolean = false,
) {
    val hasBlockingIssues: Boolean
        get() = issues.any { it.isBlocking }

    val needsAttention: Boolean
        get() = issues.isNotEmpty()

    val isReady: Boolean
        get() = !hasBlockingIssues
}

data class ExtractionOutcome(
    val drafts: List<ImportQuestionDraft>,
    val imagesSkipped: Int = 0,
    val warnings: List<ImportWarning> = emptyList(),
)

/**
 * Small seam behind which both the rule-based parser and an optional future AI
 * extractor can live without changing the preview or saving flow.
 */
interface QuestionExtractor {
    suspend fun extractFromBlocks(
        source: DocumentReadResult,
        existingBank: List<Question>,
    ): ExtractionOutcome
}
