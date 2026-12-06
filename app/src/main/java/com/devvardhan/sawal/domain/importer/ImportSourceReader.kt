package com.devvardhan.sawal.domain.importer

interface ImportSourceReader {
    suspend fun readPastedText(rawText: String): DocumentReadResult

    suspend fun readDocx(uriString: String): DocumentReadResult

    suspend fun readPdf(uriString: String): DocumentReadResult

    suspend fun readPhotos(uriStrings: List<String>): DocumentReadResult
}

/**
 * Persists pending import inputs/drafts across navigation and process death without exceeding
 * Binder transaction limits or saving anything to long-term storage/Room.
 */
interface ImportDraftStore {
    fun savePendingPasteText(key: String, text: String)

    fun readPendingPasteText(key: String): String?

    fun clearPendingPasteText(key: String)

    fun saveDraftsSnapshot(key: String, drafts: List<ImportQuestionDraft>)

    fun readDraftsSnapshot(key: String): List<ImportQuestionDraft>?

    fun clearDraftsSnapshot(key: String)
}
