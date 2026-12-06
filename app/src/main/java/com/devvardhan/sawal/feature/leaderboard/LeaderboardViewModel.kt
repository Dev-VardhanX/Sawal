package com.devvardhan.sawal.feature.leaderboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.AuthSession
import com.devvardhan.sawal.domain.model.LeaderboardEntry
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.repository.AttemptRepository
import com.devvardhan.sawal.domain.repository.AuthRepository
import com.devvardhan.sawal.domain.repository.QuizRepository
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

data class LeaderboardUiModel(
    val quizTitle: String,
    val visibility: LeaderboardVisibility,
    val currentUserId: String?,
    val entries: List<LeaderboardEntry>,
    val showNotRankedBanner: Boolean,
    val isPollingStopped: Boolean,
)

data class LeaderboardScreenState(
    val contentState: UiState<LeaderboardUiModel> = UiState.Loading,
    val isRefreshing: Boolean = false,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
)

private data class LeaderboardLoadStatus(
    val hasLoadedOnce: Boolean = false,
    val isRefreshing: Boolean = false,
    val entries: List<LeaderboardEntry> = emptyList(),
    val error: UiText? = null,
    val noInternet: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LeaderboardViewModel @Inject constructor(
    private val attemptRepository: AttemptRepository,
    private val quizRepository: QuizRepository,
    private val authRepository: AuthRepository,
    private val serverClock: ServerClock,
) : ViewModel() {

    private val quizIdFlow = MutableStateFlow<String?>(null)
    private val loadStatus = MutableStateFlow(LeaderboardLoadStatus())
    private val clockTick = MutableStateFlow(0L)
    private val _screenState = MutableStateFlow(LeaderboardScreenState())
    val screenState: StateFlow<LeaderboardScreenState> = _screenState.asStateFlow()

    private var latestQuiz: QuizSummary? = null

    init {
        viewModelScope.launch {
            quizIdFlow.filterNotNull().flatMapLatest { qid ->
                val timeFlow = combine(clockTick, serverClock.offsetMillis) { _, _ -> Unit }
                combine(
                    quizRepository.observeQuiz(qid),
                    attemptRepository.observeHistory(qid),
                    authRepository.sessionState,
                    loadStatus,
                    timeFlow,
                ) { quiz, history, authSession, status, _ ->
                    latestQuiz = quiz
                    buildScreenState(quiz, history, authSession, status)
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

    fun shouldContinuePolling(): Boolean {
        val qz = latestQuiz ?: return true
        if (qz.kind != QuizKind.LIVE || qz.status != QuizStatus.PUBLISHED) return false
        if (qz.leaderboardVisibility == LeaderboardVisibility.HIDDEN) return false
        val endMs = ServerClock.parseIsoToEpochMillis(qz.endsAt) ?: return false
        return serverClock.nowMillis() <= endMs + POLL_CUTOFF_AFTER_END_MS
    }

    fun pollTick() {
        clockTick.value += 1L
        if (!shouldContinuePolling()) return
        refresh(silent = true)
    }

    fun refresh(silent: Boolean = false) {
        val qid = quizIdFlow.value ?: return
        viewModelScope.launch {
            if (!silent) {
                loadStatus.update { it.copy(isRefreshing = true, error = null, noInternet = false) }
            }
            try {
                serverClock.refreshFromServer { attemptRepository.getServerTime() }
                val rows = attemptRepository.getLeaderboard(qid)
                runCatching { attemptRepository.refreshHistory(qid) }
                loadStatus.update {
                    it.copy(
                        hasLoadedOnce = true,
                        isRefreshing = false,
                        entries = rows,
                        error = null,
                        noInternet = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                loadStatus.update {
                    it.copy(
                        hasLoadedOnce = true,
                        isRefreshing = false,
                        error = ErrorMapper.map(t),
                        noInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    private fun buildScreenState(
        quiz: QuizSummary?,
        history: List<AttemptHistoryItem>,
        authSession: AuthSession,
        status: LeaderboardLoadStatus,
    ): LeaderboardScreenState {
        val currentUserId = (authSession as? AuthSession.SignedIn)?.userId
        val visibility = quiz?.leaderboardVisibility ?: LeaderboardVisibility.NAMES

        if (!status.hasLoadedOnce) {
            return LeaderboardScreenState(
                contentState = UiState.Loading,
                isRefreshing = status.isRefreshing,
            )
        }

        if (status.error != null && status.entries.isEmpty() && visibility != LeaderboardVisibility.HIDDEN) {
            val contentError = if (status.noInternet) UiState.NoInternet else UiState.Error(status.error)
            return LeaderboardScreenState(
                contentState = contentError,
                isRefreshing = status.isRefreshing,
            )
        }

        val hasCompletedAttempt = history.any { it.status != AttemptStatus.IN_PROGRESS }
        val callerIsInEntries = currentUserId != null && status.entries.any { it.userId == currentUserId }
        val showNotRankedBanner = visibility != LeaderboardVisibility.HIDDEN &&
            hasCompletedAttempt &&
            !callerIsInEntries

        val isPollingStopped = quiz != null && !shouldContinuePolling()

        val uiModel = LeaderboardUiModel(
            quizTitle = quiz?.title.orEmpty(),
            visibility = visibility,
            currentUserId = currentUserId,
            entries = status.entries,
            showNotRankedBanner = showNotRankedBanner,
            isPollingStopped = isPollingStopped,
        )

        return LeaderboardScreenState(
            contentState = UiState.Content(uiModel),
            isRefreshing = status.isRefreshing,
            actionError = status.error,
            actionNoInternet = status.noInternet,
        )
    }

    companion object {
        const val POLL_INTERVAL_MS = 5_000L
        const val POLL_CUTOFF_AFTER_END_MS = 5 * 60_000L
    }
}
