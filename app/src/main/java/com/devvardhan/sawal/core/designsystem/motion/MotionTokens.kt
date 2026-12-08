package com.devvardhan.sawal.core.designsystem.motion

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring

object MotionTokens {
    const val PRESS_DURATION_MS = 80
    const val DURATION_FAST_MS = 120
    const val DURATION_MEDIUM_MS = 200
    const val DURATION_SLOW_MS = 300
    const val MAX_STAGGER_ITEMS = 8
    const val STAGGER_STEP_MS = 30

    fun <T> snappySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    fun <T> bouncySpring() = spring<T>(
        dampingRatio = 0.55f,
        stiffness = Spring.StiffnessMediumLow,
    )

    fun <T> calmSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
}
