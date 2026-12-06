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
import androidx.compose.material3.OutlinedButton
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
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.feature.auth.InlineErrorCard
import kotlinx.coroutines.delay

@Composable
fun StudentQuizDetailRouteScreen(
    quizId: String,
    onBack: () -> Unit,
    onStartOrResumeOpen: (String) -> Unit,
    onJoinLiveLobby: (String) -> Unit,
    onResumeLivePlayer: (String) -> Unit,
    onOpenLeaderboard: (String) -> Unit,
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

    LaunchedEffect(viewModel) {
        while (true) {
            delay(1_000L)
            viewModel.onClockTick()
        }
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()

    StudentQuizDetailScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::refresh,
        onStartOrResumeOpen = { onStartOrResumeOpen(quizId) },
        onJoinLiveLobby = { onJoinLiveLobby(quizId) },
        onResumeLivePlayer = { onResumeLivePlayer(quizId) },
        onOpenLeaderboard = { onOpenLeaderboard(quizId) },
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
    onStartOrResumeOpen: () -> Unit,
    onJoinLiveLobby: () -> Unit,
    onResumeLivePlayer: () -> Unit,
    onOpenLeaderboard: () -> Unit,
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
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.actionError != null) {
                        item(key = "error") {
                            InlineErrorCard(
                                message = state.actionError.asString(),
                                isNoInternet = state.actionNoInternet,
                                onRetry = onRetry,
                            )
                        }
                    }

                    item(key = "header") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = MaterialTheme.shapes.small,
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (quiz.kind == QuizKind.LIVE) {
                                                R.string.label_quiz_kind_live
                                            } else {
                                                R.string.label_quiz_kind_open
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                if (quiz.kind == QuizKind.LIVE) {
                                    LiveStatusChip(displayState = model.displayState)
                                }
                            }
                            Text(
                                text = quiz.title,
                                style = MaterialTheme.typography.headlineSmall,
                            )
                        }
                    }

                    item(key = "info-card") {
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
                                if (quiz.kind == QuizKind.OPEN) {
                                    QuizInfoRow(
                                        label = stringResource(R.string.label_attempts_used),
                                        value = formatAttemptsUsedVsAllowed(
                                            used = model.attemptsUsed,
                                            maxAttempts = quiz.maxAttempts,
                                        ),
                                    )
                                } else {
                                    model.startsAtMillis?.let { startMs ->
                                        model.endsAtMillis?.let { endMs ->
                                            QuizInfoRow(
                                                label = stringResource(R.string.label_live_window),
                                                value = "${CountdownFormatter.formatLocalDateTime(startMs)} – ${
                                                    CountdownFormatter.formatLocalTime(endMs)
                                                }",
                                            )
                                        }
                                    }
                                    quiz.totalTimeSec?.let { totalSec ->
                                        QuizInfoRow(
                                            label = stringResource(R.string.label_total_time),
                                            value = stringResource(R.string.duration_minutes_format, totalSec / 60),
                                        )
                                    }
                                    quiz.defaultTimePerQuestionSec?.let { qSec ->
                                        QuizInfoRow(
                                            label = stringResource(R.string.label_per_question_time),
                                            value = stringResource(R.string.duration_seconds_format, qSec),
                                        )
                                    }
                                    quiz.maxViolations?.let { maxV ->
                                        QuizInfoRow(
                                            label = stringResource(R.string.label_violations_allowed),
                                            value = maxV.toString(),
                                        )
                                    }
                                    QuizInfoRow(
                                        label = stringResource(R.string.label_ranking_grace),
                                        value = stringResource(R.string.duration_minutes_format, quiz.graceMinutes),
                                    )
                                }
                                QuizInfoRow(
                                    label = stringResource(R.string.label_question_order),
                                    value = formatShuffleSummary(
                                        shuffleQuestions = quiz.shuffleQuestions,
                                        shuffleOptions = quiz.shuffleOptions,
                                    ),
                                )
                            }
                        }
                    }

                    item(key = "actions") {
                        if (quiz.kind == QuizKind.OPEN) {
                            OpenQuizDetailActions(
                                model = model,
                                onStartOrResumeOpen = onStartOrResumeOpen,
                            )
                        } else {
                            LiveQuizDetailActions(
                                model = model,
                                onJoinLiveLobby = onJoinLiveLobby,
                                onResumeLivePlayer = onResumeLivePlayer,
                                onPracticeReplay = onStartOrResumeOpen,
                                onOpenLeaderboard = onOpenLeaderboard,
                            )
                        }
                    }

                    if (model.pastAttempts.isNotEmpty()) {
                        item(key = "past-hdr") {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.section_past_attempts),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        items(items = model.pastAttempts, key = { it.id }) { attempt ->
                            PastAttemptCompactRow(
                                item = attempt,
                                answersUnlocked = model.answersUnlocked,
                                onClick = {
                                    if (attempt.canReview && model.answersUnlocked) {
                                        onOpenReview(attempt.id)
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

@Composable
private fun OpenQuizDetailActions(
    model: StudentQuizDetailUiModel,
    onStartOrResumeOpen: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (model.noAttemptsLeft) {
            DetailNoticeBanner(
                text = stringResource(R.string.error_no_attempts_left),
                isError = true,
            )
        }
        Button(
            onClick = onStartOrResumeOpen,
            enabled = !model.noAttemptsLeft,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(
                    if (model.hasInProgress) R.string.action_resume_quiz else R.string.action_start_quiz,
                ),
            )
        }
    }
}

@Composable
private fun LiveQuizDetailActions(
    model: StudentQuizDetailUiModel,
    onJoinLiveLobby: () -> Unit,
    onResumeLivePlayer: () -> Unit,
    onPracticeReplay: () -> Unit,
    onOpenLeaderboard: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (model.displayState) {
            QuizDisplayState.UPCOMING -> {
                model.countdownToStartMs?.let { rem ->
                    DetailNoticeBanner(
                        text = stringResource(
                            R.string.countdown_starts_in_format,
                            CountdownFormatter.formatCountdownMillis(rem),
                        ),
                        isError = false,
                    )
                }
            }
            QuizDisplayState.LIVE_NOW -> {
                model.countdownToEndMs?.let { rem ->
                    DetailNoticeBanner(
                        text = stringResource(
                            R.string.countdown_ends_in_format,
                            CountdownFormatter.formatCountdownMillis(rem),
                        ),
                        isError = false,
                    )
                }
                when {
                    model.hasInProgressLiveAttempt -> {
                        Button(
                            onClick = onResumeLivePlayer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.action_resume_live_quiz))
                        }
                    }
                    model.hasCompletedLiveAttempt -> {
                        DetailNoticeBanner(
                            text = stringResource(R.string.live_detail_already_completed),
                            isError = false,
                        )
                        model.countdownToUnlockMs?.let { rem ->
                            Text(
                                text = stringResource(
                                    R.string.countdown_unlocks_in_format,
                                    CountdownFormatter.formatCountdownMillis(rem),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    else -> {
                        val graceText = if (model.withinRankingGrace) {
                            stringResource(R.string.grace_join_within_format, model.remainingGraceMinutes)
                        } else {
                            stringResource(R.string.grace_join_unranked)
                        }
                        DetailNoticeBanner(
                            text = graceText,
                            isError = !model.withinRankingGrace,
                        )
                        Button(
                            onClick = onJoinLiveLobby,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.action_join_live_quiz))
                        }
                    }
                }
            }
            QuizDisplayState.ENDED -> {
                if (!model.answersUnlocked) {
                    model.countdownToUnlockMs?.let { rem ->
                        DetailNoticeBanner(
                            text = stringResource(
                                R.string.countdown_unlocks_in_format,
                                CountdownFormatter.formatCountdownMillis(rem),
                            ),
                            isError = false,
                        )
                    }
                }
                Button(
                    onClick = onPracticeReplay,
                    enabled = model.answersUnlocked,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(
                            if (model.hasInProgressReplay) {
                                R.string.action_resume_quiz
                            } else {
                                R.string.action_practice_replay
                            },
                        ),
                    )
                }
            }
            else -> Unit
        }

        if (model.canShowLeaderboard) {
            OutlinedButton(
                onClick = onOpenLeaderboard,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_view_leaderboard))
            }
        }
    }
}

@Composable
private fun LiveStatusChip(displayState: QuizDisplayState) {
    val labelRes = when (displayState) {
        QuizDisplayState.UPCOMING -> R.string.quiz_status_upcoming
        QuizDisplayState.LIVE_NOW -> R.string.quiz_status_live_now
        QuizDisplayState.ENDED -> R.string.quiz_status_ended
        QuizDisplayState.DRAFT -> R.string.quiz_status_draft
        QuizDisplayState.ARCHIVED -> R.string.quiz_status_archived
        QuizDisplayState.OPEN_PUBLISHED -> R.string.quiz_status_published
    }
    val container = when (displayState) {
        QuizDisplayState.LIVE_NOW -> MaterialTheme.colorScheme.primaryContainer
        QuizDisplayState.UPCOMING -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val content = when (displayState) {
        QuizDisplayState.LIVE_NOW -> MaterialTheme.colorScheme.onPrimaryContainer
        QuizDisplayState.UPCOMING -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = container, shape = MaterialTheme.shapes.small) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun DetailNoticeBanner(
    text: String,
    isError: Boolean,
) {
    Surface(
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun PastAttemptCompactRow(
    item: AttemptHistoryItem,
    answersUnlocked: Boolean,
    onClick: () -> Unit,
) {
    val clickableReview = item.canReview && answersUnlocked
    Card(
        onClick = onClick,
        enabled = clickableReview,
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
                    text = if (answersUnlocked && item.score != null) {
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
            if (clickableReview) {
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
                        displayState = QuizDisplayState.OPEN_PUBLISHED,
                        attemptsUsed = 1,
                        hasInProgress = true,
                        noAttemptsLeft = false,
                        pastAttempts = emptyList(),
                    ),
                ),
            ),
            onBack = {},
            onRetry = {},
            onStartOrResumeOpen = {},
            onJoinLiveLobby = {},
            onResumeLivePlayer = {},
            onOpenLeaderboard = {},
            onOpenReview = {},
        )
    }
}
