package com.devvardhan.sawal.data.importer

import android.content.Context
import androidx.core.net.toUri
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.domain.importer.DocxBlockReader
import com.devvardhan.sawal.domain.importer.DocumentReadResult
import com.devvardhan.sawal.domain.importer.ImportDraftStore
import com.devvardhan.sawal.domain.importer.ImportFileTooLargeException
import com.devvardhan.sawal.domain.importer.ImportQuestionDraft
import com.devvardhan.sawal.domain.importer.ImportSourceReader
import com.devvardhan.sawal.domain.importer.InvalidImportFileException
import com.devvardhan.sawal.domain.importer.TextBlockReader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidImportSourceReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider,
    private val pdfReader: AndroidPdfBlockReader,
    private val ocrReader: AndroidMlKitOcrReader,
) : ImportSourceReader {

    override suspend fun readPastedText(rawText: String): DocumentReadResult =
        withContext(dispatchers.default) {
            TextBlockReader.read(rawText)
        }

    override suspend fun readDocx(uriString: String): DocumentReadResult =
        withContext(dispatchers.io) {
            val uri = uriString.toUri()
            val resolver = context.contentResolver
            val sizeBytes = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            try {
                resolver.openInputStream(uri)?.use { stream ->
                    DocxBlockReader.read(stream, knownFileSizeBytes = sizeBytes)
                } ?: throw InvalidImportFileException("Could not open Word document")
            } catch (t: Throwable) {
                if (t is ImportFileTooLargeException || t is InvalidImportFileException) throw t
                throw InvalidImportFileException("Invalid Word (.docx) document")
            }
        }

    override suspend fun readPdf(uriString: String): DocumentReadResult =
        pdfReader.read(uriString)

    override suspend fun readPhotos(uriStrings: List<String>): DocumentReadResult =
        ocrReader.recognizePhotoUris(uriStrings)
}

@Singleton
class FileImportDraftStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ImportDraftStore {

    private val pasteCache = HashMap<String, String>()
    private val json = Json { ignoreUnknownKeys = true }

    private fun draftDir(): File = File(context.cacheDir, "import_drafts").apply { mkdirs() }

    private fun safeFileName(key: String): String =
        key.replace(Regex("[^a-zA-Z0-9_-]"), "_")

    override fun savePendingPasteText(key: String, text: String) {
        pasteCache[key] = text
        runCatching {
            File(draftDir(), "paste_${safeFileName(key)}.txt").writeText(text, Charsets.UTF_8)
        }
    }

    override fun readPendingPasteText(key: String): String? {
        pasteCache[key]?.let { return it }
        val file = File(draftDir(), "paste_${safeFileName(key)}.txt")
        if (!file.exists()) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    override fun clearPendingPasteText(key: String) {
        pasteCache.remove(key)
        runCatching { File(draftDir(), "paste_${safeFileName(key)}.txt").delete() }
    }

    override fun saveDraftsSnapshot(key: String, drafts: List<ImportQuestionDraft>) {
        runCatching {
            val encoded = json.encodeToString(ListSerializer(ImportQuestionDraft.serializer()), drafts)
            File(draftDir(), "draft_${safeFileName(key)}.json").writeText(encoded, Charsets.UTF_8)
        }
    }

    override fun readDraftsSnapshot(key: String): List<ImportQuestionDraft>? {
        val file = File(draftDir(), "draft_${safeFileName(key)}.json")
        if (!file.exists()) return null
        return runCatching {
            val text = file.readText(Charsets.UTF_8)
            json.decodeFromString(ListSerializer(ImportQuestionDraft.serializer()), text)
        }.getOrNull()
    }

    override fun clearDraftsSnapshot(key: String) {
        runCatching { File(draftDir(), "draft_${safeFileName(key)}.json").delete() }
    }
}
