package com.devvardhan.sawal.feature.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.time.CountdownFormatter
import kotlinx.coroutines.delay

@Composable
fun LiveQuizResultRouteScreen(
    quizId: String,
    attemptId: String,
    reason: LiveSubmitReason,
    score: Int,
    total: Int,
    countsForLeaderboard: Boolean,
    isReplay: Boolean,
    onOpenLeaderboard: (String) -> Unit,
    onOpenReview: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LiveQuizResultViewModel = hiltViewModel(),
) {
    LaunchedEffect(attemptId) {
        viewModel.configure(
            quizId = quizId,
            attemptId = attemptId,
            reason = reason,
            score = score,
            total = total,
            countsForLeaderboard = countsForLeaderboard,
            isReplay = isReplay,
        )
    }

    LaunchedEffect(viewModel) {
        while (true) {
            delay(1_000L)
            viewModel.onClockTick()
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LiveQuizResultScreen(
        state = state,
        onOpenLeaderboard = { onOpenLeaderboard(quizId) },
        onOpenReview = { onOpenReview(attemptId) },
        onDone = onDone,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveQuizResultScreen(
    state: LiveQuizResultUiState,
    onOpenLeaderboard: () -> Unit,
    onOpenReview: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reasonHeadline = stringResource(
        when (state.reason) {
            LiveSubmitReason.SUBMITTED -> R.string.live_result_status_submitted
            LiveSubmitReason.TIME_UP -> R.string.live_result_status_time_up
            LiveSubmitReason.AUTO_VIOLATIONS -> R.string.live_player_auto_submitted_violation
            LiveSubmitReason.FORFEITED -> R.string.live_result_status_forfeited
        },
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.live_result_title)) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.quizTitle.isNotBlank()) {
                Text(
                    text = state.quizTitle,
                    style = MaterialTheme.typography.headlineSmall,
                )
            }

            Surface(
                color = if (state.reason == LiveSubmitReason.AUTO_VIOLATIONS ||
                    state.reason == LiveSubmitReason.FORFEITED
                ) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = reasonHeadline,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (state.reason == LiveSubmitReason.AUTO_VIOLATIONS ||
                        state.reason == LiveSubmitReason.FORFEITED
                    ) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.padding(14.dp),
                )
            }

            if (state.answersUnlocked) {
                val percent = if (state.total > 0) (state.score * 100) / state.total else 0
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.result_score_format, state.score, state.total),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.result_percentage_format, percent),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (state.unlockAtFormatted != null) {
                            Text(
                                text = stringResource(
                                    R.string.live_result_unlocks_at_format,
                                    state.unlockAtFormatted,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        state.unlockRemainingMs?.let { rem ->
                            Text(
                                text = stringResource(
                                    R.string.countdown_unlocks_in_format,
                                    CountdownFormatter.formatCountdownMillis(rem),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            if (!state.countsForLeaderboard || state.reason == LiveSubmitReason.AUTO_VIOLATIONS ||
                state.reason == LiveSubmitReason.FORFEITED
            ) {
                Text(
                    text = stringResource(R.string.live_result_unranked_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (state.answersUnlocked) {
                Button(
                    onClick = onOpenReview,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.action_open_review))
                }
            }

            if (state.canShowLeaderboard) {
                OutlinedButton(
                    onClick = onOpenLeaderboard,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.action_view_leaderboard))
                }
            }

            TextButton(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_done))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LiveQuizResultLockedPreview() {
    SawalTheme {
        LiveQuizResultScreen(
            state = LiveQuizResultUiState(
                quizId = "qz-1",
                attemptId = "att-1",
                quizTitle = "OS Midterm Live",
                reason = LiveSubmitReason.SUBMITTED,
                score = 3,
                total = 4,
                countsForLeaderboard = true,
                answersUnlocked = false,
                unlockAtFormatted = "18:10:30",
                unlockRemainingMs = 240_000L,
            ),
            onOpenLeaderboard = {},
            onOpenReview = {},
            onDone = {},
        )
    }
}
