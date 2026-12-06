package com.devvardhan.sawal.domain.util

import com.devvardhan.sawal.domain.image.CompressedImage
import com.devvardhan.sawal.domain.image.ImageTooLargeException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin image sizing and JPEG compression quality-loop logic, separated
 * from Android `Bitmap` APIs so it can be unit-tested with a fake encoder.
 */
object ImageCompressionLoop {
    const val MAX_EDGE_PX = 1280
    const val MAX_BYTES = 200 * 1024 // 200 KB

    val DEFAULT_QUALITIES = listOf(90, 82, 74, 66, 58, 50, 42)
    private const val MIN_QUALITY_ON_DOWNSCALE = 42
    private const val SCALE_STEP_FACTOR = 0.75f
    private const val MAX_DOWNSCALE_ROUNDS = 3
    private const val MIN_DIMENSION_PX = 64

    fun interface JpegEncoder {
        fun encode(width: Int, height: Int, quality: Int): ByteArray
    }

    data class Dimensions(val width: Int, val height: Int)

    fun computeSampleSize(srcWidth: Int, srcHeight: Int, maxEdge: Int = MAX_EDGE_PX): Int {
        if (srcWidth <= 0 || srcHeight <= 0) return 1
        var sampleSize = 1
        while ((srcWidth / (sampleSize * 2)) >= maxEdge && (srcHeight / (sampleSize * 2)) >= maxEdge) {
            sampleSize *= 2
        }
        return sampleSize
    }

    fun computeScaledDimensions(
        srcWidth: Int,
        srcHeight: Int,
        maxEdge: Int = MAX_EDGE_PX,
    ): Dimensions {
        require(srcWidth > 0 && srcHeight > 0) { "Dimensions must be positive" }
        val longest = max(srcWidth, srcHeight)
        if (longest <= maxEdge) return Dimensions(srcWidth, srcHeight)
        val scale = maxEdge.toFloat() / longest.toFloat()
        return Dimensions(
            width = max(1, (srcWidth * scale).roundToInt()),
            height = max(1, (srcHeight * scale).roundToInt()),
        )
    }

    fun compressToBudget(
        initialWidth: Int,
        initialHeight: Int,
        maxBytes: Int = MAX_BYTES,
        maxEdge: Int = MAX_EDGE_PX,
        qualities: List<Int> = DEFAULT_QUALITIES,
        encoder: JpegEncoder,
    ): CompressedImage {
        val base = computeScaledDimensions(initialWidth, initialHeight, maxEdge)
        var currentWidth = base.width
        var currentHeight = base.height

        for (quality in qualities) {
            val encoded = encoder.encode(currentWidth, currentHeight, quality)
            if (encoded.size <= maxBytes) {
                return CompressedImage(
                    bytes = encoded,
                    width = currentWidth,
                    height = currentHeight,
                )
            }
        }

        // Fallback if minimum quality still exceeded budget: step dimensions down cleanly.
        repeat(MAX_DOWNSCALE_ROUNDS) {
            val nextWidth = max(min(currentWidth, MIN_DIMENSION_PX), (currentWidth * SCALE_STEP_FACTOR).roundToInt())
            val nextHeight = max(min(currentHeight, MIN_DIMENSION_PX), (currentHeight * SCALE_STEP_FACTOR).roundToInt())
            if (nextWidth == currentWidth && nextHeight == currentHeight) {
                return@repeat
            }
            currentWidth = nextWidth
            currentHeight = nextHeight
            val encoded = encoder.encode(currentWidth, currentHeight, MIN_QUALITY_ON_DOWNSCALE)
            if (encoded.size <= maxBytes) {
                return CompressedImage(
                    bytes = encoded,
                    width = currentWidth,
                    height = currentHeight,
                )
            }
        }

        throw ImageTooLargeException()
    }
}
