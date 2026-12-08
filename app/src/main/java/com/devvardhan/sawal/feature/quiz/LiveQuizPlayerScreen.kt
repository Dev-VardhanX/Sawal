package com.devvardhan.sawal.feature.quiz

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
import com.devvardhan.sawal.core.designsystem.TertiaryButton
import com.devvardhan.sawal.core.designsystem.UiStateContent
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.domain.model.AttemptOption
import com.devvardhan.sawal.domain.model.AttemptQuestion
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.feature.auth.InlineErrorCard
import com.devvardhan.sawal.feature.questions.ImageSelection
import com.devvardhan.sawal.feature.questions.QuestionImageView
import kotlinx.coroutines.delay

object LiveWindowSecurityPolicy {
    const val REQUIRED_LIVE_WINDOW_FLAGS: Int =
        WindowManager.LayoutParams.FLAG_SECURE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON

    fun applyLivePlayerWindowSecurity(window: Window, enabled: Boolean) {
        if (enabled) {
            window.addFlags(REQUIRED_LIVE_WINDOW_FLAGS)
        } else {
            window.clearFlags(REQUIRED_LIVE_WINDOW_FLAGS)
        }
    }
}

@Composable
fun LiveQuizPlayerRouteScreen(
    quizId: String,
    onNavigateToResult: (LiveQuizPlayerEvent.NavigateToResult) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LiveQuizPlayerViewModel = hiltViewModel(),
) {
    LaunchedEffect(quizId) {
        viewModel.configure(quizId)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is LiveQuizPlayerEvent.NavigateToResult -> onNavigateToResult(event)
            }
        }
    }

    LaunchedEffect(viewModel) {
        while (true) {
            delay(250L)
            viewModel.onClockTick()
        }
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()
    val view = LocalView.current
    val activity = view.context.findActivity()
    val latestState by rememberUpdatedState(state)

    // Immersive full screen + FLAG_SECURE + keep screen on while live player is shown.
    DisposableEffect(view, activity) {
        val window = activity?.window
        val insetsController = if (window != null) {
            WindowCompat.getInsetsController(window, view)
        } else {
            null
        }
        if (window != null) {
            LiveWindowSecurityPolicy.applyLivePlayerWindowSecurity(window, enabled = true)
            insetsController?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                LiveWindowSecurityPolicy.applyLivePlayerWindowSecurity(window, enabled = false)
                insetsController?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Window focus loss listener (ignoring app dialogs and soft keyboard).
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (!hasFocus && !latestState.showLeaveDialog) {
                val imeVisible = ViewCompat.getRootWindowInsets(view)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == true
                if (!imeVisible) {
                    viewModel.onFocusLost(
                        isChangingConfigurations = activity?.isChangingConfigurations == true,
                    )
                }
            }
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose {
            view.viewTreeObserver.removeOnWindowFocusChangeListener(listener)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.onFocusLost(
            isChangingConfigurations = activity?.isChangingConfigurations == true,
        )
    }

    LaunchedEffect(activity?.isInMultiWindowMode) {
        if (activity?.isInMultiWindowMode == true) {
            viewModel.onFocusLost()
        }
    }

    BackHandler(enabled = true) {
        viewModel.onRequestLeave()
    }

    LiveQuizPlayerScreen(
        state = state,
        onRetryStart = viewModel::retryStart,
        onRetryAction = {
            if (state.isSubmitting || state.timeIsUpBanner) {
                viewModel.onRetrySubmit()
            } else {
                viewModel.onNextOrSkip()
            }
        },
        onSelectOption = viewModel::onSelectOption,
        onNextOrSkip = viewModel::onNextOrSkip,
        onSubmit = viewModel::onSubmit,
        onDismissWarning = viewModel::onDismissWarning,
        onRequestLeave = viewModel::onRequestLeave,
        onDismissLeaveDialog = viewModel::onDismissLeaveDialog,
        onConfirmLeaveAndForfeit = viewModel::onConfirmLeaveAndForfeit,
        modifier = modifier,
    )
}

@Composable
fun LiveQuizPlayerScreen(
    state: LiveQuizPlayerScreenState,
    onRetryStart: () -> Unit,
    onRetryAction: () -> Unit,
    onSelectOption: (String) -> Unit,
    onNextOrSkip: () -> Unit,
    onSubmit: () -> Unit,
    onDismissWarning: () -> Unit,
    onRequestLeave: () -> Unit = {},
    onDismissLeaveDialog: () -> Unit,
    onConfirmLeaveAndForfeit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentModel = (state.contentState as? UiState.Content)?.data
    val busy = state.isAdvancing || state.isSubmitting
    val primaryRemainingMs = contentModel?.questionRemainingMs ?: contentModel?.totalRemainingMs
    val timerText = primaryRemainingMs?.let { CountdownFormatter.formatCountdownMillis(it) }
    val timerUrgent = primaryRemainingMs != null && primaryRemainingMs <= 10_000L

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            QuizPlayerTopBar(
                onLeaveClick = onRequestLeave,
                leaveEnabled = !state.isSubmitting,
                currentIndex = contentModel?.currentIndex,
                totalQuestions = contentModel?.questions?.size,
                timerText = timerText,
                timerUrgent = timerUrgent,
            )
        },
        bottomBar = {
            if (contentModel != null && contentModel.questions.isNotEmpty()) {
                val primaryText = if (contentModel.isLastQuestion) {
                    stringResource(R.string.action_finish_quiz)
                } else {
                    stringResource(R.string.action_next_question)
                }
                QuizPlayerBottomBar(
                    currentIndex = contentModel.currentIndex,
                    totalQuestions = contentModel.questions.size,
                    showSkip = !contentModel.isLastQuestion,
                    skipEnabled = !busy,
                    onSkip = onNextOrSkip,
                    primaryText = primaryText,
                    primaryEnabled = !busy,
                    primaryShowArrow = true,
                    onPrimary = if (contentModel.isLastQuestion) onSubmit else onNextOrSkip,
                )
            }
        },
    ) { innerPadding ->
        val neo = SawalTheme.neo
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isReconnecting) {
                SawalCard(
                    containerColor = neo.amber,
                    border = BorderStroke(neo.borderWidth, neo.border),
                    contentPadding = PaddingValues(horizontal = SawalSpacing.lg, vertical = SawalSpacing.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SawalSpacing.screenMargin, vertical = SawalSpacing.xs),
                ) {
                    Text(
                        text = stringResource(R.string.live_player_reconnecting),
                        style = MaterialTheme.typography.labelMedium,
                        color = neo.onAmber,
                    )
                }
            }

            if (state.timeIsUpBanner) {
                SawalCard(
                    containerColor = neo.coralSurface,
                    border = BorderStroke(neo.borderWidth, neo.border),
                    contentPadding = PaddingValues(horizontal = SawalSpacing.lg, vertical = SawalSpacing.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SawalSpacing.screenMargin, vertical = SawalSpacing.xs),
                ) {
                    Text(
                        text = stringResource(R.string.live_player_time_is_up),
                        style = MaterialTheme.typography.labelMedium,
                        color = neo.onCoralSurface,
                    )
                }
            }

            val warnViol = state.warningBannerViolations
            val warnMax = state.warningBannerMax
            if (warnViol != null && warnMax != null) {
                SawalCard(
                    containerColor = neo.coralSurface,
                    border = BorderStroke(neo.borderWidth, neo.border),
                    contentPadding = PaddingValues(horizontal = SawalSpacing.lg, vertical = SawalSpacing.xs),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SawalSpacing.screenMargin, vertical = SawalSpacing.xs),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.live_player_warning_format, warnViol, warnMax),
                            style = MaterialTheme.typography.labelMedium,
                            color = neo.onCoralSurface,
                            modifier = Modifier.weight(1f),
                        )
                        TertiaryButton(
                            text = stringResource(R.string.action_confirm),
                            onClick = onDismissWarning,
                        )
                    }
                }
            }

            UiStateContent(
                state = state.contentState,
                onRetry = onRetryStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusChip(
                                kind = StatusChipKind.LIVE_NOW,
                                label = stringResource(R.string.label_live_badge),
                            )
                            StatusChip(
                                kind = if (model.violations > 0) StatusChipKind.WARNING else StatusChipKind.DRAFT,
                                label = stringResource(
                                    R.string.live_player_violations_format,
                                    model.violations,
                                    model.maxViolations,
                                ),
                            )
                        }

                        if (model.questionRemainingMs != null && model.totalRemainingMs != null) {
                            Text(
                                text = stringResource(
                                    R.string.live_player_total_timer_format,
                                    CountdownFormatter.formatCountdownMillis(model.totalRemainingMs),
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (state.actionError != null) {
                            InlineErrorCard(
                                message = state.actionError.asString(),
                                isNoInternet = state.actionNoInternet,
                                onRetry = onRetryAction,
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

                        Text(
                            text = stringResource(R.string.live_player_auto_save_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        question.options.forEachIndexed { idx, opt ->
                            LivePlayerOptionCard(
                                index = idx,
                                option = opt,
                                selected = model.selectedOptionId == opt.id,
                                enabled = !busy,
                                onClick = { onSelectOption(opt.id) },
                            )
                        }

                        Spacer(modifier = Modifier.height(SawalSpacing.sm))
                    }
                }
            }
        }
    }

    if (state.showLeaveDialog) {
        ConfirmDialog(
            title = stringResource(R.string.dialog_leave_live_title),
            message = stringResource(R.string.dialog_leave_live_message),
            confirmLabel = stringResource(R.string.action_leave),
            cancelLabel = stringResource(R.string.action_stay),
            onConfirm = onConfirmLeaveAndForfeit,
            onDismiss = onDismissLeaveDialog,
            isDestructive = true,
            confirmEnabled = !state.isSubmitting,
        )
    }
}

@Composable
private fun LivePlayerOptionCard(
    index: Int,
    option: AttemptOption,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val neo = SawalTheme.neo
    val letter = ('A' + index).toString()
    val displayText = option.body?.takeIf { it.isNotBlank() }
    val textColor = if (selected) neo.onLime else MaterialTheme.colorScheme.onSurface
    OptionCard(
        letter = letter,
        text = displayText,
        state = if (selected) OptionCardState.SELECTED else OptionCardState.NEUTRAL,
        onClick = onClick,
        enabled = enabled,
        textContent = displayText?.let { body ->
            {
                FormattedQuestionText(
                    text = body,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    textColor = textColor,
                )
            }
        },
        imageContent = if (option.imagePath != null) {
            {
                QuestionImageView(
                    image = ImageSelection.Remote(option.imagePath),
                    contentDescription = stringResource(R.string.cd_option_image_preview),
                    maxHeight = 140.dp,
                )
            }
        } else {
            null
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Preview(showBackground = true)
@Composable
private fun LiveQuizPlayerPreview() {
    SawalTheme {
        LiveQuizPlayerScreen(
            state = LiveQuizPlayerScreenState(
                contentState = UiState.Content(
                    LiveQuizPlayerUiModel(
                        attemptId = "att-1",
                        quizId = "qz-1",
                        questions = listOf(
                            AttemptQuestion(
                                questionId = "q-1",
                                position = 0,
                                body = "Which scheduling algorithm has zero starvation when priorities age?",
                                imagePath = null,
                                type = QuestionType.SINGLE,
                                selectedOptionIds = emptyList(),
                                options = listOf(
                                    AttemptOption("o-1", "Priority with aging", null),
                                    AttemptOption("o-2", "LIFO", null),
                                ),
                                timeLimitSec = 20,
                            ),
                        ),
                        currentIndex = 0,
                        selectedOptionId = "o-1",
                        violations = 1,
                        maxViolations = 3,
                        totalRemainingMs = 340_000L,
                        questionRemainingMs = 18_000L,
                    ),
                ),
            ),
            onRetryStart = {},
            onRetryAction = {},
            onSelectOption = {},
            onNextOrSkip = {},
            onSubmit = {},
            onDismissWarning = {},
            onDismissLeaveDialog = {},
            onConfirmLeaveAndForfeit = {},
        )
    }
}
