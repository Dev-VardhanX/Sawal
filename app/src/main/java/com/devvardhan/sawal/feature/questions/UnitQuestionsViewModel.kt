package com.devvardhan.sawal.feature.questions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.domain.repository.QuestionRepository
import com.devvardhan.sawal.domain.repository.SubjectRepository
import com.devvardhan.sawal.domain.repository.UnitRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class QuestionItemUi(
    val question: Question,
    val isMine: Boolean,
    val canEditOrRemove: Boolean,
)

data class UnitQuestionsUiState(
    val subjectName: String = "",
    val unitName: String = "",
    val questionsState: UiState<List<QuestionItemUi>> = UiState.Loading,
    val isRefreshing: Boolean = false,
    val isRemoving: Boolean = false,
    val removeTarget: QuestionItemUi? = null,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
)

private data class UnitQuestionsConfig(
    val subjectId: String,
    val unitId: String,
    val viewerRole: UserRole,
    val currentUserId: String,
)

@HiltViewModel
class UnitQuestionsViewModel @Inject constructor(
    private val questionRepository: QuestionRepository,
    private val subjectRepository: SubjectRepository,
    private val unitRepository: UnitRepository,
) : ViewModel() {

    private var config: UnitQuestionsConfig? = null
    private val _uiState = MutableStateFlow(UnitQuestionsUiState())
    val uiState: StateFlow<UnitQuestionsUiState> = _uiState.asStateFlow()

    fun configure(
        subjectId: String,
        unitId: String,
        viewerRole: UserRole,
        currentUserId: String,
    ) {
        val next = UnitQuestionsConfig(subjectId, unitId, viewerRole, currentUserId)
        val isSameConfig = config == next
        config = next
        if (!isSameConfig) {
            loadHeaderNames(subjectId, unitId)
            loadQuestions(showFullLoading = true)
        }
    }

    fun refresh() {
        loadQuestions(showFullLoading = _uiState.value.questionsState !is UiState.Content)
    }

    private fun loadHeaderNames(subjectId: String, unitId: String) {
        viewModelScope.launch {
            val subject = subjectRepository.observeSubject(subjectId).firstOrNull()
            val unit = unitRepository.observeUnits(subjectId).firstOrNull()
                ?.firstOrNull { it.id == unitId }
            _uiState.update { state ->
                state.copy(
                    subjectName = subject?.name.orEmpty(),
                    unitName = unit?.name.orEmpty(),
                )
            }
        }
    }

    private fun loadQuestions(showFullLoading: Boolean) {
        val cfg = config ?: return
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    questionsState = if (showFullLoading) UiState.Loading else state.questionsState,
                    isRefreshing = !showFullLoading,
                    actionError = null,
                    actionNoInternet = false,
                )
            }
            try {
                val items = questionRepository
                    .getQuestionsForUnit(cfg.subjectId, cfg.unitId)
                    .map { q -> mapItem(q, cfg) }

                _uiState.update { state ->
                    state.copy(
                        questionsState = if (items.isEmpty()) UiState.Empty else UiState.Content(items),
                        isRefreshing = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val mapped = ErrorMapper.map(t)
                val noInternet = ErrorMapper.isConnectivityError(t)
                _uiState.update { state ->
                    if (state.questionsState is UiState.Content) {
                        state.copy(
                            isRefreshing = false,
                            actionError = mapped,
                            actionNoInternet = noInternet,
                        )
                    } else {
                        state.copy(
                            questionsState = if (noInternet) UiState.NoInternet else UiState.Error(mapped),
                            isRefreshing = false,
                        )
                    }
                }
            }
        }
    }

    fun openRemoveDialog(item: QuestionItemUi) {
        if (!item.canEditOrRemove) return
        _uiState.update {
            it.copy(removeTarget = item, actionError = null, actionNoInternet = false)
        }
    }

    fun dismissRemoveDialog() {
        _uiState.update { it.copy(removeTarget = null) }
    }

    fun confirmRemove() {
        val target = _uiState.value.removeTarget ?: return
        val cfg = config ?: return
        if (!canModifyQuestion(cfg.viewerRole, cfg.currentUserId, target.question.createdBy)) {
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRemoving = true, actionError = null, actionNoInternet = false) }
            try {
                questionRepository.removeQuestion(target.question.id)
                _uiState.update { state ->
                    val current = (state.questionsState as? UiState.Content)?.data.orEmpty()
                    val remaining = current.filterNot { it.question.id == target.question.id }
                    state.copy(
                        questionsState = if (remaining.isEmpty()) UiState.Empty else UiState.Content(remaining),
                        isRemoving = false,
                        removeTarget = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isRemoving = false,
                        removeTarget = null,
                        actionError = ErrorMapper.map(t),
                        actionNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    private fun mapItem(question: Question, cfg: UnitQuestionsConfig): QuestionItemUi =
        QuestionItemUi(
            question = question,
            isMine = question.createdBy == cfg.currentUserId,
            canEditOrRemove = canModifyQuestion(
                viewerRole = cfg.viewerRole,
                currentUserId = cfg.currentUserId,
                questionAuthorId = question.createdBy,
            ),
        )

    companion object {
        fun canModifyQuestion(
            viewerRole: UserRole,
            currentUserId: String,
            questionAuthorId: String,
        ): Boolean = when (viewerRole) {
            UserRole.ADMIN -> true
            UserRole.FACULTY -> currentUserId == questionAuthorId
            UserRole.STUDENT -> false
        }
    }
}
