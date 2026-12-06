package com.devvardhan.sawal.feature.quiz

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.feature.auth.InlineErrorCard

@Composable
fun StudentQuizDetailRouteScreen(
    quizId: String,
    onBack: () -> Unit,
    onStartOrResume: (String) -> Unit,
    onOpenReview: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StudentQuizDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(quizId) {
        viewModel.configure(quizId)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()

    StudentQuizDetailScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::refresh,
        onStartOrResume = { onStartOrResume(quizId) },
        onOpenReview = onOpenReview,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentQuizDetailScreen(
    state: StudentQuizDetailScreenState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStartOrResume: () -> Unit,
    onOpenReview: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.student_quiz_detail_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                        )
                    }
                },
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
                onRetry = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { model ->
                val quiz = model.quiz
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (state.actionError != null) {
                        InlineErrorCard(
                            message = state.actionError.asString(),
                            isNoInternet = state.actionNoInternet,
                            onRetry = onRetry,
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = stringResource(R.string.label_quiz_kind_open),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }

                    Text(
                        text = quiz.title,
                        style = MaterialTheme.typography.headlineSmall,
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            QuizInfoRow(
                                label = stringResource(R.string.label_number_of_questions),
                                value = formatQuestionCount(quiz.questionCount),
                            )
                            QuizInfoRow(
                                label = stringResource(R.string.label_attempts_used),
                                value = formatAttemptsUsedVsAllowed(
                                    used = model.attemptsUsed,
                                    maxAttempts = quiz.maxAttempts,
                                ),
                            )
                            QuizInfoRow(
                                label = stringResource(R.string.label_question_order),
                                value = formatShuffleSummary(
                                    shuffleQuestions = quiz.shuffleQuestions,
                                    shuffleOptions = quiz.shuffleOptions,
                                ),
                            )
                        }
                    }

                    if (model.noAttemptsLeft) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.error_no_attempts_left),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    Button(
                        onClick = onStartOrResume,
                        enabled = !model.noAttemptsLeft,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(
                                if (model.hasInProgress) {
                                    R.string.action_resume_quiz
                                } else {
                                    R.string.action_start_quiz
                                },
                            ),
                        )
                    }

                    if (model.pastAttempts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.section_past_attempts),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(items = model.pastAttempts, key = { it.id }) { attempt ->
                                PastAttemptCompactRow(
                                    item = attempt,
                                    onClick = {
                                        if (attempt.canReview) {
                                            onOpenReview(attempt.id)
                                        }
                                    },
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PastAttemptCompactRow(
    item: AttemptHistoryItem,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        enabled = item.canReview,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (item.score != null) {
                        stringResource(R.string.result_score_format, item.score, item.total)
                    } else {
                        attemptStatusLabel(item.status)
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "${attemptStatusLabel(item.status)} · ${formatShortDate(item.submittedAt ?: item.startedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (item.canReview) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun QuizInfoRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
fun formatQuestionCount(count: Int): String =
    if (count == 1) {
        stringResource(R.string.quiz_question_count_one)
    } else {
        stringResource(R.string.quiz_question_count_format, count)
    }

@Composable
fun formatAttemptsAllowed(maxAttempts: Int?): String =
    when {
        maxAttempts == null -> stringResource(R.string.quiz_attempts_unlimited)
        maxAttempts == 1 -> stringResource(R.string.quiz_attempts_limit_one)
        else -> stringResource(R.string.quiz_attempts_limit_format, maxAttempts)
    }

@Composable
fun formatAttemptsUsedVsAllowed(used: Int, maxAttempts: Int?): String =
    if (maxAttempts == null) {
        stringResource(R.string.attempts_used_unlimited_format, used)
    } else {
        stringResource(R.string.attempts_used_limited_format, used, maxAttempts)
    }

@Composable
fun formatShuffleSummary(
    shuffleQuestions: Boolean,
    shuffleOptions: Boolean,
): String {
    val parts = buildList {
        if (shuffleQuestions) add(stringResource(R.string.quiz_shuffle_questions_on))
        if (shuffleOptions) add(stringResource(R.string.quiz_shuffle_options_on))
    }
    return if (parts.isEmpty()) {
        stringResource(R.string.quiz_shuffle_none)
    } else {
        parts.joinToString(" · ")
    }
}

@Composable
fun attemptStatusLabel(status: AttemptStatus): String =
    stringResource(
        when (status) {
            AttemptStatus.IN_PROGRESS -> R.string.attempt_status_in_progress
            AttemptStatus.SUBMITTED -> R.string.attempt_status_submitted
            AttemptStatus.AUTO_SUBMITTED -> R.string.attempt_status_auto_submitted
            AttemptStatus.FORFEITED -> R.string.attempt_status_forfeited
        },
    )

fun formatShortDate(isoTimestamp: String?): String {
    val clean = isoTimestamp?.trim().orEmpty()
    if (clean.length >= 10) return clean.substring(0, 10)
    return clean
}

@Preview(showBackground = true)
@Composable
private fun StudentQuizDetailPreview() {
    SawalTheme {
        StudentQuizDetailScreen(
            state = StudentQuizDetailScreenState(
                contentState = UiState.Content(
                    StudentQuizDetailUiModel(
                        quiz = QuizSummary(
                            id = "qz-1",
                            title = "Sorting Algorithms Practice",
                            subjectId = "sub-1",
                            unitId = null,
                            kind = QuizKind.OPEN,
                            shuffleQuestions = true,
                            shuffleOptions = true,
                            maxAttempts = 3,
                            status = QuizStatus.PUBLISHED,
                            createdBy = "fac-1",
                            questionCount = 12,
                            updatedAt = "",
                        ),
                        attemptsUsed = 1,
                        hasInProgress = true,
                        noAttemptsLeft = false,
                        pastAttempts = emptyList(),
                    ),
                ),
            ),
            onBack = {},
            onRetry = {},
            onStartOrResume = {},
            onOpenReview = {},
        )
    }
}
