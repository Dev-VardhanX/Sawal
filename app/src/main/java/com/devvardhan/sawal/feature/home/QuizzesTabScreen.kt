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
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalChoiceChips
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SawalTopBarAction
import com.devvardhan.sawal.core.designsystem.StatusChip
import com.devvardhan.sawal.core.designsystem.StatusChipKind
import com.devvardhan.sawal.core.designsystem.UiStateContent
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.feature.auth.InlineErrorCard

@Composable
fun QuizzesTabScreen(
    onOpenQuizResults: (String) -> Unit,
    onEditQuiz: (subjectId: String, quizId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QuizzesTabViewModel = hiltViewModel(),
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(R.string.quizzes_tab_title),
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

            val filters = QuizTabFilter.entries
            val filterLabels = filters.map { f ->
                when (f) {
                    QuizTabFilter.ALL -> stringResource(R.string.quizzes_filter_all)
                    QuizTabFilter.LIVE -> stringResource(R.string.quizzes_filter_live)
                    QuizTabFilter.OPEN -> stringResource(R.string.quizzes_filter_open)
                    QuizTabFilter.DRAFT -> stringResource(R.string.quizzes_filter_draft)
                    QuizTabFilter.ENDED -> stringResource(R.string.quizzes_filter_ended)
                }
            }
            SawalChoiceChips(
                options = filterLabels,
                selectedIndex = filters.indexOf(state.selectedFilter),
                onSelect = { idx -> viewModel.selectFilter(filters[idx]) },
                modifier = Modifier.padding(
                    horizontal = SawalSpacing.screenMargin,
                    vertical = SawalSpacing.sm,
                ),
            )

            UiStateContent(
                state = state.listState,
                onRetry = viewModel::refresh,
                emptyTitle = stringResource(R.string.quizzes_tab_empty_title),
                emptyMessage = if (state.selectedFilter == QuizTabFilter.ALL) {
                    stringResource(R.string.quizzes_tab_empty_message)
                } else {
                    stringResource(R.string.quizzes_tab_empty_filtered)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { items ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = SawalSpacing.screenMargin,
                        vertical = SawalSpacing.sm,
                    ),
                    verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
                ) {
                    items(items = items, key = { it.quiz.id }) { item ->
                        val quiz = item.quiz
                        SawalCard(
                            onClick = {
                                if (quiz.status == QuizStatus.DRAFT && !quiz.hasAttempts) {
                                    onEditQuiz(quiz.subjectId, quiz.id)
                                } else {
                                    onOpenQuizResults(quiz.id)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = quiz.title,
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
                                val chipKind = when (item.displayState) {
                                    QuizDisplayState.LIVE_NOW -> StatusChipKind.LIVE_NOW
                                    QuizDisplayState.UPCOMING -> StatusChipKind.UPCOMING
                                    QuizDisplayState.ENDED -> StatusChipKind.ENDED
                                    QuizDisplayState.DRAFT -> StatusChipKind.DRAFT
                                    QuizDisplayState.ARCHIVED -> StatusChipKind.ARCHIVED
                                    QuizDisplayState.OPEN_PUBLISHED -> StatusChipKind.SUCCESS
                                }
                                val chipLabel = when (item.displayState) {
                                    QuizDisplayState.LIVE_NOW -> stringResource(R.string.quiz_status_live_now)
                                    QuizDisplayState.UPCOMING -> stringResource(R.string.quiz_status_upcoming)
                                    QuizDisplayState.ENDED -> stringResource(R.string.quiz_status_ended)
                                    QuizDisplayState.DRAFT -> stringResource(R.string.quizzes_filter_draft)
                                    QuizDisplayState.ARCHIVED -> stringResource(R.string.quiz_status_archived)
                                    QuizDisplayState.OPEN_PUBLISHED -> stringResource(R.string.quiz_kind_open)
                                }
                                StatusChip(kind = chipKind, label = chipLabel)
                            }
                            Spacer(modifier = Modifier.height(SawalSpacing.xs))
                            Text(
                                text = stringResource(
                                    R.string.quiz_question_count_format,
                                    quiz.questionCount,
                                ) + " · " + stringResource(
                                    if (quiz.kind == QuizKind.LIVE) R.string.quiz_kind_live else R.string.quiz_kind_open,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
