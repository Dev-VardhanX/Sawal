package com.devvardhan.sawal.domain.util

import com.devvardhan.sawal.domain.image.ImageTooLargeException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCompressionLoopTest {

    @Test
    fun `scales longest edge to at most 1280 while preserving aspect ratio`() {
        val landscape = ImageCompressionLoop.computeScaledDimensions(2560, 1280)
        assertEquals(1280, landscape.width)
        assertEquals(640, landscape.height)

        val portrait = ImageCompressionLoop.computeScaledDimensions(1000, 2000)
        assertEquals(640, portrait.width)
        assertEquals(1280, portrait.height)

        val small = ImageCompressionLoop.computeScaledDimensions(800, 600)
        assertEquals(800, small.width)
        assertEquals(600, small.height)
    }

    @Test
    fun `computes power-of-2 inSampleSize without oversampling below 1280`() {
        assertEquals(1, ImageCompressionLoop.computeSampleSize(1280, 960))
        assertEquals(2, ImageCompressionLoop.computeSampleSize(3000, 3000))
        assertEquals(4, ImageCompressionLoop.computeSampleSize(6000, 6000))
    }

    @Test
    fun `steps JPEG quality down until byte count fits within 200 KB`() {
        val triedQualities = mutableListOf<Int>()
        val result = ImageCompressionLoop.compressToBudget(
            initialWidth = 2000,
            initialHeight = 1000,
        ) { w, h, quality ->
            triedQualities += quality
            assertTrue(maxOf(w, h) <= ImageCompressionLoop.MAX_EDGE_PX)
            if (quality > 70) {
                ByteArray(250 * 1024) // over 200 KB budget
            } else {
                ByteArray(150 * 1024) // fits
            }
        }

        assertEquals(listOf(90, 82, 74, 66), triedQualities)
        assertTrue(result.bytes.size <= ImageCompressionLoop.MAX_BYTES)
        assertEquals(1280, result.width)
        assertEquals(640, result.height)
    }

    @Test
    fun `downscales dimensions when lowest JPEG quality still exceeds 200 KB`() {
        val attempts = mutableListOf<Triple<Int, Int, Int>>()
        val result = ImageCompressionLoop.compressToBudget(
            initialWidth = 1280,
            initialHeight = 1280,
        ) { w, h, quality ->
            attempts += Triple(w, h, quality)
            // Only fits once longest edge shrinks below 1000 px at fallback quality
            if (w < 1000) {
                ByteArray(180 * 1024)
            } else {
                ByteArray(260 * 1024)
            }
        }

        assertTrue(result.width < 1280)
        assertTrue(result.bytes.size <= ImageCompressionLoop.MAX_BYTES)
        assertTrue(attempts.last().first < 1000)
    }

    @Test(expected = ImageTooLargeException::class)
    fun `throws ImageTooLargeException when image never fits within budget`() {
        ImageCompressionLoop.compressToBudget(
            initialWidth = 1280,
            initialHeight = 960,
        ) { _, _, _ ->
            ByteArray(300 * 1024)
        }
    }
}
