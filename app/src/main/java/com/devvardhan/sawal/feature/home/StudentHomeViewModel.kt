package com.devvardhan.sawal.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.repository.AttemptRepository
import com.devvardhan.sawal.domain.repository.QuizRepository
import com.devvardhan.sawal.domain.repository.SubjectRepository
import com.devvardhan.sawal.domain.util.QuizRules
import com.devvardhan.sawal.feature.subjects.HomeLiveQuizUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StudentHomeModel(
    val liveNow: List<HomeLiveQuizUi> = emptyList(),
    val upcoming: List<HomeLiveQuizUi> = emptyList(),
    val inProgress: List<AttemptHistoryItem> = emptyList(),
    val recentResults: List<AttemptHistoryItem> = emptyList(),
) {
    val isCompletelyEmpty: Boolean
        get() = liveNow.isEmpty() && upcoming.isEmpty() && inProgress.isEmpty() && recentResults.isEmpty()
}

data class StudentHomeUiState(
    val contentState: UiState<StudentHomeModel> = UiState.Loading,
    val isRefreshing: Boolean = false,
    val refreshError: UiText? = null,
    val refreshNoInternet: Boolean = false,
)

@HiltViewModel
class StudentHomeViewModel @Inject constructor(
    private val quizRepository: QuizRepository,
    private val subjectRepository: SubjectRepository,
    private val attemptRepository: AttemptRepository,
    private val serverClock: ServerClock,
) : ViewModel() {

    private val clockTick = MutableStateFlow(0L)
    private val hasLoadedOnce = MutableStateFlow(false)
    private val refreshStatus = MutableStateFlow(Triple(false, null as UiText?, false))

    private val _uiState = MutableStateFlow(StudentHomeUiState())
    val uiState: StateFlow<StudentHomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                quizRepository.observePublishedLiveQuizzes(),
                subjectRepository.observeSubjects(includeArchived = false),
                attemptRepository.observeHistory(quizId = null),
                clockTick,
                hasLoadedOnce,
            ) { liveQuizzes, subjects, history, _, loaded ->
                val subjectNames = subjects.associate { it.id to it.name }
                val nowMs = serverClock.nowMillis()
                val liveNow = mutableListOf<HomeLiveQuizUi>()
                val upcoming = mutableListOf<HomeLiveQuizUi>()

                for (quiz in liveQuizzes) {
                    val state = QuizRules.classify(quiz, nowMs)
                    val targetMs = when (state) {
                        QuizDisplayState.LIVE_NOW -> ServerClock.parseIsoToEpochMillis(quiz.endsAt)
                        QuizDisplayState.UPCOMING -> ServerClock.parseIsoToEpochMillis(quiz.startsAt)
                        else -> null
                    }
                    val remaining = targetMs?.let { (it - nowMs).coerceAtLeast(0L) } ?: 0L
                    val item = HomeLiveQuizUi(
                        quiz = quiz,
                        subjectName = subjectNames[quiz.subjectId],
                        displayState = state,
                        remainingMillis = remaining,
                    )
                    when (state) {
                        QuizDisplayState.LIVE_NOW -> liveNow.add(item)
                        QuizDisplayState.UPCOMING -> upcoming.add(item)
                        else -> Unit
                    }
                }

                val inProgress = history.filter { it.status == AttemptStatus.IN_PROGRESS }
                val recentResults = history
                    .filter { it.status != AttemptStatus.IN_PROGRESS }
                    .take(5)

                val model = StudentHomeModel(
                    liveNow = liveNow,
                    upcoming = upcoming,
                    inProgress = inProgress,
                    recentResults = recentResults,
                )
                model to loaded
            }.combine(refreshStatus) { (model, loaded), (isRefreshing, err, noNet) ->
                val contentState = when {
                    !loaded && model.isCompletelyEmpty && err != null -> {
                        if (noNet) UiState.NoInternet else UiState.Error(err)
                    }
                    !loaded && model.isCompletelyEmpty -> UiState.Loading
                    model.isCompletelyEmpty -> UiState.Empty
                    else -> UiState.Content(model)
                }
                StudentHomeUiState(
                    contentState = contentState,
                    isRefreshing = isRefreshing,
                    refreshError = if (contentState is UiState.Content) err else null,
                    refreshNoInternet = if (contentState is UiState.Content) noNet else false,
                )
            }.collect { next ->
                _uiState.value = next
            }
        }
        refresh()
    }

    fun onClockTick() {
        clockTick.update { it + 1 }
    }

    fun refresh() {
        if (refreshStatus.value.first) return
        viewModelScope.launch {
            refreshStatus.value = Triple(true, null, false)
            try {
                serverClock.refreshFromServer { attemptRepository.getServerTime() }
                subjectRepository.refreshSubjects()
                quizRepository.refreshPublishedLiveQuizzes()
                attemptRepository.refreshHistory(quizId = null)
                hasLoadedOnce.value = true
                refreshStatus.value = Triple(false, null, false)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                hasLoadedOnce.value = true
                refreshStatus.value = Triple(
                    false,
                    ErrorMapper.map(t),
                    ErrorMapper.isConnectivityError(t),
                )
            }
        }
    }
}
