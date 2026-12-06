package com.devvardhan.sawal.feature.quiz

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.ui.EmptyState
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttemptReviewScreen(
    state: UiState<AttemptReviewUiModel>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleShowAll: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = (state as? UiState.Content)?.data

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(text = stringResource(R.string.review_screen_title))
                        if (content != null) {
                            Text(
                                text = content.attempt.quizTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.review_show_all_toggle),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Switch(
                        checked = model.showAll,
                        onCheckedChange = onToggleShowAll,
                    )
                }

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
                        items(items = visible, key = { it.questionId }) { question ->
                            ReviewQuestionCard(question = question)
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
private fun ReviewQuestionCard(question: ReviewQuestion) {
    val isSkipped = question.selectedOptionIds.isEmpty()
    val statusLabel = stringResource(
        when {
            question.isCorrect -> R.string.review_status_correct
            isSkipped -> R.string.review_status_skipped
            else -> R.string.review_status_wrong
        },
    )
    val badgeColor = when {
        question.isCorrect -> MaterialTheme.colorScheme.primaryContainer
        isSkipped -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeTextColor = when {
        question.isCorrect -> MaterialTheme.colorScheme.onPrimaryContainer
        isSkipped -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = badgeColor,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                if (question.removed) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.badge_question_removed),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (question.imagePath != null) {
                QuestionImageView(
                    image = ImageSelection.Remote(question.imagePath),
                    contentDescription = stringResource(R.string.cd_question_image_preview),
                    maxHeight = 160.dp,
                )
            }

            if (!question.body.isNullOrBlank()) {
                Text(
                    text = question.body,
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            question.options.forEachIndexed { idx, opt ->
                val isCorrectOpt = opt.id in question.correctOptionIds
                val isStudentChoice = opt.id in question.selectedOptionIds

                val containerColor = when {
                    isCorrectOpt -> MaterialTheme.colorScheme.primaryContainer
                    isStudentChoice -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surface
                }
                val borderColor = when {
                    isCorrectOpt -> MaterialTheme.colorScheme.primary
                    isStudentChoice -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.outlineVariant
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = containerColor,
                    border = BorderStroke(if (isCorrectOpt || isStudentChoice) 2.dp else 1.dp, borderColor),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val letter = ('A' + idx).toString()
                            Text(
                                text = "$letter. ${
                                    opt.body?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.option_image_only_fallback, letter)
                                }",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (isCorrectOpt) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = stringResource(R.string.badge_correct_answer),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            } else if (isStudentChoice) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.badge_your_answer),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        if (isStudentChoice) {
                            Text(
                                text = stringResource(R.string.badge_your_answer),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCorrectOpt) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                },
                            )
                        }
                        if (opt.imagePath != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            QuestionImageView(
                                image = ImageSelection.Remote(opt.imagePath),
                                contentDescription = stringResource(R.string.cd_option_image_preview, idx + 1),
                                maxHeight = 110.dp,
                            )
                        }
                    }
                }
            }

            if (!question.explanation.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${stringResource(R.string.label_explanation_heading)}: ${question.explanation}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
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
