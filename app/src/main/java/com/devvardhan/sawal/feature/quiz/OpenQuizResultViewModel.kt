package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptReview
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.ShareCardInput
import com.devvardhan.sawal.domain.repository.AttemptRepository
import com.devvardhan.sawal.domain.repository.ProfileRepository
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
import kotlin.math.roundToInt

data class OpenQuizResultUiModel(
    val quizId: String,
    val attemptId: String,
    val quizTitle: String,
    val score: Int,
    val total: Int,
    val percentage: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val unansweredCount: Int,
    val canRetake: Boolean,
    val shareCardInput: ShareCardInput? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OpenQuizResultViewModel @Inject constructor(
    private val attemptRepository: AttemptRepository,
    private val quizRepository: QuizRepository,
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private data class ResultIds(val quizId: String, val attemptId: String)

    private val idsFlow = MutableStateFlow<ResultIds?>(null)
    private val reviewFlow = MutableStateFlow<AttemptReview?>(null)
    private val loadFlags = MutableStateFlow(LoadFlags())
    private val _uiState = MutableStateFlow<UiState<OpenQuizResultUiModel>>(UiState.Loading)
    val uiState: StateFlow<UiState<OpenQuizResultUiModel>> = _uiState.asStateFlow()

    private data class LoadFlags(
        val isLoading: Boolean = true,
        val error: UiText? = null,
        val noInternet: Boolean = false,
    )

    init {
        viewModelScope.launch {
            idsFlow.filterNotNull().flatMapLatest { ids ->
                combine(
                    reviewFlow,
                    quizRepository.observeQuiz(ids.quizId),
                    attemptRepository.observeHistory(ids.quizId),
                    profileRepository.currentProfile,
                    loadFlags,
                ) { review, quiz, history, profile, flags ->
                    when {
                        flags.isLoading && review == null -> UiState.Loading
                        review == null && flags.error != null -> {
                            if (flags.noInternet) UiState.NoInternet else UiState.Error(flags.error)
                        }
                        review == null -> UiState.Empty
                        else -> {
                            val header = review.attempt
                            val unanswered = review.questions.count { it.selectedOptionIds.isEmpty() }
                            val wrong = review.questions.count { !it.isCorrect && it.selectedOptionIds.isNotEmpty() }
                            val percentage = if (header.total > 0) {
                                ((header.score * 100.0) / header.total).roundToInt()
                            } else {
                                0
                            }
                            val canRetake = quiz != null &&
                                quiz.status == QuizStatus.PUBLISHED &&
                                (quiz.maxAttempts == null || history.size < quiz.maxAttempts)
                            val shareInput = if (header.status != AttemptStatus.IN_PROGRESS) {
                                ShareCardInput(
                                    attemptId = ids.attemptId,
                                    quizTitle = header.quizTitle,
                                    subjectName = header.subjectName,
                                    score = header.score,
                                    total = header.total,
                                    quizKind = QuizKind.OPEN,
                                    status = header.status,
                                    isReplay = header.isReplay,
                                    countsForLeaderboard = false,
                                    leaderboardVisibility = LeaderboardVisibility.NAMES,
                                    rank = null,
                                    rankedTotal = null,
                                    answersUnlocked = true,
                                    studentName = profile?.name,
                                    showMyName = true,
                                )
                            } else {
                                null
                            }

                            UiState.Content(
                                OpenQuizResultUiModel(
                                    quizId = ids.quizId,
                                    attemptId = ids.attemptId,
                                    quizTitle = header.quizTitle,
                                    score = header.score,
                                    total = header.total,
                                    percentage = percentage,
                                    correctCount = header.score,
                                    wrongCount = wrong,
                                    unansweredCount = unanswered,
                                    canRetake = canRetake,
                                    shareCardInput = shareInput,
                                ),
                            )
                        }
                    }
                }
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun configure(quizId: String, attemptId: String) {
        val next = ResultIds(quizId, attemptId)
        if (idsFlow.value == next) return
        idsFlow.value = next
        load()
    }

    fun load() {
        val ids = idsFlow.value ?: return
        viewModelScope.launch {
            loadFlags.update { LoadFlags(isLoading = true) }
            try {
                val review = attemptRepository.review(ids.attemptId)
                reviewFlow.value = review
                runCatching { attemptRepository.refreshHistory(ids.quizId) }
                loadFlags.update { LoadFlags(isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                loadFlags.update {
                    LoadFlags(
                        isLoading = false,
                        error = ErrorMapper.map(t),
                        noInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }
}
