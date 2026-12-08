package com.devvardhan.sawal.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.EmptyState
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalPullToRefreshBox
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SawalTopBarAction
import com.devvardhan.sawal.core.designsystem.SectionHeader
import com.devvardhan.sawal.core.designsystem.StatusChip
import com.devvardhan.sawal.core.designsystem.StatusChipKind
import com.devvardhan.sawal.core.designsystem.UiStateContent
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.feature.auth.InlineErrorCard
import com.devvardhan.sawal.feature.subjects.HomeLiveQuizUi
import kotlinx.coroutines.delay

@Composable
fun StudentHomeScreen(
    profile: UserProfile,
    onQuizClick: (String) -> Unit,
    onBrowseClick: () -> Unit,
    onResumeOpenQuiz: (String) -> Unit,
    onResumeLiveQuiz: (String) -> Unit,
    onOpenReview: (String) -> Unit,
    onHistoryClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StudentHomeViewModel = hiltViewModel(),
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }
    LaunchedEffect(viewModel) {
        while (true) {
            delay(1_000L)
            viewModel.onClockTick()
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val firstName = profile.name.orEmpty().trim().substringBefore(" ")
        .ifBlank { stringResource(R.string.role_label_student) }

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(R.string.student_home_greeting_format, firstName),
                subtitle = profile.branch?.takeIf { it.isNotBlank() },
                actions = listOf(
                    SawalTopBarAction(
                        label = stringResource(R.string.action_refresh),
                        icon = Icons.Default.Refresh,
                        onClick = viewModel::refresh,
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
            if (state.refreshError != null) {
                InlineErrorCard(
                    message = state.refreshError!!.asString(),
                    isNoInternet = state.refreshNoInternet,
                    onRetry = viewModel::refresh,
                    modifier = Modifier.padding(
                        horizontal = SawalSpacing.screenMargin,
                        vertical = SawalSpacing.sm,
                    ),
                )
            }

            SawalPullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                if (state.contentState is UiState.Empty) {
                    EmptyState(
                        title = stringResource(R.string.student_home_empty_title),
                        message = stringResource(R.string.student_home_empty_message),
                        actionLabel = stringResource(R.string.student_home_browse_subjects),
                        onAction = onBrowseClick,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    UiStateContent(
                        state = state.contentState,
                        onRetry = viewModel::refresh,
                        emptyTitle = stringResource(R.string.student_home_empty_title),
                        emptyMessage = stringResource(R.string.student_home_empty_message),
                        modifier = Modifier.fillMaxSize(),
                    ) { model ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = SawalSpacing.screenMargin,
                        vertical = SawalSpacing.md,
                    ),
                    verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
                ) {
                    if (model.liveNow.isNotEmpty()) {
                        item(key = "header_live") {
                            SectionHeader(title = stringResource(R.string.section_live_now))
                        }
                        items(items = model.liveNow, key = { "live_${it.quiz.id}" }) { item ->
                            StudentHomeLiveCard(
                                item = item,
                                isLiveNow = true,
                                onClick = { onQuizClick(item.quiz.id) },
                            )
                        }
                    }

                    if (model.inProgress.isNotEmpty()) {
                        item(key = "header_continue") {
                            SectionHeader(title = stringResource(R.string.student_home_continue))
                        }
                        items(items = model.inProgress, key = { "prog_${it.id}" }) { attempt ->
                            StudentHomeAttemptCard(
                                item = attempt,
                                isInProgress = true,
                                onClick = {
                                    if (attempt.quizKind == QuizKind.LIVE && !attempt.isReplay) {
                                        onResumeLiveQuiz(attempt.quizId)
                                    } else {
                                        onResumeOpenQuiz(attempt.quizId)
                                    }
                                },
                            )
                        }
                    }

                    if (model.upcoming.isNotEmpty()) {
                        item(key = "header_upcoming") {
                            SectionHeader(title = stringResource(R.string.section_upcoming_live))
                        }
                        items(items = model.upcoming, key = { "up_${it.quiz.id}" }) { item ->
                            StudentHomeLiveCard(
                                item = item,
                                isLiveNow = false,
                                onClick = { onQuizClick(item.quiz.id) },
                            )
                        }
                    }

                    if (model.recentResults.isNotEmpty()) {
                        item(key = "header_recent") {
                            SectionHeader(
                                title = stringResource(R.string.student_home_recent_results),
                                actionLabel = stringResource(R.string.tab_history),
                                onAction = onHistoryClick,
                            )
                        }
                        items(items = model.recentResults, key = { "res_${it.id}" }) { attempt ->
                            StudentHomeAttemptCard(
                                item = attempt,
                                isInProgress = false,
                                onClick = {
                                    if (attempt.canReview) {
                                        onOpenReview(attempt.id)
                                    } else {
                                        onQuizClick(attempt.quizId)
                                    }
                                },
                            )
                        }
                    }
                }
            }
            }
        }
        }
    }
}

@Composable
private fun StudentHomeLiveCard(
    item: HomeLiveQuizUi,
    isLiveNow: Boolean,
    onClick: () -> Unit,
) {
    SawalCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.quiz.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!item.subjectName.isNullOrBlank()) {
                    Text(
                        text = item.subjectName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            StatusChip(
                kind = if (isLiveNow) StatusChipKind.LIVE_NOW else StatusChipKind.UPCOMING,
                label = stringResource(
                    if (isLiveNow) R.string.quiz_status_live_now else R.string.quiz_status_upcoming,
                ),
            )
        }
        Spacer(modifier = Modifier.height(SawalSpacing.xs))
        val countdownText = CountdownFormatter.formatCountdownMillis(item.remainingMillis)
        Text(
            text = stringResource(
                if (isLiveNow) R.string.countdown_ends_in_format else R.string.countdown_starts_in_format,
                countdownText,
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun StudentHomeAttemptCard(
    item: AttemptHistoryItem,
    isInProgress: Boolean,
    onClick: () -> Unit,
) {
    SawalCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.quizTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.subjectName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isInProgress) {
                StatusChip(
                    kind = StatusChipKind.WARNING,
                    label = stringResource(R.string.student_home_continue),
                )
            } else if (item.score != null) {
                StatusChip(
                    kind = StatusChipKind.SUCCESS,
                    label = "${item.score}/${item.total}",
                )
            }
        }
    }
}
