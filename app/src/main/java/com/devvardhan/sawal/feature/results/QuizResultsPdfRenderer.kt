package com.devvardhan.sawal.feature.results

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizResultRow
import com.devvardhan.sawal.domain.model.QuizResultsSummary
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object QuizResultsPdfRenderer {

    fun writePdf(
        context: Context,
        summary: QuizResultsSummary,
        attempts: List<QuizResultRow>,
        outputStream: OutputStream,
    ) {
        val nowMs = System.currentTimeMillis()
        val generatedDateFormatter =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.getDefault())
        val generatedDate = Instant.ofEpochMilli(nowMs)
            .atZone(ZoneId.systemDefault())
            .format(generatedDateFormatter)
        val dateWindow = buildDateWindow(summary)
        val plan = QuizResultsPdfLayout.buildPlan(
            summary = summary,
            attempts = attempts,
            generatedDateLabel = generatedDate,
            dateWindowLabel = dateWindow,
        )

        val document = PdfDocument()
        try {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.DKGRAY
                textSize = 11f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val headerBgPaint = Paint().apply {
                color = Color.rgb(236, 240, 246)
                style = Paint.Style.FILL
            }
            val linePaint = Paint().apply {
                color = Color.LTGRAY
                strokeWidth = 0.7f
            }
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 9.5f
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GRAY
                textSize = 9f
            }

            for (pagePlan in plan.pages) {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    plan.pageWidthPt,
                    plan.pageHeightPt,
                    pagePlan.pageNumber,
                ).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                for (el in pagePlan.elements) {
                    when (el) {
                        is QuizResultsPdfLayout.PdfElement.TitleBlock -> {
                            val accentPaint = Paint().apply {
                                color = Color.rgb(163, 230, 53)
                                style = Paint.Style.FILL
                            }
                            canvas.drawRect(
                                QuizResultsPdfLayout.MARGIN_LEFT_PT,
                                el.yPt - 4f,
                                QuizResultsPdfLayout.MARGIN_LEFT_PT + 6f,
                                el.yPt + 58f,
                                accentPaint,
                            )
                            val textX = QuizResultsPdfLayout.MARGIN_LEFT_PT + 14f
                            canvas.drawText("Sawal.  ${el.quizTitle}", textX, el.yPt + 16f, titlePaint)
                            if (el.subtitle.isNotBlank()) {
                                canvas.drawText(el.subtitle, textX, el.yPt + 36f, subPaint)
                            }
                            canvas.drawText(el.attemptsLine, textX, el.yPt + 54f, subPaint)
                            val bandBorderPaint = Paint().apply {
                                color = Color.BLACK
                                strokeWidth = 1.6f
                            }
                            canvas.drawLine(
                                QuizResultsPdfLayout.MARGIN_LEFT_PT,
                                el.yPt + 66f,
                                QuizResultsPdfLayout.MARGIN_RIGHT_PT,
                                el.yPt + 66f,
                                bandBorderPaint,
                            )
                        }
                        is QuizResultsPdfLayout.PdfElement.SectionHeading -> {
                            canvas.drawText(el.title, QuizResultsPdfLayout.MARGIN_LEFT_PT, el.yPt + 14f, sectionPaint)
                        }
                        is QuizResultsPdfLayout.PdfElement.TableHeader -> {
                            canvas.drawRect(
                                QuizResultsPdfLayout.MARGIN_LEFT_PT,
                                el.yPt,
                                QuizResultsPdfLayout.MARGIN_RIGHT_PT,
                                el.yPt + 18f,
                                headerBgPaint,
                            )
                            val cols = QuizResultsPdfLayout.columns
                            cols.forEachIndexed { idx, col ->
                                val label = if (idx == 0) el.firstColumnLabel else col.title
                                canvas.drawText(label, col.xPt + 2f, el.yPt + 13f, headerPaint)
                            }
                        }
                        is QuizResultsPdfLayout.PdfElement.TableRow -> {
                            val cols = QuizResultsPdfLayout.columns
                            val baseY = el.yPt + 12f
                            canvas.drawText(el.firstColumnValue, cols[0].xPt + 2f, baseY, cellPaint)
                            el.nameLines.forEachIndexed { idx, line ->
                                canvas.drawText(line, cols[1].xPt + 2f, baseY + idx * 13f, cellPaint)
                            }
                            el.rollLines.forEachIndexed { idx, line ->
                                canvas.drawText(line, cols[2].xPt + 2f, baseY + idx * 13f, cellPaint)
                            }
                            canvas.drawText(el.section, cols[3].xPt + 2f, baseY, cellPaint)
                            canvas.drawText(el.scoreText, cols[4].xPt + 2f, baseY, cellPaint)
                            canvas.drawText(el.percentText, cols[5].xPt + 2f, baseY, cellPaint)
                            canvas.drawText(el.timeText, cols[6].xPt + 2f, baseY, cellPaint)
                            canvas.drawText(el.violationsText, cols[7].xPt + 2f, baseY, cellPaint)
                            canvas.drawLine(
                                QuizResultsPdfLayout.MARGIN_LEFT_PT,
                                el.yPt + el.heightPt,
                                QuizResultsPdfLayout.MARGIN_RIGHT_PT,
                                el.yPt + el.heightPt,
                                linePaint,
                            )
                        }
                        is QuizResultsPdfLayout.PdfElement.EmptyNote -> {
                            canvas.drawText(el.text, QuizResultsPdfLayout.MARGIN_LEFT_PT, el.yPt + 12f, subPaint)
                        }
                    }
                }

                // Footer on every page
                canvas.drawLine(
                    QuizResultsPdfLayout.MARGIN_LEFT_PT,
                    QuizResultsPdfLayout.FOOTER_Y_PT - 14f,
                    QuizResultsPdfLayout.MARGIN_RIGHT_PT,
                    QuizResultsPdfLayout.FOOTER_Y_PT - 14f,
                    linePaint,
                )
                canvas.drawText(
                    pagePlan.footerText,
                    QuizResultsPdfLayout.MARGIN_LEFT_PT,
                    QuizResultsPdfLayout.FOOTER_Y_PT,
                    footerPaint,
                )
                val pageNumWidth = footerPaint.measureText(pagePlan.pageNumberText)
                canvas.drawText(
                    pagePlan.pageNumberText,
                    QuizResultsPdfLayout.MARGIN_RIGHT_PT - pageNumWidth,
                    QuizResultsPdfLayout.FOOTER_Y_PT,
                    footerPaint,
                )

                document.finishPage(page)
            }
            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }
    }

    fun suggestedFileName(summary: QuizResultsSummary): String {
        val base = summary.quizTitle.ifBlank { "quiz-results" }
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "quiz-results" }
        return "$base-results.pdf"
    }

    private fun buildDateWindow(summary: QuizResultsSummary): String {
        if (summary.kind != QuizKind.LIVE) return "Open practice quiz"
        val startMs = ServerClock.parseIsoToEpochMillis(summary.startsAt)
        val endMs = ServerClock.parseIsoToEpochMillis(summary.endsAt)
        return when {
            startMs != null && endMs != null ->
                "${CountdownFormatter.formatLocalDateTime(startMs)} - ${CountdownFormatter.formatLocalTime(endMs)}"
            startMs != null -> CountdownFormatter.formatLocalDateTime(startMs)
            else -> "Live quiz"
        }
    }
}
