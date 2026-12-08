package com.devvardhan.sawal.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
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

enum class QuizTabFilter {
    ALL,
    LIVE,
    OPEN,
    DRAFT,
    ENDED,
}

data class QuizTabItem(
    val quiz: QuizSummary,
    val subjectName: String?,
    val displayState: QuizDisplayState,
)

data class QuizzesTabUiState(
    val listState: UiState<List<QuizTabItem>> = UiState.Loading,
    val selectedFilter: QuizTabFilter = QuizTabFilter.ALL,
    val isRefreshing: Boolean = false,
    val refreshError: UiText? = null,
    val refreshNoInternet: Boolean = false,
)

@HiltViewModel
class QuizzesTabViewModel @Inject constructor(
    private val quizRepository: QuizRepository,
    private val subjectRepository: SubjectRepository,
    private val attemptRepository: AttemptRepository,
    private val serverClock: ServerClock,
) : ViewModel() {

    private val filterFlow = MutableStateFlow(QuizTabFilter.ALL)
    private val hasLoadedOnce = MutableStateFlow(false)
    private val refreshStatus = MutableStateFlow(Triple(false, null as UiText?, false))

    private val _uiState = MutableStateFlow(QuizzesTabUiState())
    val uiState: StateFlow<QuizzesTabUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                quizRepository.observeAllQuizzes(),
                subjectRepository.observeSubjects(includeArchived = true),
                filterFlow,
                hasLoadedOnce,
                refreshStatus,
            ) { quizzes, subjects, filter, loaded, (isRefreshing, err, noNet) ->
                val subjectNames = subjects.associate { it.id to it.name }
                val nowMs = serverClock.nowMillis()
                val mapped = quizzes.map { quiz ->
                    QuizTabItem(
                        quiz = quiz,
                        subjectName = subjectNames[quiz.subjectId],
                        displayState = QuizRules.classify(quiz, nowMs),
                    )
                }
                val filtered = when (filter) {
                    QuizTabFilter.ALL -> mapped
                    QuizTabFilter.LIVE -> mapped.filter { it.quiz.kind == QuizKind.LIVE }
                    QuizTabFilter.OPEN -> mapped.filter { it.quiz.kind == QuizKind.OPEN }
                    QuizTabFilter.DRAFT -> mapped.filter { it.quiz.status == QuizStatus.DRAFT }
                    QuizTabFilter.ENDED -> mapped.filter { it.displayState == QuizDisplayState.ENDED }
                }
                val listState = when {
                    !loaded && quizzes.isEmpty() && err != null -> {
                        if (noNet) UiState.NoInternet else UiState.Error(err)
                    }
                    !loaded && quizzes.isEmpty() -> UiState.Loading
                    filtered.isEmpty() -> UiState.Empty
                    else -> UiState.Content(filtered)
                }
                QuizzesTabUiState(
                    listState = listState,
                    selectedFilter = filter,
                    isRefreshing = isRefreshing,
                    refreshError = if (listState is UiState.Content) err else null,
                    refreshNoInternet = if (listState is UiState.Content) noNet else false,
                )
            }.collect { _uiState.value = it }
        }
        refresh()
    }

    fun selectFilter(filter: QuizTabFilter) {
        filterFlow.value = filter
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
