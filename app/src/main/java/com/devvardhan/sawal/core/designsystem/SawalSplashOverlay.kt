package com.devvardhan.sawal.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devvardhan.sawal.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SplashYellow = Color(0xFFFFD43B)
private val SplashPink = Color(0xFFFF6B9D)
private val SplashBlue = Color(0xFF60B5FF)
private val SplashLavender = Color(0xFFC084FC)

private data class SplashTileSpec(
    val letter: String,
    val fill: Color,
    val rotationDeg: Float,
)

private val SawalSplashTiles = listOf(
    SplashTileSpec("S", SplashPink, -4f),
    SplashTileSpec("A", SplashYellow, 3f),
    SplashTileSpec("W", SplashBlue, -2f),
    SplashTileSpec("A", SplashLavender, 4f),
    SplashTileSpec("L", NeoLime, -3f),
)

@Composable
fun SawalAnimatedSplashOverlay(
    modifier: Modifier = Modifier,
) {
    val animationsEnabled = SawalTheme.motionPolicy.animationsEnabled
    val bannerAlpha = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val logoScale = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val logoTilt = remember { Animatable(0f) }
    val tileScales = remember {
        List(SawalSplashTiles.size) { Animatable(if (animationsEnabled) 0f else 1f) }
    }
    val tileDropY = remember {
        List(SawalSplashTiles.size) { Animatable(if (animationsEnabled) -28f else 0f) }
    }
    val quizStickerScale = remember { Animatable(if (animationsEnabled) 0f else 1f) }

    LaunchedEffect(animationsEnabled) {
        if (!animationsEnabled) return@LaunchedEffect

        // 0–270ms: Diagonal ticker banners appear first on the cream grid
        launch {
            bannerAlpha.animateTo(1f, animationSpec = tween(durationMillis = 220))
        }

        // 270–750ms: Logo pops in with big overshoot (matching splash.gif frame 16 -> 24)
        launch {
            delay(250L)
            launch {
                logoScale.animateTo(
                    targetValue = 1f,
                    animationSpec = keyframes {
                        durationMillis = 500
                        0f at 0
                        1.42f at 240 using FastOutSlowInEasing
                        0.94f at 380
                        1f at 500
                    },
                )
            }
            launch {
                logoTilt.animateTo(
                    targetValue = 0f,
                    animationSpec = keyframes {
                        durationMillis = 500
                        -4f at 0
                        -3f at 220
                        0f at 500
                    },
                )
            }
        }

        // 750–1650ms: S A W A L tiles pop in one-by-one from left to right after logo lands
        SawalSplashTiles.forEachIndexed { index, _ ->
            launch {
                delay(760L + index * 170L)
                launch {
                    tileScales[index].animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.5f,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                }
                launch {
                    tileDropY[index].animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.55f,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                }
            }
        }

        // 1750ms: "QUIZ!" blue sticker pops onto top-right corner LAST, after S A W A L finishes
        launch {
            delay(1750L)
            quizStickerScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.48f,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
    }

    val tickerTransition = rememberInfiniteTransition(label = "splash_ticker")
    val tickerShift by tickerTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (animationsEnabled) -180f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "splash_ticker_shift",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .neoGridBackground(
                backgroundColor = NeoLightBackground,
                lineColor = NeoGridLine,
            ),
    ) {
        val bannerWidth = maxWidth * 1.45f

        // Top diagonal yellow ticker tape
        SplashDiagonalBanner(
            text = "SAWAL ?   SAWAL ?   SAWAL ?   SAWAL ?   SAWAL ?   SAWAL ?   ",
            backgroundColor = SplashYellow,
            rotationDeg = -6.5f,
            shiftPx = tickerShift,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 18.dp)
                .requiredWidth(bannerWidth)
                .graphicsLayer { alpha = bannerAlpha.value },
        )

        // Bottom diagonal pink ticker tape
        SplashDiagonalBanner(
            text = "A B C D   A B C D   A B C D   A B C D   A B C D   A B C D   ",
            backgroundColor = SplashPink,
            rotationDeg = 6.5f,
            shiftPx = -tickerShift,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 22.dp)
                .requiredWidth(bannerWidth)
                .graphicsLayer { alpha = bannerAlpha.value },
        )

        // Centerpiece: Sawal logo + "QUIZ!" sticker + S A W A L neo tiles
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = SawalSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Image(
                    painter = painterResource(R.drawable.sawal_logo),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier
                        .padding(top = 14.dp, end = 12.dp)
                        .size(168.dp)
                        .graphicsLayer {
                            scaleX = logoScale.value
                            scaleY = logoScale.value
                            rotationZ = logoTilt.value
                        },
                )

                Box(
                    modifier = Modifier
                        .offset(x = 6.dp, y = (-4).dp)
                        .graphicsLayer {
                            scaleX = quizStickerScale.value
                            scaleY = quizStickerScale.value
                            rotationZ = -11f
                        }
                        .hardShadow(offset = 3.dp, color = NeoInk, shape = RectangleShape)
                        .background(SplashBlue, RectangleShape)
                        .border(2.5.dp, NeoInk, RectangleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "QUIZ!",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = NeoInk,
                    )
                }
            }

            Spacer(modifier = Modifier.height(34.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SawalSplashTiles.forEachIndexed { index, spec ->
                    val scale = tileScales[index].value
                    val dropY = tileDropY[index].value
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 52.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationY = dropY.dp.toPx()
                                rotationZ = spec.rotationDeg
                            }
                            .hardShadow(offset = 4.dp, color = NeoInk, shape = RectangleShape)
                            .background(spec.fill, RectangleShape)
                            .border(2.5.dp, NeoInk, RectangleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = spec.letter,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = NeoInk,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplashDiagonalBanner(
    text: String,
    backgroundColor: Color,
    rotationDeg: Float,
    shiftPx: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .graphicsLayer {
                rotationZ = rotationDeg
            }
            .background(backgroundColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(NeoInk),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                ),
                color = NeoInk,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.graphicsLayer {
                    translationX = shiftPx
                },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(NeoInk),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SawalAnimatedSplashOverlayPreview() {
    SawalTheme {
        SawalAnimatedSplashOverlay()
    }
}
