package com.devvardhan.sawal.feature.leaderboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.EmptyState
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SawalTopBarAction
import com.devvardhan.sawal.core.designsystem.StatusChip
import com.devvardhan.sawal.core.designsystem.StatusChipKind
import com.devvardhan.sawal.core.designsystem.UiStateContent
import com.devvardhan.sawal.core.designsystem.motion.MotionTokens
import com.devvardhan.sawal.core.designsystem.motion.NeoConfettiBurst
import com.devvardhan.sawal.core.designsystem.motion.staggeredFadeUp
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.model.LeaderboardEntry
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.feature.auth.InlineErrorCard
import kotlinx.coroutines.delay

@Composable
fun LeaderboardRouteScreen(
    quizId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LeaderboardViewModel = hiltViewModel(),
) {
    LaunchedEffect(quizId) {
        viewModel.configure(quizId)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(quizId, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (viewModel.shouldContinuePolling()) {
                delay(LeaderboardViewModel.POLL_INTERVAL_MS)
                viewModel.pollTick()
            }
        }
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()

    LeaderboardScreen(
        state = state,
        onBack = onBack,
        onRefresh = { viewModel.refresh() },
        modifier = modifier,
    )
}

@Composable
fun LeaderboardScreen(
    state: LeaderboardScreenState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val model = (state.contentState as? UiState.Content)?.data

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(R.string.leaderboard_title),
                subtitle = model?.quizTitle?.takeIf { it.isNotBlank() },
                onBack = onBack,
                actions = listOf(
                    SawalTopBarAction(
                        label = stringResource(R.string.action_retry),
                        icon = Icons.Default.Refresh,
                        onClick = onRefresh,
                        enabled = !state.isRefreshing,
                    ),
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            UiStateContent(
                state = state.contentState,
                onRetry = onRefresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { data ->
                val ownEntry = data.currentUserId?.let { uid ->
                    data.entries.firstOrNull { it.userId == uid }
                }
                val isFirstPlace = ownEntry?.rank == 1L
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (state.actionError != null) {
                            InlineErrorCard(
                                message = state.actionError.asString(),
                                isNoInternet = state.actionNoInternet,
                                onRetry = onRefresh,
                            )
                        }

                        if (data.showNotRankedBanner) {
                            SawalCard(
                                containerColor = SawalTheme.neo.amber,
                                contentPadding = PaddingValues(SawalSpacing.md),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.leaderboard_not_ranked_note),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SawalTheme.neo.onAmber,
                                )
                            }
                        }

                        when {
                            data.visibility == LeaderboardVisibility.HIDDEN -> {
                                EmptyState(
                                    title = stringResource(R.string.leaderboard_title),
                                    message = stringResource(R.string.leaderboard_hidden_message),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            data.entries.isEmpty() -> {
                                EmptyState(
                                    title = stringResource(R.string.leaderboard_title),
                                    message = stringResource(R.string.leaderboard_empty_message),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            else -> {
                                if (data.isPollingStopped) {
                                    Text(
                                        text = stringResource(R.string.leaderboard_polling_paused),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (ownEntry != null && ownEntry.rank > 3L) {
                                    LeaderboardRowCard(entry = ownEntry, isOwnRow = true)
                                }
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    val podiumEntries = data.entries.take(3)
                                    if (podiumEntries.isNotEmpty()) {
                                        item(key = "podium") {
                                            LeaderboardPodium(
                                                topEntries = podiumEntries,
                                                currentUserId = data.currentUserId,
                                            )
                                        }
                                    }
                                    val remaining = data.entries.drop(3)
                                    itemsIndexed(
                                        items = remaining,
                                        key = { _, it -> "${it.rank}-${it.userId ?: it.displayName ?: it.submittedAt}" },
                                    ) { idx, entry ->
                                        val isOwn = data.currentUserId != null && entry.userId == data.currentUserId
                                        LeaderboardRowCard(
                                            entry = entry,
                                            isOwnRow = isOwn,
                                            modifier = Modifier.staggeredFadeUp(idx),
                                        )
                                    }
                                    item { Spacer(modifier = Modifier.height(12.dp)) }
                                }
                            }
                        }
                    }
                    NeoConfettiBurst(trigger = isFirstPlace)
                }
            }
        }
    }
}

@Composable
private fun LeaderboardPodium(
    topEntries: List<LeaderboardEntry>,
    currentUserId: String?,
) {
    val neo = SawalTheme.neo
    val animationsEnabled = SawalTheme.motionPolicy.animationsEnabled
    val first = topEntries.getOrNull(0)
    val second = topEntries.getOrNull(1)
    val third = topEntries.getOrNull(2)
    val ordered = listOfNotNull(second, first, third)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = SawalSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
        verticalAlignment = Alignment.Bottom,
    ) {
        ordered.forEach { entry ->
            val targetHeight = when (entry.rank) {
                1L -> 136.dp
                2L -> 112.dp
                else -> 96.dp
            }
            val heightScale by animateFloatAsState(
                targetValue = 1f,
                animationSpec = if (animationsEnabled) tween(MotionTokens.DURATION_SLOW_MS) else tween(0),
                label = "podium_rise",
            )
            val isOwn = currentUserId != null && entry.userId == currentUserId
            val bg = when (entry.rank) {
                1L -> neo.lime
                2L -> neo.purple
                else -> MaterialTheme.colorScheme.surface
            }
            val fg = when (entry.rank) {
                1L -> neo.onLime
                2L -> neo.onPurple
                else -> MaterialTheme.colorScheme.onSurface
            }

            SawalCard(
                containerColor = bg,
                contentPadding = PaddingValues(SawalSpacing.sm),
                modifier = Modifier
                    .weight(1f)
                    .height(targetHeight * heightScale),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "#${entry.rank}${if (isOwn) " ★" else ""}",
                        style = MaterialTheme.typography.titleMedium,
                        color = fg,
                    )
                    Text(
                        text = entry.displayName?.takeIf { it.isNotBlank() } ?: "#${entry.rank}",
                        style = MaterialTheme.typography.labelMedium,
                        color = fg,
                        maxLines = 2,
                    )
                    Text(
                        text = "${entry.score}/${entry.total}",
                        style = MaterialTheme.typography.titleSmall,
                        color = fg,
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRowCard(
    entry: LeaderboardEntry,
    isOwnRow: Boolean,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    val bg = if (isOwnRow) neo.lime else MaterialTheme.colorScheme.surface
    val fg = if (isOwnRow) neo.onLime else MaterialTheme.colorScheme.onSurface
    SawalCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = bg,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "#${entry.rank}",
                style = MaterialTheme.typography.titleMedium,
                color = fg,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = entry.displayName?.takeIf { it.isNotBlank() } ?: "#${entry.rank}",
                        style = MaterialTheme.typography.titleSmall,
                        color = fg,
                    )
                    if (isOwnRow) {
                        StatusChip(
                            kind = StatusChipKind.INFO,
                            label = stringResource(R.string.leaderboard_you_badge),
                        )
                    }
                }
                Text(
                    text = stringResource(
                        R.string.leaderboard_row_score_format,
                        entry.score,
                        entry.total,
                        CountdownFormatter.formatDurationSeconds(entry.timeTakenSec.toLong()),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOwnRow) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LeaderboardPreview() {
    SawalTheme {
        LeaderboardScreen(
            state = LeaderboardScreenState(
                contentState = UiState.Content(
                    LeaderboardUiModel(
                        quizTitle = "OS Midterm Live",
                        visibility = LeaderboardVisibility.NAMES,
                        currentUserId = "u-2",
                        entries = listOf(
                            LeaderboardEntry(1, "u-1", "Aarav Sharma", 10, 10, 120, ""),
                            LeaderboardEntry(2, "u-2", "Priya Verma", 9, 10, 145, ""),
                        ),
                        showNotRankedBanner = false,
                        isPollingStopped = false,
                    ),
                ),
            ),
            onBack = {},
            onRefresh = {},
        )
    }
}
