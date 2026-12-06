package com.devvardhan.sawal.fake

import com.devvardhan.sawal.domain.image.CompressedImage
import com.devvardhan.sawal.domain.repository.QuestionImageStorage

class FakeQuestionImageStorage(
    private val userId: String = "fac-1",
) : QuestionImageStorage {
    val uploadedPaths = mutableListOf<String>()
    val deletedPaths = mutableListOf<String>()

    var uploadError: Throwable? = null
    var failOnUploadNumber: Int? = null
    var deleteError: Throwable? = null

    private var counter = 0

    override suspend fun uploadQuestionImage(image: CompressedImage): String {
        val current = ++counter
        uploadError?.let { throw it }
        if (failOnUploadNumber == current) {
            throw IllegalStateException("Upload #$current failed")
        }
        val path = "$userId/00000000-0000-0000-0000-${current.toString().padStart(12, '0')}.${image.fileExtension}"
        uploadedPaths += path
        return path
    }

    override suspend fun deleteImages(paths: List<String>) {
        deleteError?.let { throw it }
        deletedPaths += paths
    }
}
