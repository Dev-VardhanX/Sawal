package com.devvardhan.sawal.data.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.domain.image.CompressedImage
import com.devvardhan.sawal.domain.image.ImageCompressor
import com.devvardhan.sawal.domain.image.InvalidImageException
import com.devvardhan.sawal.domain.util.ImageCompressionLoop
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decodes picked images with `inSampleSize`, applies EXIF orientation, scales the longest edge
 * to at most 1280 px, and re-encodes to JPEG <= 200 KB (stripping all EXIF metadata).
 */
@Singleton
class AndroidImageCompressor @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider,
) : ImageCompressor {

    override suspend fun compress(uri: String): CompressedImage = withContext(dispatchers.default) {
        val parsedUri = Uri.parse(uri)
        val resolver = context.contentResolver

        val resolvedMime = resolver.getType(parsedUri)
        if (resolvedMime != null && !resolvedMime.startsWith("image/")) {
            throw InvalidImageException()
        }

        // 1. Inspect bounds and verified decoded MIME without loading pixels into memory.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(parsedUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: throw InvalidImageException("Unable to open selected image")

        if (bounds.outWidth <= 0 ||
            bounds.outHeight <= 0 ||
            bounds.outMimeType?.startsWith("image/") != true
        ) {
            throw InvalidImageException()
        }

        // 2. Read EXIF orientation before re-encoding (EXIF will NOT be written to output).
        val orientation = resolver.openInputStream(parsedUri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        // 3. Decode with power-of-2 sampling near target max edge.
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = ImageCompressionLoop.computeSampleSize(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampledBitmap = resolver.openInputStream(parsedUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: throw InvalidImageException()

        var workingBitmap = applyExifOrientation(sampledBitmap, orientation)
        if (workingBitmap !== sampledBitmap) {
            sampledBitmap.recycle()
        }

        try {
            val scaledDims = ImageCompressionLoop.computeScaledDimensions(
                workingBitmap.width,
                workingBitmap.height,
            )
            val baseScaled = scaleToFit(
                bitmap = workingBitmap,
                targetWidth = scaledDims.width,
                targetHeight = scaledDims.height,
            )
            if (baseScaled !== workingBitmap) {
                workingBitmap.recycle()
                workingBitmap = baseScaled
            }

            // Re-encoding via Bitmap.compress(JPEG) writes clean pixel data with zero EXIF metadata.
            var cachedResize: Bitmap? = workingBitmap
            try {
                ImageCompressionLoop.compressToBudget(
                    initialWidth = workingBitmap.width,
                    initialHeight = workingBitmap.height,
                ) { targetW, targetH, quality ->
                    val bitmapToEncode = if (cachedResize != null &&
                        cachedResize!!.width == targetW &&
                        cachedResize!!.height == targetH
                    ) {
                        cachedResize!!
                    } else {
                        val resized = Bitmap.createScaledBitmap(workingBitmap, targetW, targetH, true)
                        if (cachedResize != null && cachedResize !== workingBitmap) {
                            cachedResize!!.recycle()
                        }
                        cachedResize = resized
                        resized
                    }

                    ByteArrayOutputStream().use { out ->
                        if (!bitmapToEncode.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                            throw InvalidImageException("Failed to encode JPEG image")
                        }
                        out.toByteArray()
                    }
                }
            } finally {
                if (cachedResize != null && cachedResize !== workingBitmap) {
                    cachedResize!!.recycle()
                }
            }
        } finally {
            if (!workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }
    }

    private fun scaleToFit(bitmap: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        if (bitmap.width == targetWidth && bitmap.height == targetHeight) return bitmap
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
