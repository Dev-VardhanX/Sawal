package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.model.AttemptReviewHeader
import com.devvardhan.sawal.domain.model.ReviewQuestion
import com.devvardhan.sawal.domain.repository.AttemptRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AttemptReviewUiModel(
    val attempt: AttemptReviewHeader,
    val orderedQuestions: List<ReviewQuestion>,
    val showAll: Boolean,
) {
    val visibleQuestions: List<ReviewQuestion>
        get() = if (showAll) orderedQuestions else orderedQuestions.filter { !it.isCorrect }
}

@HiltViewModel
class AttemptReviewViewModel @Inject constructor(
    private val attemptRepository: AttemptRepository,
) : ViewModel() {

    private var loadedAttemptId: String? = null
    private var showAll: Boolean = false
    private val _uiState = MutableStateFlow<UiState<AttemptReviewUiModel>>(UiState.Loading)
    val uiState: StateFlow<UiState<AttemptReviewUiModel>> = _uiState.asStateFlow()

    fun configure(attemptId: String) {
        if (loadedAttemptId == attemptId) return
        loadedAttemptId = attemptId
        load()
    }

    fun load() {
        val attemptId = loadedAttemptId ?: return
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            try {
                val review = attemptRepository.review(attemptId)
                val ordered = orderWrongAndSkippedFirst(review.questions)
                if (ordered.isEmpty()) {
                    _uiState.value = UiState.Empty
                } else {
                    _uiState.value = UiState.Content(
                        AttemptReviewUiModel(
                            attempt = review.attempt,
                            orderedQuestions = ordered,
                            showAll = showAll,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.value = if (ErrorMapper.isConnectivityError(t)) {
                    UiState.NoInternet
                } else {
                    UiState.Error(ErrorMapper.map(t))
                }
            }
        }
    }

    fun setShowAll(value: Boolean) {
        showAll = value
        _uiState.update { state ->
            val current = (state as? UiState.Content)?.data ?: return@update state
            UiState.Content(current.copy(showAll = value))
        }
    }

    companion object {
        /**
         * Orders wrong & skipped questions first, followed by correct questions,
         * preserving the saved attempt position order within each group.
         */
        fun orderWrongAndSkippedFirst(questions: List<ReviewQuestion>): List<ReviewQuestion> =
            questions.sortedWith(
                compareBy<ReviewQuestion> { question ->
                    when {
                        !question.isCorrect && question.selectedOptionIds.isNotEmpty() -> 0
                        question.selectedOptionIds.isEmpty() -> 1
                        else -> 2
                    }
                }.thenBy { it.position },
            )
    }
}
