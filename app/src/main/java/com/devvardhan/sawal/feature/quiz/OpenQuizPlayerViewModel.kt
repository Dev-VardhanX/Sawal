package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptQuestion
import com.devvardhan.sawal.domain.model.AttemptSession
import com.devvardhan.sawal.domain.model.CheckAnswerResult
import com.devvardhan.sawal.domain.repository.AttemptRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OpenQuizPlayerUiModel(
    val attemptId: String,
    val quizId: String,
    val questions: List<AttemptQuestion>,
    val currentIndex: Int,
    val selectedOptionId: String?,
    val isCurrentLocked: Boolean,
    val checkFeedback: CheckAnswerResult?,
) {
    val currentQuestion: AttemptQuestion?
        get() = questions.getOrNull(currentIndex)

    val isLastQuestion: Boolean
        get() = currentIndex >= questions.lastIndex

    val showCheckPrimaryButton: Boolean
        get() = !isCurrentLocked && selectedOptionId != null

    val showSkipButton: Boolean
        get() = !isCurrentLocked && selectedOptionId == null && !isLastQuestion

    val showFinishButtonWhenUnchecked: Boolean
        get() = !isCurrentLocked && selectedOptionId == null && isLastQuestion
}

data class OpenQuizPlayerScreenState(
    val contentState: UiState<OpenQuizPlayerUiModel> = UiState.Loading,
    val isCheckingOrSaving: Boolean = false,
    val isSubmitting: Boolean = false,
    val showLeaveDialog: Boolean = false,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
)

sealed interface OpenQuizPlayerEvent {
    data class NavigateToResult(val quizId: String, val attemptId: String) : OpenQuizPlayerEvent
    data object NavigateBack : OpenQuizPlayerEvent
}

@HiltViewModel
class OpenQuizPlayerViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val attemptRepository: AttemptRepository,
) : ViewModel() {

    private var started = false
    private val _screenState = MutableStateFlow(OpenQuizPlayerScreenState())
    val screenState: StateFlow<OpenQuizPlayerScreenState> = _screenState.asStateFlow()

    private val _events = Channel<OpenQuizPlayerEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var session: AttemptSession? = null
    private val selectedOptions = mutableMapOf<String, String>()
    private val lockedQuestions = mutableSetOf<String>()
    private val feedbackByQuestion = mutableMapOf<String, CheckAnswerResult>()
    private var currentIndex: Int = 0

    init {
        val restoredQuizId: String? = savedStateHandle[KEY_QUIZ_ID]
        if (restoredQuizId != null) {
            configure(restoredQuizId)
        }
    }

    fun configure(quizId: String) {
        if (started) return
        started = true
        savedStateHandle[KEY_QUIZ_ID] = quizId
        startOrResume(quizId)
    }

    fun retryStart() {
        val quizId: String = savedStateHandle[KEY_QUIZ_ID] ?: return
        startOrResume(quizId)
    }

    private fun startOrResume(quizId: String) {
        viewModelScope.launch {
            _screenState.update {
                it.copy(
                    contentState = UiState.Loading,
                    actionError = null,
                    actionNoInternet = false,
                )
            }
            try {
                val loaded = attemptRepository.start(quizId)
                session = loaded
                savedStateHandle[KEY_ATTEMPT_ID] = loaded.attempt.id

                selectedOptions.clear()
                lockedQuestions.clear()
                feedbackByQuestion.clear()

                loaded.questions.forEach { q ->
                    val savedOpt = q.selectedOptionIds.firstOrNull()
                    if (savedOpt != null) {
                        selectedOptions[q.questionId] = savedOpt
                        lockedQuestions += q.questionId
                    }
                }

                val savedIdx: Int? = savedStateHandle[KEY_CURRENT_INDEX]
                val initialIndex = if (savedIdx != null && savedIdx in loaded.questions.indices) {
                    savedIdx
                } else {
                    loaded.questions.indexOfFirst { it.selectedOptionIds.isEmpty() }
                        .takeIf { it >= 0 }
                        ?: 0
                }
                currentIndex = initialIndex
                savedStateHandle[KEY_CURRENT_INDEX] = currentIndex

                // Restore feedback for current question if already answered prior to process death.
                val currentQ = loaded.questions.getOrNull(currentIndex)
                val restoredOpt = currentQ?.let { selectedOptions[it.questionId] }
                if (currentQ != null && restoredOpt != null && currentQ.questionId !in feedbackByQuestion) {
                    runCatching {
                        attemptRepository.checkAnswer(
                            attemptId = loaded.attempt.id,
                            questionId = currentQ.questionId,
                            optionId = restoredOpt,
                        )
                    }.getOrNull()?.let { result ->
                        feedbackByQuestion[currentQ.questionId] = result
                    }
                }

                publishContent()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val errorState = if (ErrorMapper.isConnectivityError(t)) {
                    UiState.NoInternet
                } else {
                    UiState.Error(ErrorMapper.map(t))
                }
                _screenState.update { it.copy(contentState = errorState) }
            }
        }
    }

    fun onSelectOption(optionId: String) {
        val currentQ = currentQuestionOrNull() ?: return
        val state = _screenState.value
        if (currentQ.questionId in lockedQuestions || state.isCheckingOrSaving || state.isSubmitting) {
            return
        }
        selectedOptions[currentQ.questionId] = optionId
        _screenState.update { it.copy(actionError = null, actionNoInternet = false) }
        publishContent()
    }

    fun onCheckAnswer() {
        val s = session ?: return
        val currentQ = currentQuestionOrNull() ?: return
        val selectedId = selectedOptions[currentQ.questionId] ?: return
        val state = _screenState.value
        if (currentQ.questionId in lockedQuestions || state.isCheckingOrSaving || state.isSubmitting) {
            return
        }

        viewModelScope.launch {
            _screenState.update {
                it.copy(isCheckingOrSaving = true, actionError = null, actionNoInternet = false)
            }
            try {
                val feedback = attemptRepository.checkAnswer(
                    attemptId = s.attempt.id,
                    questionId = currentQ.questionId,
                    optionId = selectedId,
                )
                attemptRepository.saveAnswer(
                    attemptId = s.attempt.id,
                    questionId = currentQ.questionId,
                    selectedOptionIds = listOf(selectedId),
                )
                feedbackByQuestion[currentQ.questionId] = feedback
                lockedQuestions += currentQ.questionId
                _screenState.update { it.copy(isCheckingOrSaving = false) }
                publishContent()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _screenState.update {
                    it.copy(
                        isCheckingOrSaving = false,
                        actionError = ErrorMapper.map(t),
                        actionNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    fun onNextOrSkip() {
        val s = session ?: return
        val currentQ = currentQuestionOrNull() ?: return
        val state = _screenState.value
        if (state.isCheckingOrSaving || state.isSubmitting) return
        // Do not silently drop a selected answer that has not been checked yet.
        if (currentQ.questionId !in lockedQuestions && selectedOptions[currentQ.questionId] != null) return
        if (currentIndex < s.questions.lastIndex) {
            currentIndex += 1
            savedStateHandle[KEY_CURRENT_INDEX] = currentIndex
            _screenState.update { it.copy(actionError = null, actionNoInternet = false) }
            publishContent()
        }
    }

    fun onFinish() {
        val s = session ?: return
        val state = _screenState.value
        if (state.isCheckingOrSaving || state.isSubmitting) return

        viewModelScope.launch {
            _screenState.update {
                it.copy(isSubmitting = true, actionError = null, actionNoInternet = false)
            }
            try {
                val result = attemptRepository.submit(attemptId = s.attempt.id, forfeit = false)
                _screenState.update { it.copy(isSubmitting = false) }
                _events.send(
                    OpenQuizPlayerEvent.NavigateToResult(
                        quizId = result.quizId,
                        attemptId = result.attemptId,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _screenState.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = ErrorMapper.map(t),
                        actionNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    fun onRequestLeave() {
        if (_screenState.value.isSubmitting) return
        _screenState.update { it.copy(showLeaveDialog = true) }
    }

    fun onDismissLeaveDialog() {
        _screenState.update { it.copy(showLeaveDialog = false) }
    }

    fun onConfirmLeave() {
        _screenState.update { it.copy(showLeaveDialog = false) }
        viewModelScope.launch {
            _events.send(OpenQuizPlayerEvent.NavigateBack)
        }
    }

    private fun currentQuestionOrNull(): AttemptQuestion? =
        session?.questions?.getOrNull(currentIndex)

    private fun publishContent() {
        val s = session ?: return
        if (s.questions.isEmpty()) {
            _screenState.update { it.copy(contentState = UiState.Empty) }
            return
        }
        val currentQ = s.questions[currentIndex]
        val model = OpenQuizPlayerUiModel(
            attemptId = s.attempt.id,
            quizId = s.attempt.quizId,
            questions = s.questions,
            currentIndex = currentIndex,
            selectedOptionId = selectedOptions[currentQ.questionId],
            isCurrentLocked = currentQ.questionId in lockedQuestions,
            checkFeedback = feedbackByQuestion[currentQ.questionId],
        )
        _screenState.update { it.copy(contentState = UiState.Content(model)) }
    }

    companion object {
        const val KEY_QUIZ_ID = "quiz_id"
        const val KEY_ATTEMPT_ID = "attempt_id"
        const val KEY_CURRENT_INDEX = "current_index"
    }
}
