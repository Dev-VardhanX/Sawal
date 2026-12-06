package com.devvardhan.sawal.feature.results

import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizResultRow
import com.devvardhan.sawal.domain.model.QuizResultsSummary

/**
 * Pure A4 pagination and layout planner for quiz results PDFs.
 * Contains no Android framework dependencies so pagination and wrapping are directly unit-testable.
 */
object QuizResultsPdfLayout {
    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842
    const val MARGIN_LEFT_PT = 32f
    const val MARGIN_RIGHT_PT = 563f
    const val MARGIN_TOP_PT = 36f
    const val CONTENT_BOTTOM_PT = 796f
    const val FOOTER_Y_PT = 822f

    private const val LINE_HEIGHT_PT = 13f
    private const val ROW_PADDING_PT = 6f
    private const val HEADER_ROW_HEIGHT_PT = 22f
    private const val SECTION_TITLE_HEIGHT_PT = 24f
    private const val TITLE_BLOCK_HEIGHT_PT = 86f
    private const val NAME_MAX_CHARS_PER_LINE = 24
    private const val ROLL_MAX_CHARS_PER_LINE = 11

    data class ColumnSpec(
        val title: String,
        val xPt: Float,
    )

    sealed interface PdfElement {
        data class TitleBlock(
            val yPt: Float,
            val quizTitle: String,
            val subtitle: String,
            val attemptsLine: String,
        ) : PdfElement

        data class SectionHeading(
            val yPt: Float,
            val title: String,
        ) : PdfElement

        data class TableHeader(
            val yPt: Float,
            val firstColumnLabel: String,
            val isContinuation: Boolean,
        ) : PdfElement

        data class TableRow(
            val yPt: Float,
            val heightPt: Float,
            val firstColumnValue: String,
            val nameLines: List<String>,
            val rollLines: List<String>,
            val section: String,
            val scoreText: String,
            val percentText: String,
            val timeText: String,
            val violationsText: String,
        ) : PdfElement

        data class EmptyNote(
            val yPt: Float,
            val text: String,
        ) : PdfElement
    }

    data class PdfPage(
        val pageNumber: Int,
        val totalPages: Int,
        val elements: List<PdfElement>,
        val footerText: String,
        val pageNumberText: String,
    )

    data class PdfDocumentPlan(
        val pageWidthPt: Int = A4_WIDTH_PT,
        val pageHeightPt: Int = A4_HEIGHT_PT,
        val pages: List<PdfPage>,
    )

    val columns: List<ColumnSpec> = listOf(
        ColumnSpec("Rank", 32f),
        ColumnSpec("Name", 98f),
        ColumnSpec("Roll", 258f),
        ColumnSpec("Sec", 332f),
        ColumnSpec("Score", 368f),
        ColumnSpec("%", 422f),
        ColumnSpec("Time", 458f),
        ColumnSpec("Viol.", 518f),
    )

    fun buildPlan(
        summary: QuizResultsSummary,
        attempts: List<QuizResultRow>,
        generatedDateLabel: String,
        dateWindowLabel: String,
    ): PdfDocumentPlan {
        val rankedLive = attempts
            .filter {
                it.kind == QuizKind.LIVE &&
                    it.countsForLeaderboard &&
                    !it.isReplay &&
                    it.status == AttemptStatus.SUBMITTED &&
                    it.rank != null
            }
            .sortedWith(
                compareBy<QuizResultRow> { it.rank ?: Long.MAX_VALUE }
                    .thenBy { it.timeTakenSec ?: Int.MAX_VALUE },
            )
        val rankedIds = rankedLive.map { it.attemptId }.toSet()
        val otherAttempts = attempts.filter { it.attemptId !in rankedIds }

        val pagesElements = mutableListOf<MutableList<PdfElement>>()
        var currentPage = mutableListOf<PdfElement>()
        pagesElements += currentPage
        var cursorY = MARGIN_TOP_PT

        fun startNewPage() {
            currentPage = mutableListOf()
            pagesElements += currentPage
            cursorY = MARGIN_TOP_PT
        }

        // Title block on page 1
        currentPage += PdfElement.TitleBlock(
            yPt = cursorY,
            quizTitle = summary.quizTitle.ifBlank { "Quiz Results" },
            subtitle = listOfNotNull(
                summary.subjectName.takeIf { it.isNotBlank() },
                dateWindowLabel.takeIf { it.isNotBlank() },
            ).joinToString(" · "),
            attemptsLine = "Total attempts: ${summary.attemptedCount}  |  Submitted: ${summary.submittedCount}  |  Flagged: ${summary.flaggedCount}",
        )
        cursorY += TITLE_BLOCK_HEIGHT_PT

        fun renderSection(
            heading: String,
            firstColumnLabel: String,
            rows: List<QuizResultRow>,
            useRank: Boolean,
            emptyText: String,
        ) {
            if (cursorY + SECTION_TITLE_HEIGHT_PT + HEADER_ROW_HEIGHT_PT + LINE_HEIGHT_PT > CONTENT_BOTTOM_PT) {
                startNewPage()
            }
            currentPage += PdfElement.SectionHeading(yPt = cursorY, title = heading)
            cursorY += SECTION_TITLE_HEIGHT_PT

            if (rows.isEmpty()) {
                currentPage += PdfElement.EmptyNote(yPt = cursorY, text = emptyText)
                cursorY += LINE_HEIGHT_PT + 10f
                return
            }

            currentPage += PdfElement.TableHeader(
                yPt = cursorY,
                firstColumnLabel = firstColumnLabel,
                isContinuation = false,
            )
            cursorY += HEADER_ROW_HEIGHT_PT

            for (row in rows) {
                val nameLines = wrapText(row.studentName.ifBlank { "Unnamed" }, NAME_MAX_CHARS_PER_LINE)
                val rollLines = wrapText(row.collegeRoll.orEmpty().ifBlank { "-" }, ROLL_MAX_CHARS_PER_LINE)
                val lineCount = maxOf(nameLines.size, rollLines.size, 1)
                val rowHeight = lineCount * LINE_HEIGHT_PT + ROW_PADDING_PT

                if (cursorY + rowHeight > CONTENT_BOTTOM_PT) {
                    startNewPage()
                    currentPage += PdfElement.TableHeader(
                        yPt = cursorY,
                        firstColumnLabel = firstColumnLabel,
                        isContinuation = true,
                    )
                    cursorY += HEADER_ROW_HEIGHT_PT
                }

                val firstVal = if (useRank) {
                    row.rank?.let { "#$it" } ?: "-"
                } else {
                    formatStatusShort(row)
                }
                val scoreText = if (row.status == AttemptStatus.IN_PROGRESS || row.score == null) {
                    "-"
                } else {
                    "${row.score}/${row.total}"
                }
                val pctText = if (row.status == AttemptStatus.IN_PROGRESS || row.percentage == null) {
                    "-"
                } else {
                    "${row.percentage}%"
                }
                val timeText = row.timeTakenSec?.let { CountdownFormatter.formatDurationSeconds(it.toLong()) } ?: "-"

                currentPage += PdfElement.TableRow(
                    yPt = cursorY,
                    heightPt = rowHeight,
                    firstColumnValue = firstVal,
                    nameLines = nameLines,
                    rollLines = rollLines,
                    section = row.section?.ifBlank { "-" } ?: "-",
                    scoreText = scoreText,
                    percentText = pctText,
                    timeText = timeText,
                    violationsText = row.violations.toString(),
                )
                cursorY += rowHeight
            }
            cursorY += 12f
        }

        if (summary.kind == QuizKind.LIVE || rankedLive.isNotEmpty()) {
            renderSection(
                heading = "Ranked Live Attempts",
                firstColumnLabel = "Rank",
                rows = rankedLive,
                useRank = true,
                emptyText = "No ranked live attempts.",
            )
        }

        val otherHeading = if (summary.kind == QuizKind.OPEN) {
            "Attempts"
        } else {
            "Other Attempts (Unranked, Replays, Auto-Submitted, Forfeited)"
        }
        renderSection(
            heading = otherHeading,
            firstColumnLabel = "Status",
            rows = otherAttempts,
            useRank = false,
            emptyText = if (rankedLive.isEmpty()) "No attempts recorded." else "No other attempts.",
        )

        val totalPages = pagesElements.size
        val footerText = "Generated by Sawal on $generatedDateLabel"
        val pages = pagesElements.mapIndexed { idx, elements ->
            val pageNum = idx + 1
            PdfPage(
                pageNumber = pageNum,
                totalPages = totalPages,
                elements = elements,
                footerText = footerText,
                pageNumberText = "Page $pageNum of $totalPages",
            )
        }
        return PdfDocumentPlan(pages = pages)
    }

    fun wrapText(text: String, maxCharsPerLine: Int): List<String> {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return listOf("-")
        if (maxCharsPerLine <= 1 || clean.length <= maxCharsPerLine) return listOf(clean)

        val lines = mutableListOf<String>()
        val words = clean.split(' ')
        var current = StringBuilder()

        for (word in words) {
            if (word.length > maxCharsPerLine) {
                if (current.isNotEmpty()) {
                    lines += current.toString()
                    current = StringBuilder()
                }
                var i = 0
                while (i < word.length) {
                    val end = minOf(i + maxCharsPerLine, word.length)
                    lines += word.substring(i, end)
                    i = end
                }
            } else if (current.isEmpty()) {
                current.append(word)
            } else if (current.length + 1 + word.length <= maxCharsPerLine) {
                current.append(' ').append(word)
            } else {
                lines += current.toString()
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) {
            lines += current.toString()
        }
        return lines
    }

    private fun formatStatusShort(row: QuizResultRow): String = when {
        row.isReplay -> "Replay"
        row.status == AttemptStatus.SUBMITTED -> "Submitted"
        row.status == AttemptStatus.AUTO_SUBMITTED -> "Auto-sub"
        row.status == AttemptStatus.FORFEITED -> "Forfeit"
        else -> "In prog"
    }
}
