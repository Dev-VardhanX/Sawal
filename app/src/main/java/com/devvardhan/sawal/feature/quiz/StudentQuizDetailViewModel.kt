package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.repository.AttemptRepository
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

data class StudentQuizDetailUiModel(
    val quiz: QuizSummary,
    val attemptsUsed: Int,
    val hasInProgress: Boolean,
    val noAttemptsLeft: Boolean,
    val pastAttempts: List<AttemptHistoryItem>,
)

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
) : ViewModel() {

    private val quizIdFlow = MutableStateFlow<String?>(null)
    private val refreshFlags = MutableStateFlow(RefreshState())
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
                combine(
                    quizRepository.observeQuiz(qid),
                    attemptRepository.observeHistory(qid),
                    refreshFlags,
                ) { quiz, history, flags ->
                    if (quiz == null || quiz.kind != QuizKind.OPEN || quiz.status != QuizStatus.PUBLISHED) {
                        val contentState: UiState<StudentQuizDetailUiModel> = when {
                            flags.isRefreshing -> UiState.Loading
                            flags.error != null -> if (flags.noInternet) UiState.NoInternet else UiState.Error(flags.error)
                            else -> UiState.Empty
                        }
                        StudentQuizDetailScreenState(
                            contentState = contentState,
                            isRefreshing = flags.isRefreshing,
                        )
                    } else {
                        latestSubjectId = quiz.subjectId
                        val hasInProgress = history.any { it.status == AttemptStatus.IN_PROGRESS }
                        val attemptsUsed = history.size
                        val noAttemptsLeft = quiz.maxAttempts != null &&
                            !hasInProgress &&
                            attemptsUsed >= quiz.maxAttempts

                        StudentQuizDetailScreenState(
                            contentState = UiState.Content(
                                StudentQuizDetailUiModel(
                                    quiz = quiz,
                                    attemptsUsed = attemptsUsed,
                                    hasInProgress = hasInProgress,
                                    noAttemptsLeft = noAttemptsLeft,
                                    pastAttempts = history.filter { it.status != AttemptStatus.IN_PROGRESS },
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

    fun refresh() {
        val qid = quizIdFlow.value ?: return
        viewModelScope.launch {
            refreshFlags.update { it.copy(isRefreshing = true, error = null, noInternet = false) }
            try {
                latestSubjectId?.let { quizRepository.refreshQuizzes(it) }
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
