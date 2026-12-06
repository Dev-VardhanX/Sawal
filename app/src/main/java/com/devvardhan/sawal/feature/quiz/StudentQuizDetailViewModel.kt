package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.repository.AttemptRepository
import com.devvardhan.sawal.domain.repository.QuizRepository
import com.devvardhan.sawal.domain.util.QuizRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StudentQuizDetailUiModel(
    val quiz: QuizSummary,
    val displayState: QuizDisplayState,
    val attemptsUsed: Int,
    val hasInProgress: Boolean,
    val noAttemptsLeft: Boolean,
    val pastAttempts: List<AttemptHistoryItem>,
    val nowMillis: Long = 0L,
    val startsAtMillis: Long? = null,
    val endsAtMillis: Long? = null,
    val countdownToStartMs: Long? = null,
    val countdownToEndMs: Long? = null,
    val countdownToUnlockMs: Long? = null,
    val withinRankingGrace: Boolean = false,
    val remainingGraceMinutes: Int = 0,
    val hasInProgressLiveAttempt: Boolean = false,
    val hasCompletedLiveAttempt: Boolean = false,
    val hasInProgressReplay: Boolean = false,
    val answersUnlocked: Boolean = true,
) {
    val canShowLeaderboard: Boolean
        get() = quiz.kind == QuizKind.LIVE &&
            quiz.leaderboardVisibility != LeaderboardVisibility.HIDDEN &&
            displayState != QuizDisplayState.UPCOMING
}

data class StudentQuizDetailScreenState(
    val contentState: UiState<StudentQuizDetailUiModel> = UiState.Loading,
    val isRefreshing: Boolean = false,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StudentQuizDetailViewModel @Inject constructor(
    private val quizRepository: QuizRepository,
    private val attemptRepository: AttemptRepository,
    private val serverClock: ServerClock,
) : ViewModel() {

    private val quizIdFlow = MutableStateFlow<String?>(null)
    private val refreshFlags = MutableStateFlow(RefreshState())
    private val clockTick = MutableStateFlow(0L)
    private val _screenState = MutableStateFlow(StudentQuizDetailScreenState())
    val screenState: StateFlow<StudentQuizDetailScreenState> = _screenState.asStateFlow()

    private var latestSubjectId: String? = null

    private data class RefreshState(
        val isRefreshing: Boolean = false,
        val error: UiText? = null,
        val noInternet: Boolean = false,
    )

    init {
        viewModelScope.launch {
            quizIdFlow.filterNotNull().flatMapLatest { qid ->
                val timeFlow = combine(clockTick, serverClock.offsetMillis) { _, _ -> Unit }
                combine(
                    quizRepository.observeQuiz(qid),
                    attemptRepository.observeHistory(qid),
                    refreshFlags,
                    timeFlow,
                ) { quiz, history, flags, _ ->
                    if (quiz == null || quiz.status != QuizStatus.PUBLISHED) {
                        val contentState: UiState<StudentQuizDetailUiModel> = when {
                            flags.isRefreshing -> UiState.Loading
                            flags.error != null -> {
                                if (flags.noInternet) UiState.NoInternet else UiState.Error(flags.error)
                            }
                            else -> UiState.Empty
                        }
                        StudentQuizDetailScreenState(
                            contentState = contentState,
                            isRefreshing = flags.isRefreshing,
                        )
                    } else {
                        latestSubjectId = quiz.subjectId
                        val nowMs = serverClock.nowMillis()
                        val displayState = QuizRules.classify(quiz, nowMs)
                        val startMs = ServerClock.parseIsoToEpochMillis(quiz.startsAt)
                        val endMs = ServerClock.parseIsoToEpochMillis(quiz.endsAt)
                        val unlockMs = QuizRules.unlockMillis(quiz)
                        val unlocked = QuizRules.isAnswersUnlocked(quiz, nowMs)

                        val hasInProgressOpen = history.any { it.status == AttemptStatus.IN_PROGRESS }
                        val hasInProgressLive = history.any { !it.isReplay && it.status == AttemptStatus.IN_PROGRESS }
                        val hasCompletedLive = history.any { !it.isReplay && it.status != AttemptStatus.IN_PROGRESS }
                        val hasInProgressReplay = history.any { it.isReplay && it.status == AttemptStatus.IN_PROGRESS }

                        val attemptsUsed = history.size
                        val noAttemptsLeft = quiz.kind == QuizKind.OPEN &&
                            quiz.maxAttempts != null &&
                            !hasInProgressOpen &&
                            attemptsUsed >= quiz.maxAttempts

                        StudentQuizDetailScreenState(
                            contentState = UiState.Content(
                                StudentQuizDetailUiModel(
                                    quiz = quiz,
                                    displayState = displayState,
                                    attemptsUsed = attemptsUsed,
                                    hasInProgress = hasInProgressOpen,
                                    noAttemptsLeft = noAttemptsLeft,
                                    pastAttempts = history.filter { it.status != AttemptStatus.IN_PROGRESS },
                                    nowMillis = nowMs,
                                    startsAtMillis = startMs,
                                    endsAtMillis = endMs,
                                    countdownToStartMs = if (displayState == QuizDisplayState.UPCOMING && startMs != null) {
                                        (startMs - nowMs).coerceAtLeast(0L)
                                    } else {
                                        null
                                    },
                                    countdownToEndMs = if (displayState == QuizDisplayState.LIVE_NOW && endMs != null) {
                                        (endMs - nowMs).coerceAtLeast(0L)
                                    } else {
                                        null
                                    },
                                    countdownToUnlockMs = if (quiz.kind == QuizKind.LIVE && !unlocked && unlockMs != null) {
                                        (unlockMs - nowMs).coerceAtLeast(0L)
                                    } else {
                                        null
                                    },
                                    withinRankingGrace = QuizRules.isWithinRankingGrace(quiz, nowMs),
                                    remainingGraceMinutes = QuizRules.remainingGraceMinutesCeil(quiz, nowMs),
                                    hasInProgressLiveAttempt = hasInProgressLive,
                                    hasCompletedLiveAttempt = hasCompletedLive,
                                    hasInProgressReplay = hasInProgressReplay,
                                    answersUnlocked = unlocked,
                                ),
                            ),
                            isRefreshing = flags.isRefreshing,
                            actionError = flags.error,
                            actionNoInternet = flags.noInternet,
                        )
                    }
                }
            }.collect { state ->
                _screenState.value = state
            }
        }
    }

    fun configure(quizId: String) {
        val isNew = quizIdFlow.value != quizId
        quizIdFlow.value = quizId
        if (isNew) {
            refresh()
        }
    }

    fun onClockTick() {
        clockTick.value += 1L
    }

    fun refresh() {
        val qid = quizIdFlow.value ?: return
        viewModelScope.launch {
            refreshFlags.update { it.copy(isRefreshing = true, error = null, noInternet = false) }
            try {
                serverClock.refreshFromServer { attemptRepository.getServerTime() }
                val subId = latestSubjectId
                if (subId != null) {
                    quizRepository.refreshQuizzes(subId)
                } else {
                    quizRepository.refreshPublishedLiveQuizzes()
                }
                attemptRepository.refreshHistory(qid)
                refreshFlags.update { it.copy(isRefreshing = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                refreshFlags.update {
                    it.copy(
                        isRefreshing = false,
                        error = ErrorMapper.map(t),
                        noInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }
}
