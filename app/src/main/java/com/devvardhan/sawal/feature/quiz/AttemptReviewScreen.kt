package com.devvardhan.sawal.feature.quiz

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.EmptyState
import com.devvardhan.sawal.core.designsystem.FormattedQuestionText
import com.devvardhan.sawal.core.designsystem.OptionCard
import com.devvardhan.sawal.core.designsystem.OptionCardState
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalSwitchRow
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.StatusChip
import com.devvardhan.sawal.core.designsystem.StatusChipKind
import com.devvardhan.sawal.core.designsystem.UiStateContent
import com.devvardhan.sawal.core.designsystem.motion.staggeredFadeUp
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.model.AttemptOption
import com.devvardhan.sawal.domain.model.AttemptReviewHeader
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.ReviewQuestion
import com.devvardhan.sawal.feature.questions.ImageSelection
import com.devvardhan.sawal.feature.questions.QuestionImageView

@Composable
fun AttemptReviewRouteScreen(
    attemptId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AttemptReviewViewModel = hiltViewModel(),
) {
    LaunchedEffect(attemptId) {
        viewModel.configure(attemptId)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    AttemptReviewScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::load,
        onToggleShowAll = viewModel::setShowAll,
        modifier = modifier,
    )
}

@Composable
fun AttemptReviewScreen(
    state: UiState<AttemptReviewUiModel>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleShowAll: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = (state as? UiState.Content)?.data

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(R.string.review_screen_title),
                subtitle = content?.attempt?.quizTitle,
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        UiStateContent(
            state = state,
            onRetry = onRetry,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) { model ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
            ) {
                SawalSwitchRow(
                    title = stringResource(R.string.review_show_all_toggle),
                    checked = model.showAll,
                    onCheckedChange = onToggleShowAll,
                    modifier = Modifier.padding(vertical = 8.dp),
                )

                val visible = model.visibleQuestions
                if (visible.isEmpty()) {
                    EmptyState(
                        title = stringResource(R.string.review_mistakes_empty_title),
                        message = stringResource(R.string.review_mistakes_empty_message),
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(items = visible, key = { _, q -> q.questionId }) { idx, question ->
                            ReviewQuestionCard(
                                question = question,
                                modifier = Modifier.staggeredFadeUp(idx),
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewQuestionCard(
    question: ReviewQuestion,
    modifier: Modifier = Modifier,
) {
    val neo = SawalTheme.neo
    val isSkipped = question.selectedOptionIds.isEmpty()
    val statusLabel = stringResource(
        when {
            question.isCorrect -> R.string.review_status_correct
            isSkipped -> R.string.review_status_skipped
            else -> R.string.review_status_wrong
        },
    )
    val chipKind = when {
        question.isCorrect -> StatusChipKind.SUCCESS
        isSkipped -> StatusChipKind.WARNING
        else -> StatusChipKind.ERROR
    }

    SawalCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusChip(kind = chipKind, label = statusLabel)
                if (question.removed) {
                    StatusChip(
                        kind = StatusChipKind.DRAFT,
                        label = stringResource(R.string.badge_question_removed),
                    )
                }
            }

            if (question.imagePath != null) {
                SawalCard(
                    contentPadding = PaddingValues(SawalSpacing.xs),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    QuestionImageView(
                        image = ImageSelection.Remote(question.imagePath),
                        contentDescription = stringResource(R.string.cd_question_image_preview),
                        maxHeight = 160.dp,
                    )
                }
            }

            if (!question.body.isNullOrBlank()) {
                FormattedQuestionText(
                    text = question.body,
                    textStyle = MaterialTheme.typography.titleMedium,
                )
            }

            question.options.forEachIndexed { idx, opt ->
                val isCorrectOpt = opt.id in question.correctOptionIds
                val isStudentChoice = opt.id in question.selectedOptionIds
                val optState = when {
                    isCorrectOpt -> OptionCardState.CORRECT
                    isStudentChoice -> OptionCardState.WRONG
                    else -> OptionCardState.NEUTRAL
                }
                val letter = ('A' + idx).toString()
                val displayText = opt.body?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.option_image_only_fallback, letter)
                val textColor = when (optState) {
                    OptionCardState.CORRECT, OptionCardState.SELECTED -> neo.onLime
                    OptionCardState.WRONG -> neo.onCoralSurface
                    OptionCardState.NEUTRAL -> MaterialTheme.colorScheme.onSurface
                }

                OptionCard(
                    letter = letter,
                    text = displayText,
                    state = optState,
                    onClick = {},
                    enabled = false,
                    badgeLabel = if (isStudentChoice) stringResource(R.string.badge_your_answer) else null,
                    textContent = {
                        FormattedQuestionText(
                            text = displayText,
                            textStyle = MaterialTheme.typography.bodyMedium,
                            textColor = textColor,
                        )
                    },
                    imageContent = if (opt.imagePath != null) {
                        {
                            QuestionImageView(
                                image = ImageSelection.Remote(opt.imagePath),
                                contentDescription = stringResource(R.string.cd_option_image_preview, idx + 1),
                                maxHeight = 110.dp,
                            )
                        }
                    } else {
                        null
                    },
                )
            }

            if (!question.explanation.isNullOrBlank()) {
                SawalCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(neo.borderWidth, neo.border),
                    contentPadding = PaddingValues(SawalSpacing.md),
                    shadowOffset = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${stringResource(R.string.label_explanation_heading)}: ${question.explanation}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AttemptReviewPreview() {
    SawalTheme {
        AttemptReviewScreen(
            state = UiState.Content(
                AttemptReviewUiModel(
                    attempt = AttemptReviewHeader(
                        id = "att-1",
                        quizId = "qz-1",
                        quizTitle = "Databases Basics",
                        subjectName = "DBMS",
                        status = AttemptStatus.SUBMITTED,
                        score = 1,
                        total = 2,
                        timeTakenSec = 40,
                        startedAt = "2026-12-06T00:00:00Z",
                        submittedAt = "2026-12-06T00:00:40Z",
                        isReplay = false,
                    ),
                    orderedQuestions = listOf(
                        ReviewQuestion(
                            questionId = "q-2",
                            position = 1,
                            body = "Primary key allows nulls?",
                            imagePath = null,
                            removed = false,
                            options = listOf(
                                AttemptOption("o-1", "Yes", null),
                                AttemptOption("o-2", "No", null),
                            ),
                            selectedOptionIds = listOf("o-1"),
                            correctOptionIds = listOf("o-2"),
                            explanation = "Primary keys cannot be null.",
                            isCorrect = false,
                        ),
                    ),
                    showAll = false,
                ),
            ),
            onBack = {},
            onRetry = {},
            onToggleShowAll = {},
        )
    }
}
