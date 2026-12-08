package com.devvardhan.sawal.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.core.designsystem.motion.LivePulsingDot
import com.devvardhan.sawal.core.designsystem.motion.MotionTokens
import com.devvardhan.sawal.core.designsystem.motion.SawalHaptics

@Composable
private fun NeoActionButton(
    text: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    showArrow: Boolean = false,
    shape: Shape = MaterialTheme.shapes.large,
    contentPadding: PaddingValues = PaddingValues(horizontal = SawalSpacing.xl, vertical = SawalSpacing.md),
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val active = enabled && !isLoading
    val shadowOffset = rememberNeoPressOffset(
        interactionSource = interactionSource,
        enabled = active,
        maxOffset = neo.shadowOffset,
    )

    val resolvedContainer = if (active || isLoading) containerColor else neo.disabledFill
    val resolvedContent = if (active || isLoading) contentColor else neo.disabledContent
    val resolvedBorderModifier = if (active || isLoading) {
        Modifier
            .hardShadow(offset = shadowOffset, color = neo.hardShadow, shape = shape)
            .neoPressTranslation(shadowOffset, neo.shadowOffset, active)
            .clip(shape)
            .background(resolvedContainer, shape)
            .border(neo.borderWidth, borderColor, shape)
    } else {
        Modifier
            .clip(shape)
            .background(resolvedContainer, shape)
            .dashedNeoBorder(color = neo.disabledBorder, width = 2.dp, shape = shape)
    }

    Box(
        modifier = modifier
            .sizeIn(minHeight = SawalSpacing.minTouchTarget)
            .then(resolvedBorderModifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = active,
                onClick = {
                    SawalHaptics.tick(view, policy)
                    onClick()
                },
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = resolvedContent,
                )
                Spacer(modifier = Modifier.width(SawalSpacing.sm))
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = resolvedContent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(SawalSpacing.sm))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = resolvedContent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (showArrow && !isLoading) {
                Spacer(modifier = Modifier.width(SawalSpacing.sm))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = resolvedContent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    showArrow: Boolean = false,
) {
    val neo = SawalTheme.neo
    NeoActionButton(
        text = text,
        onClick = onClick,
        containerColor = neo.primaryButtonFill,
        contentColor = neo.primaryButtonContent,
        borderColor = neo.border,
        modifier = modifier,
        enabled = enabled,
        isLoading = isLoading,
        leadingIcon = leadingIcon,
        showArrow = showArrow,
    )
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val neo = SawalTheme.neo
    NeoActionButton(
        text = text,
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        borderColor = neo.border,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        contentPadding = PaddingValues(horizontal = SawalSpacing.lg, vertical = SawalSpacing.md),
    )
}

@Composable
fun TertiaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    val contentColor = if (enabled) MaterialTheme.colorScheme.onSurface else neo.disabledContent
    Row(
        modifier = modifier
            .sizeIn(minHeight = SawalSpacing.minTouchTarget)
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled) {
                SawalHaptics.tick(view, policy)
                onClick()
            }
            .padding(horizontal = SawalSpacing.md, vertical = SawalSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(SawalSpacing.xs))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
        )
    }
}

@Composable
fun DestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = false,
) {
    val neo = SawalTheme.neo
    NeoActionButton(
        text = text,
        onClick = onClick,
        containerColor = if (outlined) MaterialTheme.colorScheme.surface else neo.coral,
        contentColor = if (outlined) neo.coral else neo.onCoral,
        borderColor = if (outlined) neo.coral else neo.border,
        modifier = modifier,
        enabled = enabled,
    )
}

@Composable
fun SawalFab(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val shadowOffset = rememberNeoPressOffset(interactionSource = interactionSource, enabled = true)
    val shape = CircleShape

    Box(
        modifier = modifier
            .sizeIn(minWidth = 56.dp, minHeight = 56.dp)
            .hardShadow(offset = shadowOffset, color = neo.hardShadow, shape = shape)
            .neoPressTranslation(shadowOffset, neo.shadowOffset, enabled = true)
            .clip(shape)
            .background(neo.lime, shape)
            .border(neo.borderWidth, neo.border, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    SawalHaptics.tick(view, policy)
                    onClick()
                },
            )
            .padding(horizontal = if (label != null) SawalSpacing.lg else SawalSpacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (label == null) contentDescription else null,
                tint = neo.onLime,
            )
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = neo.onLime,
                )
            }
        }
    }
}

@Composable
fun SawalCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    border: BorderStroke? = BorderStroke(SawalTheme.neo.borderWidth, SawalTheme.neo.border),
    contentPadding: PaddingValues = PaddingValues(SawalSpacing.lg),
    shadowOffset: androidx.compose.ui.unit.Dp = SawalTheme.neo.shadowOffset,
    content: @Composable ColumnScope.() -> Unit,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    val shape = MaterialTheme.shapes.large
    val interactionSource = remember { MutableInteractionSource() }
    val activeShadow = if (onClick != null) {
        rememberNeoPressOffset(
            interactionSource = interactionSource,
            enabled = true,
            maxOffset = shadowOffset,
        )
    } else {
        shadowOffset
    }

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                SawalHaptics.tick(view, policy)
                onClick()
            },
        )
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .hardShadow(offset = activeShadow, color = neo.hardShadow, shape = shape)
            .neoPressTranslation(activeShadow, shadowOffset, onClick != null)
            .clip(shape)
            .background(containerColor, shape)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(clickMod)
            .padding(contentPadding),
        content = content,
    )
}

enum class StatusChipKind {
    DRAFT,
    UPCOMING,
    LIVE_NOW,
    ENDED,
    ARCHIVED,
    PENDING,
    REJECTED,
    FLAGGED,
    SUCCESS,
    WARNING,
    ERROR,
    INFO,
}

@Composable
fun StatusChip(
    kind: StatusChipKind,
    label: String,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    val semantic = SawalTheme.semanticColors
    val (bg, fg) = when (kind) {
        StatusChipKind.LIVE_NOW -> neo.coral to neo.onCoral
        StatusChipKind.UPCOMING, StatusChipKind.INFO -> neo.purple to neo.onPurple
        StatusChipKind.SUCCESS -> neo.lime to neo.onLime
        StatusChipKind.PENDING, StatusChipKind.WARNING, StatusChipKind.FLAGGED -> neo.amber to neo.onAmber
        StatusChipKind.REJECTED, StatusChipKind.ERROR -> semantic.errorContainer to semantic.onErrorContainer
        StatusChipKind.DRAFT, StatusChipKind.ENDED, StatusChipKind.ARCHIVED ->
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bg,
        border = BorderStroke(2.dp, neo.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = SawalSpacing.md, vertical = SawalSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.xs),
        ) {
            if (kind == StatusChipKind.LIVE_NOW) {
                LivePulsingDot(color = Color.White)
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SawalWordmark(
    modifier: Modifier = Modifier,
    fontSizeScale: Float = 1f,
) {
    val neo = SawalTheme.neo
    val baseStyle = MaterialTheme.typography.headlineSmall
    Text(
        text = buildAnnotatedString {
            append("Sawal")
            withStyle(SpanStyle(color = neo.lime)) {
                append(".")
            }
        },
        style = baseStyle.copy(
            fontWeight = FontWeight.Bold,
            fontSize = baseStyle.fontSize * fontSizeScale,
        ),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

@Composable
fun TimerPill(
    text: String,
    urgent: Boolean,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val pulseScale = if (urgent && policy.animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "timer_urgent_pulse")
        val anim by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 500),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "timer_pulse_scale",
        )
        anim
    } else {
        1f
    }

    val bg = if (urgent) neo.coral else MaterialTheme.colorScheme.surface
    val fg = if (urgent) neo.onCoral else neo.coral
    val borderColor = if (urgent) neo.border else neo.coral

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            }
            .hardShadow(offset = 3.dp, color = neo.hardShadow, shape = CircleShape)
            .clip(CircleShape)
            .background(bg, CircleShape)
            .border(neo.borderWidth, borderColor, CircleShape)
            .padding(horizontal = SawalSpacing.md, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.xs),
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun CounterPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    Box(
        modifier = modifier
            .hardShadow(offset = 3.dp, color = neo.hardShadow, shape = CircleShape)
            .clip(CircleShape)
            .background(neo.purple, CircleShape)
            .border(neo.borderWidth, neo.border, CircleShape)
            .padding(horizontal = SawalSpacing.md, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = neo.onPurple,
            maxLines = 1,
        )
    }
}

@Composable
fun SawalProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = SawalTheme.neo.purple,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (policy.animationsEnabled) {
            tween(durationMillis = MotionTokens.DURATION_MEDIUM_MS)
        } else {
            tween(durationMillis = 0)
        },
        label = "sawal_progress",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface, CircleShape)
            .border(2.dp, neo.border, CircleShape),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedProgress)
                .fillMaxHeight()
                .background(fillColor, CircleShape),
        )
    }
}

@Composable
fun SegmentedProgressBar(
    totalSegments: Int,
    filledSegments: Int,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    val count = totalSegments.coerceAtLeast(1)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SawalSpacing.xs),
    ) {
        repeat(count) { index ->
            val filled = index < filledSegments
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(if (filled) neo.lime else MaterialTheme.colorScheme.surface, CircleShape)
                    .border(2.dp, neo.border, CircleShape),
            )
        }
    }
}

@Composable
fun CodeBlock(
    code: String,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .hardShadow(offset = 3.dp, color = neo.hardShadow, shape = shape)
            .clip(shape)
            .background(neo.codeBackground, shape)
            .border(neo.borderWidth, neo.border, shape)
            .horizontalScroll(rememberScrollState())
            .padding(SawalSpacing.md),
    ) {
        Text(
            text = code,
            style = SawalCodeTextStyle,
            color = neo.codeText,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            TertiaryButton(text = actionLabel, onClick = onAction)
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val policy = SawalTheme.motionPolicy
    val view = LocalView.current
    val clickableModifier = if (onClick != null) {
        Modifier.clickable {
            SawalHaptics.tick(view, policy)
            onClick()
        }
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = SawalSpacing.minTouchTarget)
            .then(clickableModifier)
            .padding(horizontal = SawalSpacing.lg, vertical = SawalSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SawalSpacing.md),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    SawalCard(
        modifier = modifier,
        containerColor = containerColor,
        contentPadding = PaddingValues(horizontal = SawalSpacing.sm, vertical = SawalSpacing.md),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(SawalSpacing.xs))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ProgressHeader(
    progressText: String,
    progressFraction: Float,
    modifier: Modifier = Modifier,
    timerText: String? = null,
    timerUrgent: Boolean = false,
    secondaryTimerText: String? = null,
    warningsText: String? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CounterPill(text = progressText)
            if (!timerText.isNullOrBlank()) {
                TimerPill(text = timerText, urgent = timerUrgent)
            }
        }
        if (!warningsText.isNullOrBlank() || !secondaryTimerText.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
            ) {
                if (!warningsText.isNullOrBlank()) {
                    StatusChip(kind = StatusChipKind.WARNING, label = warningsText)
                }
                if (!secondaryTimerText.isNullOrBlank()) {
                    StatusChip(kind = StatusChipKind.DRAFT, label = secondaryTimerText)
                }
            }
        }
        SawalProgressBar(progress = progressFraction)
    }
}

@Composable
fun SawalSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val shape = MaterialTheme.shapes.medium
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(horizontal = SawalSpacing.screenMargin, vertical = SawalSpacing.sm),
    ) { data ->
        AnimatedVisibility(
            visible = true,
            enter = if (policy.animationsEnabled) {
                slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(MotionTokens.DURATION_FAST_MS))
            } else {
                fadeIn(tween(0))
            },
            exit = if (policy.animationsEnabled) {
                slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(MotionTokens.DURATION_FAST_MS))
            } else {
                fadeOut(tween(0))
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .hardShadow(offset = 3.dp, color = neo.hardShadow, shape = shape)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surface, shape)
                    .border(neo.borderWidth, neo.border, shape)
                    .padding(horizontal = SawalSpacing.lg, vertical = SawalSpacing.md),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = data.visuals.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    val actionLabel = data.visuals.actionLabel
                    if (actionLabel != null) {
                        Spacer(modifier = Modifier.width(SawalSpacing.sm))
                        TertiaryButton(
                            text = actionLabel,
                            onClick = { data.performAction() },
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SawalButtonsAndCardsPreview() {
    SawalTheme {
        Column(
            modifier = Modifier.padding(SawalSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm)) {
                StatusChip(StatusChipKind.LIVE_NOW, "LIVE")
                StatusChip(StatusChipKind.UPCOMING, "Upcoming")
                StatusChip(StatusChipKind.SUCCESS, "Open")
            }
            PrimaryButton(
                text = "Next Question",
                onClick = {},
                showArrow = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm)) {
                SecondaryButton(text = "Skip", onClick = {})
                DestructiveButton(text = "Delete", onClick = {})
                SawalFab(icon = Icons.Default.Add, contentDescription = "Add", onClick = {})
            }
            SawalCard(onClick = {}) {
                ListRow(
                    title = "Privacy and data",
                    subtitle = "View what is stored",
                    leadingIcon = Icons.Outlined.Info,
                )
            }
        }
    }
}
