package com.devvardhan.sawal.core.util

import kotlin.math.roundToInt

/**
 * Shared rounding helpers so percentages across results, share cards, and summaries
 * always round half-up to the nearest whole number instead of truncating.
 */
object PercentageRounding {

    fun fromRatio(score: Int, total: Int): Int {
        if (total <= 0) return 0
        return ((score * 100.0) / total).roundToInt()
    }

    fun fromDouble(value: Double): Int = value.roundToInt()
}
