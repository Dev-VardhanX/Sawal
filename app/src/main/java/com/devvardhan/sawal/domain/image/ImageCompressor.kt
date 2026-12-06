package com.devvardhan.sawal.domain.image

/**
 * Typed image-pipeline exceptions so [com.devvardhan.sawal.core.error.ErrorMapper]
 * can show clear localized messages instead of generic failures.
 */
class InvalidImageException(message: String = "Selected file is not a supported image") : Exception(message)

class ImageTooLargeException(message: String = "Image could not be compressed under 200 KB") : Exception(message)

data class CompressedImage(
    val bytes: ByteArray,
    val mimeType: String = "image/jpeg",
    val fileExtension: String = "jpg",
    val width: Int,
    val height: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CompressedImage) return false
        return bytes.contentEquals(other.bytes) &&
            mimeType == other.mimeType &&
            fileExtension == other.fileExtension &&
            width == other.width &&
            height == other.height
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + fileExtension.hashCode()
        result = 31 * result + width
        result = 31 * result + height
        return result
    }
}

interface ImageCompressor {
    suspend fun compress(uri: String): CompressedImage
}
