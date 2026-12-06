package com.devvardhan.sawal.fake

import com.devvardhan.sawal.domain.image.CompressedImage
import com.devvardhan.sawal.domain.image.ImageCompressor

class FakeImageCompressor : ImageCompressor {
    val compressedUris = mutableListOf<String>()
    var compressError: Throwable? = null

    override suspend fun compress(uri: String): CompressedImage {
        compressError?.let { throw it }
        compressedUris += uri
        return CompressedImage(
            bytes = ByteArray(1024) { 1 },
            width = 800,
            height = 600,
        )
    }
}
