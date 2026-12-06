package com.devvardhan.sawal.domain.repository

import com.devvardhan.sawal.domain.image.CompressedImage

interface QuestionImageStorage {
    /**
     * Uploads a compressed image under `{userId}/{uuid}.{ext}` to `question-images`
     * and returns the stored relative object path (never a full URL).
     */
    suspend fun uploadQuestionImage(image: CompressedImage): String

    /**
     * Best-effort cleanup of object paths uploaded in a failed save attempt.
     */
    suspend fun deleteImages(paths: List<String>)
}
