package com.devvardhan.sawal.feature.quiz

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.devvardhan.sawal.core.designsystem.ConfirmDialog
import com.devvardhan.sawal.core.designsystem.FormattedQuestionText
import com.devvardhan.sawal.core.designsystem.OptionCard
import com.devvardhan.sawal.core.designsystem.OptionCardState
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.StatusChip
import com.devvardhan.sawal.core.designsystem.StatusChipKind
import com.devvardhan.sawal.core.designsystem.UiStateContent
import com.devvardhan.sawal.core.designsystem.motion.MotionTokens
import com.devvardhan.sawal.core.ui.UiState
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
    val busy = state.isCheckingOrSaving || state.isSubmitting

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            QuizPlayerTopBar(
                onLeaveClick = onBackClick,
                leaveEnabled = !state.isSubmitting,
                currentIndex = content?.currentIndex,
                totalQuestions = content?.questions?.size,
                timerText = null,
            )
        },
        bottomBar = {
            if (content != null && content.questions.isNotEmpty()) {
                val primaryText: String
                val primaryShowArrow: Boolean
                val onPrimary: () -> Unit
                val showSkip: Boolean

                if (!content.isCurrentLocked) {
                    if (content.showCheckPrimaryButton) {
                        primaryText = stringResource(R.string.action_check_answer)
                        primaryShowArrow = false
                        onPrimary = onCheckAnswer
                        showSkip = !content.isLastQuestion
                    } else if (content.isLastQuestion) {
                        primaryText = stringResource(R.string.action_finish_quiz)
                        primaryShowArrow = true
                        onPrimary = onFinish
                        showSkip = false
                    } else {
                        primaryText = stringResource(R.string.action_next_question)
                        primaryShowArrow = true
                        onPrimary = onNextOrSkip
                        showSkip = true
                    }
                } else if (!content.isLastQuestion) {
                    primaryText = stringResource(R.string.action_next_question)
                    primaryShowArrow = true
                    onPrimary = onNextOrSkip
                    showSkip = false
                } else {
                    primaryText = stringResource(R.string.action_finish_quiz)
                    primaryShowArrow = true
                    onPrimary = onFinish
                    showSkip = false
                }

                QuizPlayerBottomBar(
                    currentIndex = content.currentIndex,
                    totalQuestions = content.questions.size,
                    showSkip = showSkip,
                    skipEnabled = !busy,
                    onSkip = onNextOrSkip,
                    primaryText = primaryText,
                    primaryEnabled = !busy,
                    primaryShowArrow = primaryShowArrow,
                    onPrimary = onPrimary,
                )
            }
        },
    ) { innerPadding ->
        UiStateContent(
            state = state.contentState,
            onRetry = onRetryStart,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) { model ->
            QuestionTransitionContainer(
                targetState = model.currentIndex,
                modifier = Modifier.fillMaxSize(),
            ) {
                val question = model.currentQuestion ?: return@QuestionTransitionContainer
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SawalSpacing.screenMargin),
                    verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
                ) {
                    StatusChip(
                        kind = StatusChipKind.INFO,
                        label = stringResource(R.string.label_quiz_kind_open),
                    )

                    if (state.actionError != null) {
                        InlineErrorCard(
                            message = state.actionError.asString(),
                            isNoInternet = state.actionNoInternet,
                            onRetry = if (model.isCurrentLocked) onFinish else onCheckAnswer,
                        )
                    }

                    if (!question.body.isNullOrBlank()) {
                        FormattedQuestionText(
                            text = question.body,
                            textStyle = MaterialTheme.typography.titleLarge,
                        )
                    }

                    if (question.imagePath != null) {
                        SawalCard(
                            contentPadding = PaddingValues(SawalSpacing.sm),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            QuestionImageView(
                                image = ImageSelection.Remote(question.imagePath),
                                contentDescription = stringResource(R.string.cd_question_image_preview),
                                maxHeight = 200.dp,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(SawalSpacing.xs))

                    question.options.forEachIndexed { idx, opt ->
                        PlayerOptionCard(
                            index = idx,
                            option = opt,
                            selected = model.selectedOptionId == opt.id,
                            locked = model.isCurrentLocked,
                            feedback = model.checkFeedback,
                            enabled = !model.isCurrentLocked && !busy,
                            onClick = { onSelectOption(opt.id) },
                        )
                    }

                    AnimatedVisibility(
                        visible = model.isCurrentLocked,
                        enter = if (SawalTheme.motionPolicy.animationsEnabled) {
                            expandVertically(tween(MotionTokens.DURATION_MEDIUM_MS)) + fadeIn()
                        } else {
                            fadeIn(tween(0))
                        },
                    ) {
                        FeedbackCard(feedback = model.checkFeedback)
                    }

                    Spacer(modifier = Modifier.height(SawalSpacing.sm))
                }
            }
        }
    }

    if (state.showLeaveDialog) {
        ConfirmDialog(
            title = stringResource(R.string.dialog_leave_quiz_title),
            message = stringResource(R.string.dialog_leave_quiz_message),
            confirmLabel = stringResource(R.string.action_leave),
            cancelLabel = stringResource(R.string.action_stay),
            onConfirm = onConfirmLeave,
            onDismiss = onDismissLeaveDialog,
            isDestructive = true,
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
    val neo = SawalTheme.neo
    val isCorrectOpt = feedback != null && option.id in feedback.correctOptionIds
    val isWrongChosen = feedback != null && selected && !feedback.isCorrect
    val optionState = when {
        locked && isCorrectOpt -> OptionCardState.CORRECT
        locked && isWrongChosen -> OptionCardState.WRONG
        selected -> OptionCardState.SELECTED
        else -> OptionCardState.NEUTRAL
    }
    val letter = ('A' + index).toString()
    val displayText = option.body?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.option_image_only_fallback, letter)
    val textColor = when (optionState) {
        OptionCardState.CORRECT, OptionCardState.SELECTED -> neo.onLime
        OptionCardState.WRONG -> neo.onCoralSurface
        OptionCardState.NEUTRAL -> MaterialTheme.colorScheme.onSurface
    }

    OptionCard(
        letter = letter,
        text = displayText,
        state = optionState,
        onClick = onClick,
        enabled = enabled,
        textContent = {
            FormattedQuestionText(
                text = displayText,
                textStyle = MaterialTheme.typography.bodyLarge,
                textColor = textColor,
            )
        },
        imageContent = if (option.imagePath != null) {
            {
                QuestionImageView(
                    image = ImageSelection.Remote(option.imagePath),
                    contentDescription = stringResource(R.string.cd_option_image_preview, index + 1),
                    maxHeight = 140.dp,
                )
            }
        } else {
            null
        },
    )
}

@Composable
private fun FeedbackCard(feedback: CheckAnswerResult?) {
    val neo = SawalTheme.neo
    val containerColor = when {
        feedback == null -> MaterialTheme.colorScheme.surfaceVariant
        feedback.isCorrect -> neo.lime
        else -> neo.coralSurface
    }
    val textColor = when {
        feedback == null -> MaterialTheme.colorScheme.onSurface
        feedback.isCorrect -> neo.onLime
        else -> neo.onCoralSurface
    }

    SawalCard(
        containerColor = containerColor,
        border = BorderStroke(neo.borderWidth, neo.border),
        contentPadding = PaddingValues(SawalSpacing.md),
        modifier = Modifier.fillMaxWidth(),
    ) {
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
                                body = "Which of the following is true regarding dynamic memory allocation in C?\n```c\nint *ptr = (int*)malloc(sizeof(int));\nif (ptr == NULL) {\n    printf(\"Memory not allocated.\\n\");\n}\n```",
                                imagePath = null,
                                type = QuestionType.SINGLE,
                                selectedOptionIds = emptyList(),
                                options = listOf(
                                    AttemptOption("o-1", "It allocates memory on the stack at runtime.", null),
                                    AttemptOption("o-2", "It allocates memory on the heap at runtime.", null),
                                ),
                            ),
                        ),
                        currentIndex = 0,
                        selectedOptionId = "o-2",
                        isCurrentLocked = true,
                        checkFeedback = CheckAnswerResult(
                            questionId = "q-1",
                            selectedOptionId = "o-2",
                            isCorrect = true,
                            correctOptionIds = listOf("o-2"),
                            explanation = "`malloc` allocates from the heap.",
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
