package com.devvardhan.sawal.data.importer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.domain.importer.DocumentReadResult
import com.devvardhan.sawal.domain.importer.ImportBlock
import com.devvardhan.sawal.domain.importer.ImportFileTooLargeException
import com.devvardhan.sawal.domain.importer.ImportLimits
import com.devvardhan.sawal.domain.importer.ImportWarning
import com.devvardhan.sawal.domain.importer.InvalidImportFileException
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

@Singleton
class AndroidMlKitOcrReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider,
) {
    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val devanagariRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    suspend fun recognizePhotoUris(uriStrings: List<String>): DocumentReadResult {
        val truncated = uriStrings.size > ImportLimits.MAX_OCR_PHOTOS
        val boundedUris = if (truncated) {
            uriStrings.take(ImportLimits.MAX_OCR_PHOTOS)
        } else {
            uriStrings
        }

        val blocks = mutableListOf<ImportBlock>()
        for (rawUri in boundedUris) {
            val lines = recognizePhotoUri(rawUri.toUri())
            for (line in lines) {
                blocks += ImportBlock.Paragraph(text = line)
            }
        }

        return DocumentReadResult(
            blocks = blocks,
            usedOcrPages = boundedUris.size,
            warnings = if (truncated) listOf(ImportWarning.PHOTOS_TRUNCATED) else emptyList(),
        )
    }

    suspend fun recognizeBitmap(bitmap: Bitmap): List<String> = withContext(dispatchers.default) {
        val image = InputImage.fromBitmap(bitmap, 0)
        // Bundled Devanagari recognizer handles both Devanagari and Latin scripts.
        // If no Devanagari characters are detected, run Latin recognizer for cleaner MCQ punctuation.
        val devResult = devanagariRecognizer.process(image).await()
        val chosen = if (containsDevanagari(devResult.text)) {
            devResult
        } else {
            runCatching { latinRecognizer.process(image).await() }.getOrElse { devResult }
        }
        orderLinesVisually(chosen)
    }

    private suspend fun recognizePhotoUri(uri: Uri): List<String> {
        val bitmap = decodeNormalizedBitmap(uri)
        return try {
            recognizeBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun decodeNormalizedBitmap(uri: Uri): Bitmap = withContext(dispatchers.io) {
        val resolver = context.contentResolver
        val sizeBytes = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        if (sizeBytes != null && sizeBytes > ImportLimits.MAX_FILE_BYTES) {
            throw ImportFileTooLargeException()
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: throw InvalidImportFileException("Could not open photo")

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw InvalidImportFileException("Invalid image dimensions")
        }

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > MAX_IMAGE_EDGE_PX ||
            bounds.outHeight / sampleSize > MAX_IMAGE_EDGE_PX
        ) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw InvalidImportFileException("Could not decode photo")

        val rotationDegrees = resolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        if (rotationDegrees == 0f) {
            decoded
        } else {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            val rotated = Bitmap.createBitmap(
                decoded,
                0,
                0,
                decoded.width,
                decoded.height,
                matrix,
                true,
            )
            if (rotated !== decoded) decoded.recycle()
            rotated
        }
    }

    private fun containsDevanagari(text: String): Boolean =
        text.any { ch -> ch in '\u0900'..'\u097F' }

    private fun orderLinesVisually(visionText: Text): List<String> {
        val visualLines = visionText.textBlocks
            .flatMap { it.lines }
            .mapNotNull { line ->
                val txt = line.text.trim()
                val box = line.boundingBox
                if (txt.isEmpty() || box == null) null else VisualLine(txt, box.top, box.bottom, box.left)
            }
        if (visualLines.isEmpty()) {
            return visionText.text.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
        }

        val sorted = visualLines.sortedWith(compareBy<VisualLine> { it.top }.thenBy { it.left })
        val heights = sorted.map { (it.bottom - it.top).coerceAtLeast(10) }.sorted()
        val medianHeight = heights[heights.size / 2]
        val rowThreshold = (medianHeight * 0.45f).coerceAtLeast(8f)

        val rows = mutableListOf<MutableList<VisualLine>>()
        for (line in sorted) {
            val lastRow = rows.lastOrNull()
            if (lastRow != null && abs(line.top - lastRow.first().top) <= rowThreshold) {
                lastRow += line
            } else {
                rows += mutableListOf(line)
            }
        }

        return rows.map { row ->
            row.sortedBy { it.left }.joinToString("  ") { it.text }
        }
    }

    private data class VisualLine(
        val text: String,
        val top: Int,
        val bottom: Int,
        val left: Int,
    )

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result -> cont.resume(result) }
        addOnFailureListener { exc -> cont.resumeWithException(exc) }
        addOnCanceledListener { cont.cancel() }
    }

    companion object {
        private const val MAX_IMAGE_EDGE_PX = 2048
    }
}
