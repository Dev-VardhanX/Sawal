package com.devvardhan.sawal.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.devvardhan.sawal.core.designsystem.EmptyState
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalPullToRefreshBox
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SawalTopBarAction
import com.devvardhan.sawal.core.designsystem.SecondaryButton
import com.devvardhan.sawal.core.designsystem.SectionHeader
import com.devvardhan.sawal.core.designsystem.StatTile
import com.devvardhan.sawal.core.designsystem.StatusChip
import com.devvardhan.sawal.core.designsystem.StatusChipKind
import com.devvardhan.sawal.core.designsystem.UiStateContent
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.feature.auth.InlineErrorCard

@Composable
fun FacultyHomeScreen(
    profile: UserProfile,
    onSubjectsClick: () -> Unit,
    onQuizzesClick: () -> Unit,
    onOpenQuizResults: (String) -> Unit,
    onEditQuiz: (subjectId: String, quizId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FacultyHomeViewModel = hiltViewModel(),
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val firstName = profile.name.orEmpty().trim().substringBefore(" ")
        .ifBlank { stringResource(R.string.role_label_faculty) }

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(R.string.student_home_greeting_format, firstName),
                subtitle = profile.department?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.role_label_faculty),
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
                UiStateContent(
                    state = state.contentState,
                    onRetry = viewModel::refresh,
                    emptyTitle = stringResource(R.string.quizzes_tab_empty_title),
                    emptyMessage = stringResource(R.string.quizzes_tab_empty_message),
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
                    item(key = "stats") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
                        ) {
                            StatTile(
                                value = model.subjectCount.toString(),
                                label = stringResource(R.string.faculty_home_subjects_stat),
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                value = model.quizCount.toString(),
                                label = stringResource(R.string.faculty_home_quizzes_stat),
                                modifier = Modifier.weight(1f),
                            )
                            StatTile(
                                value = model.liveNowCount.toString(),
                                label = stringResource(R.string.faculty_home_live_stat),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    item(key = "quick_subjects") {
                        SecondaryButton(
                            text = stringResource(R.string.faculty_home_open_subjects),
                            onClick = onSubjectsClick,
                        )
                    }

                    item(key = "recent_header") {
                        SectionHeader(
                            title = stringResource(R.string.faculty_home_recent_quizzes),
                            actionLabel = stringResource(R.string.tab_quizzes),
                            onAction = onQuizzesClick,
                        )
                    }

                    if (model.recentQuizzes.isEmpty()) {
                        item(key = "no_quizzes") {
                            EmptyState(
                                title = stringResource(R.string.quizzes_tab_empty_title),
                                message = stringResource(R.string.quizzes_tab_empty_message),
                            )
                        }
                    } else {
                        items(items = model.recentQuizzes, key = { it.first.id }) { (quiz, subjectName) ->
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
                                        if (!subjectName.isNullOrBlank()) {
                                            Text(
                                                text = subjectName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    StatusChip(
                                        kind = when (quiz.status) {
                                            QuizStatus.DRAFT -> StatusChipKind.DRAFT
                                            QuizStatus.PUBLISHED -> if (quiz.kind == QuizKind.LIVE) {
                                                StatusChipKind.INFO
                                            } else {
                                                StatusChipKind.SUCCESS
                                            }
                                            QuizStatus.ARCHIVED -> StatusChipKind.ARCHIVED
                                        },
                                        label = stringResource(
                                            if (quiz.kind == QuizKind.LIVE) R.string.quiz_kind_live else R.string.quiz_kind_open,
                                        ),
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
}
