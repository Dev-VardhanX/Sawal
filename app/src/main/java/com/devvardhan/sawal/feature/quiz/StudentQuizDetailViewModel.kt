package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.repository.QuizRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StudentQuizDetailViewModel @Inject constructor(
    private val quizRepository: QuizRepository,
) : ViewModel() {

    private val quizIdFlow = MutableStateFlow<String?>(null)
    private val _uiState = MutableStateFlow<UiState<QuizSummary>>(UiState.Loading)
    val uiState: StateFlow<UiState<QuizSummary>> = _uiState.asStateFlow()

    private var latestSubjectId: String? = null

    init {
        viewModelScope.launch {
            quizIdFlow.filterNotNull().flatMapLatest { qid ->
                quizRepository.observeQuiz(qid)
            }.collect { quiz ->
                if (quiz != null && quiz.kind == QuizKind.OPEN && quiz.status == QuizStatus.PUBLISHED) {
                    latestSubjectId = quiz.subjectId
                    _uiState.value = UiState.Content(quiz)
                } else {
                    _uiState.value = UiState.Empty
                }
            }
        }
    }

    fun configure(quizId: String) {
        if (quizIdFlow.value == quizId) return
        quizIdFlow.value = quizId
    }

    fun retry() {
        val subjectId = latestSubjectId ?: return
        viewModelScope.launch {
            try {
                quizRepository.refreshQuizzes(subjectId)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (_uiState.value !is UiState.Content) {
                    _uiState.value = if (ErrorMapper.isConnectivityError(t)) {
                        UiState.NoInternet
                    } else {
                        UiState.Error(ErrorMapper.map(t))
                    }
                }
            }
        }
    }
}
