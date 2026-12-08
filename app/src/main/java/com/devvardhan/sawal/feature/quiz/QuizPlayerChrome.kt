package com.devvardhan.sawal.feature.quiz

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.CounterPill
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalProgressBar
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalWordmark
import com.devvardhan.sawal.core.designsystem.SecondaryButton
import com.devvardhan.sawal.core.designsystem.TimerPill
import com.devvardhan.sawal.core.designsystem.hardShadow
import com.devvardhan.sawal.core.designsystem.motion.MotionTokens
import com.devvardhan.sawal.core.designsystem.motion.SawalHaptics
import com.devvardhan.sawal.core.designsystem.neoPressTranslation
import com.devvardhan.sawal.core.designsystem.rememberNeoPressOffset

@Composable
fun QuizPlayerTopBar(
    onLeaveClick: () -> Unit,
    leaveEnabled: Boolean,
    currentIndex: Int?,
    totalQuestions: Int?,
    modifier: Modifier = Modifier,
    timerText: String? = null,
    timerUrgent: Boolean = false,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val shadowOffset = rememberNeoPressOffset(
        interactionSource = interactionSource,
        enabled = leaveEnabled,
        maxOffset = 3.dp,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SawalSpacing.screenMargin, vertical = SawalSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = SawalSpacing.minTouchTarget, minHeight = SawalSpacing.minTouchTarget)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = leaveEnabled,
                        onClick = {
                            SawalHaptics.tick(view, policy)
                            onLeaveClick()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .hardShadow(offset = shadowOffset, color = neo.hardShadow, shape = CircleShape)
                        .neoPressTranslation(shadowOffset, 3.dp, leaveEnabled)
                        .clip(CircleShape)
                        .background(neo.lime, CircleShape)
                        .border(neo.borderWidth, neo.border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_leave_quiz),
                        tint = neo.onLime,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            SawalWordmark()

            Spacer(modifier = Modifier.weight(1f))

            if (!timerText.isNullOrBlank()) {
                TimerPill(text = timerText, urgent = timerUrgent)
            }

            if (currentIndex != null && totalQuestions != null && totalQuestions > 0) {
                CounterPill(
                    text = stringResource(
                        R.string.player_question_counter_format,
                        currentIndex + 1,
                        totalQuestions,
                    ),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(neo.borderWidth)
                .background(neo.border),
        )
    }
}

@Composable
fun QuizPlayerBottomBar(
    currentIndex: Int,
    totalQuestions: Int,
    showSkip: Boolean,
    skipEnabled: Boolean,
    onSkip: () -> Unit,
    primaryText: String,
    primaryEnabled: Boolean,
    primaryShowArrow: Boolean,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(neo.borderWidth)
                .background(neo.border),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SawalSpacing.screenMargin, vertical = SawalSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SawalSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showSkip) {
                    SecondaryButton(
                        text = stringResource(R.string.action_skip_question),
                        onClick = onSkip,
                        enabled = skipEnabled,
                        modifier = Modifier.weight(1f),
                    )
                }
                PrimaryButton(
                    text = primaryText,
                    onClick = onPrimary,
                    enabled = primaryEnabled,
                    showArrow = primaryShowArrow,
                    modifier = Modifier.weight(if (showSkip) 1.35f else 1f),
                )
            }
            if (totalQuestions > 0) {
                SawalProgressBar(
                    progress = (currentIndex + 1).toFloat() / totalQuestions.toFloat(),
                )
            }
        }
    }
}

@Composable
fun <T> QuestionTransitionContainer(
    targetState: T,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val animationsEnabled = SawalTheme.motionPolicy.animationsEnabled
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            if (animationsEnabled) {
                (slideInHorizontally(tween(MotionTokens.DURATION_MEDIUM_MS)) { it / 5 } +
                    fadeIn(tween(MotionTokens.DURATION_MEDIUM_MS)))
                    .togetherWith(
                        slideOutHorizontally(tween(MotionTokens.DURATION_FAST_MS)) { -it / 6 } +
                            fadeOut(tween(MotionTokens.DURATION_FAST_MS)),
                    )
            } else {
                ContentTransform(
                    targetContentEnter = fadeIn(tween(0)),
                    initialContentExit = fadeOut(tween(0)),
                )
            }
        },
        label = "question_transition",
    ) { state ->
        content(state)
    }
}
