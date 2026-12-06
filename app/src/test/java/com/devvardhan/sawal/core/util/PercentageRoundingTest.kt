package com.devvardhan.sawal.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PercentageRoundingTest {

    @Test
    fun `rounds decimal summary percentages instead of truncating`() {
        assertEquals(64, PercentageRounding.fromDouble(63.5))
        assertEquals(63, PercentageRounding.fromDouble(63.4))
        assertEquals(100, PercentageRounding.fromDouble(99.6))
    }

    @Test
    fun `rounds score ratio percentages half-up`() {
        assertEquals(67, PercentageRounding.fromRatio(2, 3))
        assertEquals(33, PercentageRounding.fromRatio(1, 3))
        assertEquals(63, PercentageRounding.fromRatio(5, 8))
        assertEquals(0, PercentageRounding.fromRatio(1, 0))
    }
}
