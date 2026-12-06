package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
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
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LiveQuizResultUiState(
    val quizId: String = "",
    val attemptId: String = "",
    val quizTitle: String = "",
    val reason: LiveSubmitReason = LiveSubmitReason.SUBMITTED,
    val score: Int = 0,
    val total: Int = 0,
    val countsForLeaderboard: Boolean = false,
    val isReplay: Boolean = false,
    val answersUnlocked: Boolean = false,
    val unlockAtFormatted: String? = null,
    val unlockRemainingMs: Long? = null,
    val canShowLeaderboard: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LiveQuizResultViewModel @Inject constructor(
    private val quizRepository: QuizRepository,
    private val attemptRepository: AttemptRepository,
    private val serverClock: ServerClock,
) : ViewModel() {

    private data class ResultArgs(
        val quizId: String,
        val attemptId: String,
        val reason: LiveSubmitReason,
        val initialScore: Int,
        val total: Int,
        val countsForLeaderboard: Boolean,
        val isReplay: Boolean,
    )

    private val argsFlow = MutableStateFlow<ResultArgs?>(null)
    private val clockTick = MutableStateFlow(0L)
    private val _uiState = MutableStateFlow(LiveQuizResultUiState())
    val uiState: StateFlow<LiveQuizResultUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            argsFlow.filterNotNull().flatMapLatest { args ->
                val timeFlow = combine(clockTick, serverClock.offsetMillis) { _, _ -> Unit }
                combine(
                    quizRepository.observeQuiz(args.quizId),
                    attemptRepository.observeHistory(args.quizId),
                    timeFlow,
                ) { quiz, history, _ ->
                    computeState(args, quiz, history)
                }
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun configure(
        quizId: String,
        attemptId: String,
        reason: LiveSubmitReason,
        score: Int,
        total: Int,
        countsForLeaderboard: Boolean,
        isReplay: Boolean,
    ) {
        val existing = argsFlow.value
        if (existing?.attemptId == attemptId) return
        argsFlow.value = ResultArgs(
            quizId = quizId,
            attemptId = attemptId,
            reason = reason,
            initialScore = score,
            total = total,
            countsForLeaderboard = countsForLeaderboard,
            isReplay = isReplay,
        )
        refreshClockAndQuiz(quizId)
    }

    fun onClockTick() {
        clockTick.value += 1L
    }

    private fun refreshClockAndQuiz(quizId: String) {
        viewModelScope.launch {
            serverClock.refreshFromServer { attemptRepository.getServerTime() }
            try {
                attemptRepository.refreshHistory(quizId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Non-fatal: countdown uses local Quiz cache + synced server clock.
            }
        }
    }

    private fun computeState(
        args: ResultArgs,
        quiz: QuizSummary?,
        history: List<AttemptHistoryItem>,
    ): LiveQuizResultUiState {
        val nowMs = serverClock.nowMillis()
        val matchedAttempt = history.firstOrNull { it.id == args.attemptId }
        val unlockMs = quiz?.let { QuizRules.unlockMillis(it) }
        val unlocked = when {
            quiz != null -> QuizRules.isAnswersUnlocked(quiz, nowMs)
            matchedAttempt?.canReview == true -> true
            else -> false
        }
        val effectiveScore = matchedAttempt?.score ?: args.initialScore
        val effectiveTotal = matchedAttempt?.total ?: args.total

        return LiveQuizResultUiState(
            quizId = args.quizId,
            attemptId = args.attemptId,
            quizTitle = quiz?.title ?: matchedAttempt?.quizTitle.orEmpty(),
            reason = args.reason,
            score = effectiveScore,
            total = effectiveTotal,
            countsForLeaderboard = args.countsForLeaderboard,
            isReplay = args.isReplay,
            answersUnlocked = unlocked,
            unlockAtFormatted = unlockMs?.let { CountdownFormatter.formatLocalTime(it) },
            unlockRemainingMs = if (!unlocked && unlockMs != null) (unlockMs - nowMs).coerceAtLeast(0L) else null,
            canShowLeaderboard = quiz?.leaderboardVisibility != LeaderboardVisibility.HIDDEN,
        )
    }
}
