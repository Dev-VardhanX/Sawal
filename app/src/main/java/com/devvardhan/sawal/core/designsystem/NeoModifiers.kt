package com.devvardhan.sawal.core.designsystem

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.core.designsystem.motion.MotionTokens

fun Modifier.hardShadow(
    offset: Dp = 4.dp,
    color: Color,
    shape: Shape,
): Modifier = drawBehind {
    if (offset > 0.dp) {
        val px = offset.toPx()
        translate(left = px, top = px) {
            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(outline = outline, color = color)
        }
    }
}

fun Modifier.dashedNeoBorder(
    color: Color,
    width: Dp = 2.dp,
    shape: Shape,
): Modifier = drawBehind {
    val strokePx = width.toPx()
    val outline = shape.createOutline(size, layoutDirection, this)
    drawOutline(
        outline = outline,
        color = color,
        style = Stroke(
            width = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
        ),
    )
}

@Composable
fun rememberNeoPressOffset(
    interactionSource: MutableInteractionSource,
    enabled: Boolean,
    maxOffset: Dp = SawalTheme.neo.shadowOffset,
): Dp {
    val pressed by interactionSource.collectIsPressedAsState()
    val animationsEnabled = SawalTheme.motionPolicy.animationsEnabled
    val targetOffset = if (enabled && pressed) 0.dp else if (enabled) maxOffset else 0.dp
    return if (animationsEnabled) {
        val animated by animateDpAsState(
            targetValue = targetOffset,
            animationSpec = tween(durationMillis = MotionTokens.PRESS_DURATION_MS),
            label = "neo_press_offset",
        )
        animated
    } else {
        targetOffset
    }
}

fun Modifier.neoPressTranslation(
    currentShadowOffset: Dp,
    maxShadowOffset: Dp,
    enabled: Boolean,
): Modifier = composed {
    if (!enabled) return@composed this
    val shift = (maxShadowOffset - currentShadowOffset).coerceAtLeast(0.dp)
    graphicsLayer {
        val px = shift.toPx()
        translationX = px
        translationY = px
    }
}
