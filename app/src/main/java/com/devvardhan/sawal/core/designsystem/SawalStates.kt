package com.devvardhan.sawal.core.designsystem

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText

@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    message: String = stringResource(R.string.state_loading),
) {
    val neo = SawalTheme.neo
    val policy = SawalTheme.motionPolicy
    val blockColors = listOf(neo.lime, neo.purple, neo.coralSurface)
    val transition = rememberInfiniteTransition(label = "neo_loading_blocks")

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(SawalSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            blockColors.forEachIndexed { index, color ->
                val bounceY = if (policy.animationsEnabled) {
                    val anim by transition.animateFloat(
                        initialValue = 0f,
                        targetValue = -10f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(
                                durationMillis = 360,
                                delayMillis = index * 110,
                            ),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "block_$index",
                    )
                    anim
                } else {
                    0f
                }
                val shape = RoundedCornerShape(6.dp)
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { translationY = bounceY.dp.toPx() }
                        .hardShadow(offset = 2.dp, color = neo.hardShadow, shape = shape)
                        .clip(shape)
                        .background(color, shape)
                        .border(2.dp, neo.border, shape),
                )
            }
        }
        Spacer(modifier = Modifier.height(SawalSpacing.lg))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun EmptyState(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Inbox,
    title: String = stringResource(R.string.state_empty_default_title),
    message: String = stringResource(R.string.state_empty_default_message),
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val neo = SawalTheme.neo
    val shape = MaterialTheme.shapes.large
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(SawalSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .hardShadow(offset = 3.dp, color = neo.hardShadow, shape = shape)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface, shape)
                .border(neo.borderWidth, neo.border, shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.height(SawalSpacing.lg))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(SawalSpacing.sm))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(SawalSpacing.lg))
            PrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    isNoInternet: Boolean = false,
) {
    val neo = SawalTheme.neo
    val shape = MaterialTheme.shapes.large
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(SawalSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .hardShadow(offset = 3.dp, color = neo.hardShadow, shape = shape)
                .clip(shape)
                .background(neo.coralSurface, shape)
                .border(neo.borderWidth, neo.border, shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isNoInternet) Icons.Outlined.CloudOff else Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = neo.onCoralSurface,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.height(SawalSpacing.lg))
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(SawalSpacing.sm))
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(SawalSpacing.lg))
        PrimaryButton(
            text = stringResource(R.string.action_retry),
            onClick = onRetry,
        )
    }
}

@Composable
fun <T> UiStateContent(
    state: UiState<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    emptyIcon: ImageVector = Icons.Outlined.Inbox,
    emptyTitle: String = stringResource(R.string.state_empty_default_title),
    emptyMessage: String = stringResource(R.string.state_empty_default_message),
    emptyActionLabel: String? = null,
    onEmptyAction: (() -> Unit)? = null,
    content: @Composable (T) -> Unit,
) {
    Box(modifier = modifier) {
        when (state) {
            UiState.Loading -> LoadingState()
            UiState.Empty -> EmptyState(
                icon = emptyIcon,
                title = emptyTitle,
                message = emptyMessage,
                actionLabel = emptyActionLabel,
                onAction = onEmptyAction,
            )
            UiState.NoInternet -> ErrorState(
                title = stringResource(R.string.error_no_internet_title),
                message = stringResource(R.string.error_no_internet),
                isNoInternet = true,
                onRetry = onRetry,
            )
            is UiState.Error -> ErrorState(
                title = null,
                message = state.message.asString(),
                isNoInternet = false,
                onRetry = onRetry,
            )
            is UiState.Content -> content(state.data)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SawalPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val neo = SawalTheme.neo
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = state,
        modifier = modifier,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = neo.lime,
                color = neo.onLime,
            )
        },
    ) {
        content()
    }
}

@Preview(showBackground = true)
@Composable
private fun StatesPreview() {
    SawalTheme {
        UiStateContent<List<String>>(
            state = UiState.Error(UiText.Plain("Could not reach the server.")),
            onRetry = {},
        ) {}
    }
}
