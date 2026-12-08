package com.devvardhan.sawal.feature.leaderboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SawalTopBarAction
import com.devvardhan.sawal.core.designsystem.UiStateContent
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
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.leaderboard_not_ranked_note),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp),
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
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(
                                    items = data.entries,
                                    key = { "${it.rank}-${it.userId ?: it.displayName ?: it.submittedAt}" },
                                ) { entry ->
                                    val isOwn = data.currentUserId != null && entry.userId == data.currentUserId
                                    LeaderboardRowCard(entry = entry, isOwnRow = isOwn)
                                }
                                item { Spacer(modifier = Modifier.height(12.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRowCard(
    entry: LeaderboardEntry,
    isOwnRow: Boolean,
) {
    SawalCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (isOwnRow) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "#${entry.rank}",
                style = MaterialTheme.typography.titleMedium,
                color = if (isOwnRow) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = entry.displayName?.takeIf { it.isNotBlank() } ?: "#${entry.rank}",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isOwnRow) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    if (isOwnRow) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.leaderboard_you_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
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
