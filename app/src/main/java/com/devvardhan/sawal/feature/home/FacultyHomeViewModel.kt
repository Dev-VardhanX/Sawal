package com.devvardhan.sawal.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.repository.AttemptRepository
import com.devvardhan.sawal.domain.repository.QuizRepository
import com.devvardhan.sawal.domain.repository.SubjectRepository
import com.devvardhan.sawal.domain.util.QuizRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FacultyHomeModel(
    val subjectCount: Int,
    val quizCount: Int,
    val liveNowCount: Int,
    val recentQuizzes: List<Pair<QuizSummary, String?>>,
)

data class FacultyHomeUiState(
    val contentState: UiState<FacultyHomeModel> = UiState.Loading,
    val isRefreshing: Boolean = false,
    val refreshError: UiText? = null,
    val refreshNoInternet: Boolean = false,
)

@HiltViewModel
class FacultyHomeViewModel @Inject constructor(
    private val subjectRepository: SubjectRepository,
    private val quizRepository: QuizRepository,
    private val attemptRepository: AttemptRepository,
    private val serverClock: ServerClock,
) : ViewModel() {

    private val hasLoadedOnce = MutableStateFlow(false)
    private val refreshStatus = MutableStateFlow(Triple(false, null as UiText?, false))

    private val _uiState = MutableStateFlow(FacultyHomeUiState())
    val uiState: StateFlow<FacultyHomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                subjectRepository.observeSubjects(includeArchived = false),
                quizRepository.observeAllQuizzes(),
                hasLoadedOnce,
                refreshStatus,
            ) { subjects, quizzes, loaded, (isRefreshing, err, noNet) ->
                val subjectNames = subjects.associate { it.id to it.name }
                val nowMs = serverClock.nowMillis()
                val liveCount = quizzes.count { QuizRules.classify(it, nowMs) == QuizDisplayState.LIVE_NOW }
                val model = FacultyHomeModel(
                    subjectCount = subjects.size,
                    quizCount = quizzes.size,
                    liveNowCount = liveCount,
                    recentQuizzes = quizzes.take(6).map { it to subjectNames[it.subjectId] },
                )
                val contentState = when {
                    !loaded && subjects.isEmpty() && quizzes.isEmpty() && err != null -> {
                        if (noNet) UiState.NoInternet else UiState.Error(err)
                    }
                    !loaded && subjects.isEmpty() && quizzes.isEmpty() -> UiState.Loading
                    else -> UiState.Content(model)
                }
                FacultyHomeUiState(
                    contentState = contentState,
                    isRefreshing = isRefreshing,
                    refreshError = if (contentState is UiState.Content) err else null,
                    refreshNoInternet = if (contentState is UiState.Content) noNet else false,
                )
            }.collect { _uiState.value = it }
        }
        refresh()
    }

    fun refresh() {
        if (refreshStatus.value.first) return
        viewModelScope.launch {
            refreshStatus.value = Triple(true, null, false)
            try {
                serverClock.refreshFromServer { attemptRepository.getServerTime() }
                subjectRepository.refreshSubjects()
                quizRepository.refreshAllQuizzes()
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
