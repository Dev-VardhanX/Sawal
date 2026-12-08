package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.time.TimeSource
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptQuestion
import com.devvardhan.sawal.domain.model.AttemptSession
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.SubmitAttemptResult
import com.devvardhan.sawal.domain.repository.AttemptRepository
import com.devvardhan.sawal.domain.util.QuizRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LiveSubmitReason(val wireValue: String) {
    SUBMITTED("submitted"),
    TIME_UP("time_up"),
    AUTO_VIOLATIONS("auto_violations"),
    FORFEITED("forfeited"),
    ;

    companion object {
        fun fromWire(value: String): LiveSubmitReason =
            entries.firstOrNull { it.wireValue == value } ?: SUBMITTED
    }
}

data class LiveQuizPlayerUiModel(
    val attemptId: String,
    val quizId: String,
    val questions: List<AttemptQuestion>,
    val currentIndex: Int,
    val selectedOptionId: String?,
    val violations: Int,
    val maxViolations: Int,
    val totalRemainingMs: Long?,
    val questionRemainingMs: Long?,
) {
    val currentQuestion: AttemptQuestion?
        get() = questions.getOrNull(currentIndex)

    val isLastQuestion: Boolean
        get() = currentIndex >= questions.lastIndex
}

data class LiveQuizPlayerScreenState(
    val contentState: UiState<LiveQuizPlayerUiModel> = UiState.Loading,
    val isAdvancing: Boolean = false,
    val isSubmitting: Boolean = false,
    val isReconnecting: Boolean = false,
    val showLeaveDialog: Boolean = false,
    val warningBannerViolations: Int? = null,
    val warningBannerMax: Int? = null,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
    val timeIsUpBanner: Boolean = false,
)

sealed interface LiveQuizPlayerEvent {
    data class NavigateToResult(
        val quizId: String,
        val attemptId: String,
        val reason: LiveSubmitReason,
        val score: Int,
        val total: Int,
        val countsForLeaderboard: Boolean,
        val isReplay: Boolean,
    ) : LiveQuizPlayerEvent
}

@HiltViewModel
class LiveQuizPlayerViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val attemptRepository: AttemptRepository,
    private val timeSource: TimeSource,
    private val serverClock: ServerClock,
) : ViewModel() {

    private var configured = false
    private val _screenState = MutableStateFlow(LiveQuizPlayerScreenState())
    val screenState: StateFlow<LiveQuizPlayerScreenState> = _screenState.asStateFlow()

    private val _events = Channel<LiveQuizPlayerEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var session: AttemptSession? = null
    private var currentIndex: Int = 0
    private val selectedOptions = mutableMapOf<String, String>()
    private val pendingUnsentAnswers = mutableMapOf<String, String>()

    private var attemptDeadlineMs: Long? = null
    private var questionDeadlineMs: Long? = null
    private var lastViolationEventDeviceMs: Long = Long.MIN_VALUE / 2
    private var hasFinished = false
    private var saveJob: Job? = null
    private var lastFailedSubmitForfeit: Boolean = false
    private var lastFailedSubmitReason: LiveSubmitReason = LiveSubmitReason.SUBMITTED

    init {
        val restoredQuizId: String? = savedStateHandle[KEY_QUIZ_ID]
        if (restoredQuizId != null) {
            configure(restoredQuizId)
        }
    }

    fun configure(quizId: String) {
        if (configured) return
        configured = true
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
                    timeIsUpBanner = false,
                )
            }
            try {
                val loaded = attemptRepository.start(quizId)
                serverClock.updateFromServerIso(loaded.attempt.serverNow)
                session = loaded

                selectedOptions.clear()
                pendingUnsentAnswers.clear()
                loaded.questions.forEach { q ->
                    q.selectedOptionIds.firstOrNull()?.let { selectedOptions[q.questionId] = it }
                }

                if (loaded.attempt.status != AttemptStatus.IN_PROGRESS) {
                    hasFinished = true
                    _events.send(
                        LiveQuizPlayerEvent.NavigateToResult(
                            quizId = loaded.attempt.quizId,
                            attemptId = loaded.attempt.id,
                            reason = when (loaded.attempt.status) {
                                AttemptStatus.AUTO_SUBMITTED -> LiveSubmitReason.AUTO_VIOLATIONS
                                AttemptStatus.FORFEITED -> LiveSubmitReason.FORFEITED
                                else -> LiveSubmitReason.SUBMITTED
                            },
                            score = 0,
                            total = loaded.attempt.total,
                            countsForLeaderboard = loaded.attempt.countsForLeaderboard,
                            isReplay = loaded.attempt.isReplay,
                        ),
                    )
                    return@launch
                }

                attemptDeadlineMs = ServerClock.parseIsoToEpochMillis(loaded.attempt.deadline)
                currentIndex = loaded.attempt.currentPosition.coerceIn(0, (loaded.questions.size - 1).coerceAtLeast(0))

                val nowMs = serverClock.nowMillis()
                val dl = attemptDeadlineMs
                if (dl != null && nowMs >= dl) {
                    _screenState.update { it.copy(timeIsUpBanner = true) }
                    publishContent()
                    submitWithRetry(forfeit = false, reason = LiveSubmitReason.TIME_UP)
                    return@launch
                }

                showQuestionAt(position = currentIndex)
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

    private suspend fun showQuestionAt(position: Int) {
        val s = session ?: return
        try {
            val res = attemptRepository.showQuestion(s.attempt.id, position)
            serverClock.updateFromServerIso(res.serverNow)
            currentIndex = res.position
            attemptDeadlineMs = ServerClock.parseIsoToEpochMillis(res.attemptDeadline) ?: attemptDeadlineMs
            questionDeadlineMs = ServerClock.parseIsoToEpochMillis(res.questionDeadline)
            _screenState.update { it.copy(isAdvancing = false, actionError = null, actionNoInternet = false) }
            publishContent()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val msg = t.message.orEmpty().lowercase()
            if ("attempt deadline exceeded" in msg) {
                _screenState.update { it.copy(isAdvancing = false, timeIsUpBanner = true) }
                submitWithRetry(forfeit = false, reason = LiveSubmitReason.TIME_UP)
            } else {
                _screenState.update {
                    it.copy(
                        isAdvancing = false,
                        actionError = ErrorMapper.map(t),
                        actionNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
                publishContent()
            }
        }
    }

    fun onSelectOption(optionId: String) {
        val s = session ?: return
        val q = s.questions.getOrNull(currentIndex) ?: return
        val state = _screenState.value
        if (hasFinished || state.isSubmitting || state.isAdvancing) return

        val nowMs = serverClock.nowMillis()
        if (questionDeadlineMs != null && nowMs >= questionDeadlineMs!!) return
        if (attemptDeadlineMs != null && nowMs >= attemptDeadlineMs!!) return

        selectedOptions[q.questionId] = optionId
        pendingUnsentAnswers[q.questionId] = optionId
        _screenState.update { it.copy(actionError = null, actionNoInternet = false) }
        publishContent()

        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            saveWithBackoff(attemptId = s.attempt.id, questionId = q.questionId, optionId = optionId)
        }
    }

    private suspend fun saveWithBackoff(
        attemptId: String,
        questionId: String,
        optionId: String,
    ) {
        val backoffMs = listOf(1_000L, 2_000L, 4_000L)
        for (attemptIdx in 0..backoffMs.size) {
            if (hasFinished) return
            val curQId = session?.questions?.getOrNull(currentIndex)?.questionId
            if (curQId != questionId) return

            try {
                attemptRepository.saveAnswer(attemptId, questionId, listOf(optionId))
                if (pendingUnsentAnswers[questionId] == optionId) {
                    pendingUnsentAnswers.remove(questionId)
                }
                _screenState.update { it.copy(isReconnecting = false) }
                return
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (ErrorMapper.isConnectivityError(t) && attemptIdx < backoffMs.size) {
                    _screenState.update { it.copy(isReconnecting = true) }
                    delay(backoffMs[attemptIdx])
                } else if (!ErrorMapper.isConnectivityError(t)) {
                    // Server rejected (e.g. per-question or attempt deadline exceeded): accept server truth.
                    pendingUnsentAnswers.remove(questionId)
                    _screenState.update { it.copy(isReconnecting = false) }
                    val msg = t.message.orEmpty().lowercase()
                    when {
                        "per-question time limit exceeded" in msg -> {
                            viewModelScope.launch {
                                handleQuestionTimeoutAdvance()
                            }
                        }
                        "attempt deadline exceeded" in msg || "time limit exceeded" in msg -> {
                            _screenState.update { it.copy(timeIsUpBanner = true) }
                            viewModelScope.launch {
                                submitWithRetry(forfeit = false, reason = LiveSubmitReason.TIME_UP)
                            }
                        }
                        else -> {
                            _screenState.update { it.copy(actionError = ErrorMapper.map(t)) }
                        }
                    }
                    return
                } else {
                    _screenState.update {
                        it.copy(
                            isReconnecting = false,
                            actionError = ErrorMapper.map(t),
                            actionNoInternet = true,
                        )
                    }
                    return
                }
            }
        }
    }

    fun onNextOrSkip() {
        val s = session ?: return
        val state = _screenState.value
        if (hasFinished || state.isSubmitting || state.isAdvancing) return

        val curQ = s.questions.getOrNull(currentIndex) ?: return
        val nextPos = currentIndex + 1
        if (nextPos >= s.questions.size) {
            onSubmit()
            return
        }

        viewModelScope.launch {
            _screenState.update { it.copy(isAdvancing = true, actionError = null, actionNoInternet = false) }
            saveJob?.cancel()
            val pendingOpt = pendingUnsentAnswers[curQ.questionId]
            if (pendingOpt != null) {
                try {
                    attemptRepository.saveAnswer(s.attempt.id, curQ.questionId, listOf(pendingOpt))
                    pendingUnsentAnswers.remove(curQ.questionId)
                    _screenState.update { it.copy(isReconnecting = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // If expired/offline on old question, drop pending retry so forward-only advance proceeds.
                    pendingUnsentAnswers.remove(curQ.questionId)
                }
            }
            showQuestionAt(nextPos)
        }
    }

    fun onSubmit() {
        val state = _screenState.value
        if (hasFinished || state.isSubmitting) return
        viewModelScope.launch {
            submitWithRetry(forfeit = false, reason = LiveSubmitReason.SUBMITTED)
        }
    }

    fun onRetrySubmit() {
        val state = _screenState.value
        if (hasFinished || state.isSubmitting) return
        viewModelScope.launch {
            submitWithRetry(forfeit = lastFailedSubmitForfeit, reason = lastFailedSubmitReason)
        }
    }

    private suspend fun handleQuestionTimeoutAdvance() {
        val s = session ?: return
        val state = _screenState.value
        if (hasFinished || state.isSubmitting || state.isAdvancing) return

        saveJob?.cancel()
        session?.questions?.getOrNull(currentIndex)?.let { pendingUnsentAnswers.remove(it.questionId) }

        val nextPos = currentIndex + 1
        if (nextPos < s.questions.size) {
            _screenState.update { it.copy(isAdvancing = true) }
            showQuestionAt(nextPos)
        } else {
            _screenState.update { it.copy(timeIsUpBanner = true) }
            submitWithRetry(forfeit = false, reason = LiveSubmitReason.TIME_UP)
        }
    }

    fun onClockTick() {
        val s = session ?: return
        if (hasFinished || _screenState.value.isSubmitting || _screenState.value.isAdvancing) return

        val nowMs = serverClock.nowMillis()
        val aDl = attemptDeadlineMs
        val qDl = questionDeadlineMs

        if (aDl != null && nowMs >= aDl) {
            _screenState.update { it.copy(timeIsUpBanner = true) }
            publishContent()
            viewModelScope.launch {
                submitWithRetry(forfeit = false, reason = LiveSubmitReason.TIME_UP)
            }
            return
        }

        if (qDl != null && nowMs >= qDl) {
            publishContent()
            viewModelScope.launch {
                handleQuestionTimeoutAdvance()
            }
            return
        }

        if (s.questions.isNotEmpty()) {
            publishContent()
        }
    }

    fun onFocusLost(isChangingConfigurations: Boolean = false) {
        if (isChangingConfigurations) return
        val s = session ?: return
        val state = _screenState.value
        if (hasFinished || state.isSubmitting || state.showLeaveDialog) return

        val deviceNow = timeSource.currentTimeMillis()
        if (deviceNow - lastViolationEventDeviceMs < VIOLATION_DEBOUNCE_MS) return
        lastViolationEventDeviceMs = deviceNow

        viewModelScope.launch {
            try {
                val res = attemptRepository.logViolation(s.attempt.id)
                val maxV = s.attempt.maxViolations ?: QuizRules.DEFAULT_MAX_VIOLATIONS
                session = s.copy(attempt = s.attempt.copy(violations = res.violations, status = res.status))
                if (res.autoSubmitted || res.status == AttemptStatus.AUTO_SUBMITTED) {
                    hasFinished = true
                    saveJob?.cancel()
                    _events.send(
                        LiveQuizPlayerEvent.NavigateToResult(
                            quizId = s.attempt.quizId,
                            attemptId = s.attempt.id,
                            reason = LiveSubmitReason.AUTO_VIOLATIONS,
                            score = 0,
                            total = s.attempt.total,
                            countsForLeaderboard = false,
                            isReplay = s.attempt.isReplay,
                        ),
                    )
                } else {
                    _screenState.update {
                        it.copy(
                            warningBannerViolations = res.violations,
                            warningBannerMax = maxV,
                        )
                    }
                    publishContent()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Best-effort anti-cheat logging must not crash active quiz play.
            }
        }
    }

    fun onDismissWarning() {
        _screenState.update { it.copy(warningBannerViolations = null, warningBannerMax = null) }
    }

    fun onRequestLeave() {
        if (_screenState.value.isSubmitting || hasFinished) return
        _screenState.update { it.copy(showLeaveDialog = true) }
    }

    fun onDismissLeaveDialog() {
        _screenState.update { it.copy(showLeaveDialog = false) }
    }

    fun onConfirmLeaveAndForfeit() {
        if (_screenState.value.isSubmitting || hasFinished) return
        _screenState.update { it.copy(showLeaveDialog = false) }
        viewModelScope.launch {
            submitWithRetry(forfeit = true, reason = LiveSubmitReason.FORFEITED)
        }
    }

    private suspend fun submitWithRetry(
        forfeit: Boolean,
        reason: LiveSubmitReason,
    ) {
        val s = session ?: return
        if (hasFinished || _screenState.value.isSubmitting) return

        saveJob?.cancel()
        lastFailedSubmitForfeit = forfeit
        lastFailedSubmitReason = reason
        _screenState.update {
            it.copy(
                isSubmitting = true,
                isReconnecting = false,
                actionError = null,
                actionNoInternet = false,
            )
        }

        // Best-effort flush of current question selection before submitting unless forfeiting/timed out.
        val curQ = s.questions.getOrNull(currentIndex)
        val pendingOpt = curQ?.let { pendingUnsentAnswers[it.questionId] }
        if (!forfeit && curQ != null && pendingOpt != null) {
            try {
                attemptRepository.saveAnswer(s.attempt.id, curQ.questionId, listOf(pendingOpt))
                pendingUnsentAnswers.remove(curQ.questionId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Server decides cutoff; proceed to submit.
            }
        }

        val retryStartDeviceMs = timeSource.currentTimeMillis()
        while (true) {
            try {
                val result: SubmitAttemptResult = attemptRepository.submit(
                    attemptId = s.attempt.id,
                    forfeit = forfeit,
                )
                hasFinished = true
                _screenState.update { it.copy(isSubmitting = false, isReconnecting = false) }
                _events.send(
                    LiveQuizPlayerEvent.NavigateToResult(
                        quizId = result.quizId,
                        attemptId = result.attemptId,
                        reason = when {
                            forfeit -> LiveSubmitReason.FORFEITED
                            reason == LiveSubmitReason.TIME_UP -> LiveSubmitReason.TIME_UP
                            result.status == AttemptStatus.AUTO_SUBMITTED -> LiveSubmitReason.AUTO_VIOLATIONS
                            else -> LiveSubmitReason.SUBMITTED
                        },
                        score = result.score,
                        total = result.total,
                        countsForLeaderboard = result.countsForLeaderboard,
                        isReplay = result.isReplay,
                    ),
                )
                return
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val msg = t.message.orEmpty().lowercase()
                if (!ErrorMapper.isConnectivityError(t) &&
                    ("time limit exceeded" in msg || "attempt has already been submitted" in msg)
                ) {
                    // Server rejected late submit or attempt was already finalized; accept server state.
                    hasFinished = true
                    _screenState.update { it.copy(isSubmitting = false, isReconnecting = false) }
                    _events.send(
                        LiveQuizPlayerEvent.NavigateToResult(
                            quizId = s.attempt.quizId,
                            attemptId = s.attempt.id,
                            reason = if (forfeit) LiveSubmitReason.FORFEITED else LiveSubmitReason.TIME_UP,
                            score = 0,
                            total = s.attempt.total,
                            countsForLeaderboard = false,
                            isReplay = s.attempt.isReplay,
                        ),
                    )
                    return
                }

                val elapsed = timeSource.currentTimeMillis() - retryStartDeviceMs
                if (ErrorMapper.isConnectivityError(t) && elapsed < SUBMIT_RETRY_WINDOW_MS) {
                    _screenState.update { it.copy(isReconnecting = true) }
                    delay(SUBMIT_RETRY_INTERVAL_MS)
                } else {
                    _screenState.update {
                        it.copy(
                            isSubmitting = false,
                            isReconnecting = false,
                            actionError = ErrorMapper.map(t),
                            actionNoInternet = ErrorMapper.isConnectivityError(t),
                        )
                    }
                    return
                }
            }
        }
    }

    private fun publishContent() {
        val s = session ?: return
        val q = s.questions.getOrNull(currentIndex)
        val nowMs = serverClock.nowMillis()
        val totalRem = attemptDeadlineMs?.let { (it - nowMs).coerceAtLeast(0L) }
        val qRem = questionDeadlineMs?.let { (it - nowMs).coerceAtLeast(0L) }

        _screenState.update {
            it.copy(
                contentState = UiState.Content(
                    LiveQuizPlayerUiModel(
                        attemptId = s.attempt.id,
                        quizId = s.attempt.quizId,
                        questions = s.questions,
                        currentIndex = currentIndex,
                        selectedOptionId = q?.let { cur -> selectedOptions[cur.questionId] },
                        violations = s.attempt.violations,
                        maxViolations = s.attempt.maxViolations ?: QuizRules.DEFAULT_MAX_VIOLATIONS,
                        totalRemainingMs = totalRem,
                        questionRemainingMs = qRem,
                    ),
                ),
            )
        }
    }

    companion object {
        const val KEY_QUIZ_ID = "live_quiz_id"
        const val VIOLATION_DEBOUNCE_MS = 2_000L
        const val SUBMIT_RETRY_WINDOW_MS = 30_000L
        const val SUBMIT_RETRY_INTERVAL_MS = 2_000L
    }
}
