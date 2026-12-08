package com.devvardhan.sawal.core.designsystem.motion

import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.core.designsystem.NeoAmber
import com.devvardhan.sawal.core.designsystem.NeoCoral
import com.devvardhan.sawal.core.designsystem.NeoLime
import com.devvardhan.sawal.core.designsystem.NeoPurple
import com.devvardhan.sawal.core.designsystem.SawalTheme
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

fun Modifier.staggeredFadeUp(
    index: Int,
    enabled: Boolean = true,
): Modifier = composed {
    val policy = currentMotionPolicy()
    if (!enabled || !policy.animationsEnabled || index >= MotionTokens.MAX_STAGGER_ITEMS) {
        return@composed this
    }
    var visible by rememberSaveable(index) { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!visible) {
            delay((index * MotionTokens.STAGGER_STEP_MS).toLong())
            visible = true
        }
    }
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = MotionTokens.DURATION_MEDIUM_MS),
        label = "stagger_fade_up",
    )
    graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * 18.dp.toPx()
    }
}

@Composable
fun rememberAnimatedScoreCounter(
    targetScore: Int,
): Int {
    val policy = currentMotionPolicy()
    if (!policy.animationsEnabled) return targetScore
    var started by remember(targetScore) { mutableStateOf(false) }
    LaunchedEffect(targetScore) {
        started = true
    }
    val animated by animateIntAsState(
        targetValue = if (started) targetScore else 0,
        animationSpec = tween(durationMillis = MotionTokens.DURATION_SLOW_MS * 2),
        label = "score_count_up",
    )
    return animated
}

private data class ConfettiParticle(
    val angleRad: Float,
    val speed: Float,
    val color: Color,
    val sizePx: Float,
)

@Composable
fun NeoConfettiBurst(
    trigger: Boolean,
    modifier: Modifier = Modifier,
) {
    val policy = currentMotionPolicy()
    if (!trigger || !policy.animationsEnabled) return

    val particles = remember {
        val colors = listOf(NeoLime, NeoPurple, NeoAmber, NeoCoral)
        List(28) { idx ->
            val angle = (idx / 28f) * (Math.PI * 2.0).toFloat()
            ConfettiParticle(
                angleRad = angle,
                speed = 180f + ((idx * 37) % 160),
                color = colors[idx % colors.size],
                sizePx = 10f + ((idx * 13) % 8),
            )
        }
    }

    var progress by remember { mutableFloatStateOf(0f) }
    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 900),
        label = "confetti_burst",
    )
    LaunchedEffect(trigger) {
        progress = 1f
    }

    if (animatedProgress < 0.99f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val originX = size.width / 2f
            val originY = size.height * 0.25f
            val alpha = (1f - animatedProgress).coerceIn(0f, 1f)
            val gravity = animatedProgress * animatedProgress * 220f
            particles.forEach { p ->
                val dist = p.speed * animatedProgress
                val px = originX + cos(p.angleRad) * dist
                val py = originY + sin(p.angleRad) * dist + gravity
                drawRect(
                    color = p.color.copy(alpha = alpha),
                    topLeft = Offset(px, py),
                    size = Size(p.sizePx, p.sizePx),
                )
            }
        }
    }
}

@Composable
fun LivePulsingDot(
    modifier: Modifier = Modifier,
    color: Color = SawalTheme.neo.coral,
) {
    val policy = currentMotionPolicy()
    val scale = if (policy.animationsEnabled) {
        val transition: InfiniteTransition = rememberInfiniteTransition(label = "live_dot")
        val anim by transition.animateFloat(
            initialValue = 0.8f,
            targetValue = 1.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "live_dot_scale",
        )
        anim
    } else {
        1f
    }
    Box(
        modifier = modifier
            .size(10.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(color = color, shape = CircleShape)
            .border(width = 1.5.dp, color = SawalTheme.neo.border, shape = CircleShape),
    )
}
