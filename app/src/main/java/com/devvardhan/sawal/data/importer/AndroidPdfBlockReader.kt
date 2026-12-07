package com.devvardhan.sawal.data.importer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.domain.importer.DocumentReadResult
import com.devvardhan.sawal.domain.importer.ImportBlock
import com.devvardhan.sawal.domain.importer.ImportFileTooLargeException
import com.devvardhan.sawal.domain.importer.ImportLimits
import com.devvardhan.sawal.domain.importer.ImportWarning
import com.devvardhan.sawal.domain.importer.InvalidImportFileException
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidPdfBlockReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider,
    private val ocrReader: AndroidMlKitOcrReader,
) {

    suspend fun read(uriString: String): DocumentReadResult = withContext(dispatchers.io) {
        val uri = uriString.toUri()
        val tempFile = copyToBoundedTempPdf(uri)
        try {
            extractFromPdfFile(tempFile)
        } finally {
            tempFile.delete()
        }
    }

    private suspend fun extractFromPdfFile(pdfFile: File): DocumentReadResult {
        val pageTexts = mutableListOf<String>()
        val lowTextPageIndices = mutableListOf<Int>() // 0-based page index
        var totalPages = 0
        var pagesTruncated = false

        try {
            PDDocument.load(pdfFile).use { document ->
                totalPages = document.numberOfPages
                pagesTruncated = totalPages > ImportLimits.MAX_PDF_TEXT_PAGES
                val pagesToRead = minOf(totalPages, ImportLimits.MAX_PDF_TEXT_PAGES)
                val stripper = PDFTextStripper().apply { sortByPosition = true }

                for (pageOneBased in 1..pagesToRead) {
                    stripper.startPage = pageOneBased
                    stripper.endPage = pageOneBased
                    val text = stripper.getText(document).orEmpty()
                    pageTexts += text
                    val nonWsCount = text.count { !it.isWhitespace() }
                    if (nonWsCount < MIN_TEXT_CHARS_FOR_TEXT_LAYER) {
                        lowTextPageIndices += (pageOneBased - 1)
                    }
                }
            }
        } catch (t: Throwable) {
            if (t is ImportFileTooLargeException || t is InvalidImportFileException) throw t
            throw InvalidImportFileException("Could not read PDF file")
        }

        var ocrPagesUsed = 0
        var ocrTruncated = false
        val ocrTextByPage = HashMap<Int, List<String>>()

        if (lowTextPageIndices.isNotEmpty()) {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (pageIdx in lowTextPageIndices) {
                        if (pageIdx !in 0 until renderer.pageCount) continue
                        if (ocrPagesUsed >= ImportLimits.MAX_OCR_PAGES) {
                            ocrTruncated = true
                            break
                        }
                        val lines = renderAndOcrPage(renderer, pageIdx)
                        ocrTextByPage[pageIdx] = lines
                        ocrPagesUsed++
                    }
                }
            }
        }

        val blocks = mutableListOf<ImportBlock>()
        pageTexts.forEachIndexed { pageIdx, extracted ->
            val ocrLines = ocrTextByPage[pageIdx]
            if (ocrLines != null) {
                ocrLines.forEach { line ->
                    if (line.isNotBlank()) blocks += ImportBlock.Paragraph(text = line.trim())
                }
            } else {
                extracted.replace("\r\n", "\n")
                    .replace('\r', '\n')
                    .lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { line -> blocks += ImportBlock.Paragraph(text = line) }
            }
        }

        val warnings = mutableListOf<ImportWarning>()
        if (pagesTruncated) warnings += ImportWarning.PDF_PAGES_TRUNCATED
        if (ocrTruncated) warnings += ImportWarning.OCR_PAGES_TRUNCATED

        return DocumentReadResult(
            blocks = blocks,
            warnings = warnings,
            usedOcrPages = ocrPagesUsed,
        )
    }

    private suspend fun renderAndOcrPage(renderer: PdfRenderer, pageIdx: Int): List<String> {
        val page = renderer.openPage(pageIdx)
        val scale = minOf(2f, MAX_RENDER_WIDTH_PX.toFloat() / page.width.coerceAtLeast(1))
        val widthPx = (page.width * scale).toInt().coerceAtLeast(1)
        val heightPx = (page.height * scale).toInt().coerceAtLeast(1)
        val bitmap = createBitmap(widthPx, heightPx)
        bitmap.eraseColor(Color.WHITE)
        return try {
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            ocrReader.recognizeBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun copyToBoundedTempPdf(uri: Uri): File {
        val resolver = context.contentResolver
        val sizeBytes = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        if (sizeBytes != null && sizeBytes > ImportLimits.MAX_FILE_BYTES) {
            throw ImportFileTooLargeException()
        }

        val tempDir = File(context.cacheDir, "import_pdf_tmp").apply { mkdirs() }
        val target = File(tempDir, "import-${UUID.randomUUID()}.pdf")
        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                val buf = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > ImportLimits.MAX_FILE_BYTES) {
                        target.delete()
                        throw ImportFileTooLargeException()
                    }
                    output.write(buf, 0, read)
                }
            }
        } ?: throw InvalidImportFileException("Could not open PDF file")

        return target
    }

    companion object {
        private const val MIN_TEXT_CHARS_FOR_TEXT_LAYER = 25
        private const val MAX_RENDER_WIDTH_PX = 1800
    }
}
