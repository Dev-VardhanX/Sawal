package com.devvardhan.sawal.feature.quiz

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.domain.model.AttemptOption
import com.devvardhan.sawal.domain.model.AttemptQuestion
import com.devvardhan.sawal.domain.model.CheckAnswerResult
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.feature.auth.InlineErrorCard
import com.devvardhan.sawal.feature.questions.ImageSelection
import com.devvardhan.sawal.feature.questions.QuestionImageView

@Composable
fun OpenQuizPlayerRouteScreen(
    quizId: String,
    onBack: () -> Unit,
    onNavigateToResult: (quizId: String, attemptId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OpenQuizPlayerViewModel = hiltViewModel(),
) {
    LaunchedEffect(quizId) {
        viewModel.configure(quizId)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is OpenQuizPlayerEvent.NavigateToResult -> onNavigateToResult(event.quizId, event.attemptId)
                OpenQuizPlayerEvent.NavigateBack -> onBack()
            }
        }
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()

    BackHandler(enabled = state.contentState is UiState.Content && !state.isSubmitting) {
        viewModel.onRequestLeave()
    }

    OpenQuizPlayerScreen(
        state = state,
        onBackClick = {
            if (state.contentState is UiState.Content) {
                viewModel.onRequestLeave()
            } else {
                onBack()
            }
        },
        onRetryStart = viewModel::retryStart,
        onSelectOption = viewModel::onSelectOption,
        onCheckAnswer = viewModel::onCheckAnswer,
        onNextOrSkip = viewModel::onNextOrSkip,
        onFinish = viewModel::onFinish,
        onDismissLeaveDialog = viewModel::onDismissLeaveDialog,
        onConfirmLeave = viewModel::onConfirmLeave,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenQuizPlayerScreen(
    state: OpenQuizPlayerScreenState,
    onBackClick: () -> Unit,
    onRetryStart: () -> Unit,
    onSelectOption: (String) -> Unit,
    onCheckAnswer: () -> Unit,
    onNextOrSkip: () -> Unit,
    onFinish: () -> Unit,
    onDismissLeaveDialog: () -> Unit,
    onConfirmLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = (state.contentState as? UiState.Content)?.data

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (content != null) {
                            stringResource(
                                R.string.player_progress_format,
                                content.currentIndex + 1,
                                content.questions.size,
                            )
                        } else {
                            stringResource(R.string.label_quiz_kind_open)
                        },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick, enabled = !state.isSubmitting) {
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
            if (content != null && content.questions.isNotEmpty()) {
                LinearProgressIndicator(
                    progress = { (content.currentIndex + 1).toFloat() / content.questions.size.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.isCheckingOrSaving || state.isSubmitting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            UiStateContent(
                state = state.contentState,
                onRetry = onRetryStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { model ->
                val question = model.currentQuestion ?: return@UiStateContent
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.actionError != null) {
                        InlineErrorCard(
                            message = state.actionError.asString(),
                            isNoInternet = state.actionNoInternet,
                            onRetry = if (model.isCurrentLocked) onFinish else onCheckAnswer,
                        )
                    }

                    if (question.imagePath != null) {
                        QuestionImageView(
                            image = ImageSelection.Remote(question.imagePath),
                            contentDescription = stringResource(R.string.cd_question_image_preview),
                            maxHeight = 200.dp,
                        )
                    }

                    if (!question.body.isNullOrBlank()) {
                        Text(
                            text = question.body,
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    question.options.forEachIndexed { idx, opt ->
                        PlayerOptionCard(
                            index = idx,
                            option = opt,
                            selected = model.selectedOptionId == opt.id,
                            locked = model.isCurrentLocked,
                            feedback = model.checkFeedback,
                            enabled = !model.isCurrentLocked && !state.isCheckingOrSaving && !state.isSubmitting,
                            onClick = { onSelectOption(opt.id) },
                        )
                    }

                    if (model.isCurrentLocked) {
                        FeedbackCard(feedback = model.checkFeedback)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val busy = state.isCheckingOrSaving || state.isSubmitting
                    if (!model.isCurrentLocked) {
                        if (model.showCheckPrimaryButton) {
                            Button(
                                onClick = onCheckAnswer,
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(text = stringResource(R.string.action_check_answer))
                            }
                        } else if (model.showSkipButton) {
                            OutlinedButton(
                                onClick = onNextOrSkip,
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(text = stringResource(R.string.action_skip_question))
                            }
                        } else if (model.showFinishButtonWhenUnchecked) {
                            OutlinedButton(
                                onClick = onFinish,
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(text = stringResource(R.string.action_finish_quiz))
                            }
                        }
                    } else if (!model.isLastQuestion) {
                        Button(
                            onClick = onNextOrSkip,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(text = stringResource(R.string.action_next_question))
                        }
                    } else {
                        Button(
                            onClick = onFinish,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(text = stringResource(R.string.action_finish_quiz))
                        }
                    }
                }
            }
        }
    }

    if (state.showLeaveDialog) {
        AlertDialog(
            onDismissRequest = onDismissLeaveDialog,
            title = { Text(stringResource(R.string.dialog_leave_quiz_title)) },
            text = { Text(stringResource(R.string.dialog_leave_quiz_message)) },
            confirmButton = {
                Button(onClick = onConfirmLeave) {
                    Text(stringResource(R.string.action_leave))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissLeaveDialog) {
                    Text(stringResource(R.string.action_stay))
                }
            },
        )
    }
}

@Composable
private fun PlayerOptionCard(
    index: Int,
    option: AttemptOption,
    selected: Boolean,
    locked: Boolean,
    feedback: CheckAnswerResult?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val isCorrectOpt = feedback != null && option.id in feedback.correctOptionIds
    val isWrongChosen = feedback != null && selected && !feedback.isCorrect

    val containerColor = when {
        locked && isCorrectOpt -> MaterialTheme.colorScheme.primaryContainer
        locked && isWrongChosen -> MaterialTheme.colorScheme.errorContainer
        selected -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = when {
        locked && isCorrectOpt -> MaterialTheme.colorScheme.primary
        locked && isWrongChosen -> MaterialTheme.colorScheme.error
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            disabledContainerColor = containerColor,
        ),
        border = BorderStroke(if (selected || (locked && isCorrectOpt)) 2.dp else 1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RadioButton(
                    selected = selected,
                    onClick = if (enabled) onClick else null,
                    enabled = enabled,
                )
                val letter = ('A' + index).toString()
                Text(
                    text = option.body?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.option_image_only_fallback, letter),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
            }
            if (option.imagePath != null) {
                Spacer(modifier = Modifier.height(8.dp))
                QuestionImageView(
                    image = ImageSelection.Remote(option.imagePath),
                    contentDescription = stringResource(R.string.cd_option_image_preview, index + 1),
                    maxHeight = 140.dp,
                )
            }
        }
    }
}

@Composable
private fun FeedbackCard(feedback: CheckAnswerResult?) {
    val containerColor = when {
        feedback == null -> MaterialTheme.colorScheme.surfaceVariant
        feedback.isCorrect -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val textColor = when {
        feedback == null -> MaterialTheme.colorScheme.onSurfaceVariant
        feedback.isCorrect -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(
                    when {
                        feedback == null -> R.string.feedback_saved_answered
                        feedback.isCorrect -> R.string.feedback_correct
                        else -> R.string.feedback_wrong
                    },
                ),
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
            )
            val explanation = feedback?.explanation?.takeIf { it.isNotBlank() }
            if (explanation != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${stringResource(R.string.label_explanation_heading)}: $explanation",
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenQuizPlayerPreview() {
    SawalTheme {
        OpenQuizPlayerScreen(
            state = OpenQuizPlayerScreenState(
                contentState = UiState.Content(
                    OpenQuizPlayerUiModel(
                        attemptId = "att-1",
                        quizId = "qz-1",
                        questions = listOf(
                            AttemptQuestion(
                                questionId = "q-1",
                                position = 0,
                                body = "What is the time complexity of binary search?",
                                imagePath = null,
                                type = QuestionType.SINGLE,
                                selectedOptionIds = emptyList(),
                                options = listOf(
                                    AttemptOption("o-1", "O(log n)", null),
                                    AttemptOption("o-2", "O(n)", null),
                                ),
                            ),
                        ),
                        currentIndex = 0,
                        selectedOptionId = "o-1",
                        isCurrentLocked = true,
                        checkFeedback = CheckAnswerResult(
                            questionId = "q-1",
                            selectedOptionId = "o-1",
                            isCorrect = true,
                            correctOptionIds = listOf("o-1"),
                            explanation = "Binary search halves the search space each step.",
                        ),
                    ),
                ),
            ),
            onBackClick = {},
            onRetryStart = {},
            onSelectOption = {},
            onCheckAnswer = {},
            onNextOrSkip = {},
            onFinish = {},
            onDismissLeaveDialog = {},
            onConfirmLeave = {},
        )
    }
}
