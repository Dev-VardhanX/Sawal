package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.SaveQuizParams
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.repository.QuestionRepository
import com.devvardhan.sawal.domain.repository.QuizRepository
import com.devvardhan.sawal.domain.repository.UnitRepository
import com.devvardhan.sawal.domain.util.QuizRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

const val PICKER_FILTER_UNASSIGNED = "__unassigned__"

data class UnitQuestionGroup(
    val unitId: String?,
    val unitName: String?,
    val questions: List<Question>,
)

data class QuizBuilderUiState(
    val isInitialLoading: Boolean = true,
    val loadError: UiText? = null,
    val loadNoInternet: Boolean = false,
    val subjectId: String = "",
    val currentUserId: String = "",
    val editingQuizId: String? = null,
    val editingStatus: QuizStatus? = null,
    val hasAttempts: Boolean = false,
    val title: String = "",
    val selectedQuizUnitId: String? = null,
    val shuffleQuestions: Boolean = false,
    val shuffleOptions: Boolean = false,
    val maxAttemptsInput: String = "",
    val units: List<SubjectUnit> = emptyList(),
    val bankQuestions: List<Question> = emptyList(),
    val pickerSearchQuery: String = "",
    val pickerUnitFilterId: String? = null,
    val selectedQuestionIds: List<String> = emptyList(),
    val isSaving: Boolean = false,
    val errorMessage: UiText? = null,
    val isNoInternet: Boolean = false,
    val validationErrors: List<QuizRules.ValidationError> = emptyList(),
) {
    val isEditing: Boolean
        get() = editingQuizId != null

    val isQuestionSetLocked: Boolean
        get() = hasAttempts

    val showPublishedLockNotice: Boolean
        get() = editingStatus == QuizStatus.PUBLISHED && !hasAttempts

    val parsedMaxAttempts: Int?
        get() = QuizRules.parseMaxAttempts(maxAttemptsInput)
            ?.takeIf { it >= QuizRules.MIN_MAX_ATTEMPTS }

    val selectedQuestions: List<Question>
        get() {
            val byId = bankQuestions.associateBy { it.id }
            return selectedQuestionIds.mapNotNull { byId[it] }
        }

    val groupedBankSections: List<UnitQuestionGroup>
        get() {
            val query = pickerSearchQuery.trim().lowercase()
            val filteredByUnit = when (pickerUnitFilterId) {
                null -> bankQuestions
                PICKER_FILTER_UNASSIGNED -> bankQuestions.filter { it.unitId == null }
                else -> bankQuestions.filter { it.unitId == pickerUnitFilterId }
            }
            val filtered = if (query.isEmpty()) {
                filteredByUnit
            } else {
                filteredByUnit.filter { q ->
                    q.body.orEmpty().lowercase().contains(query) ||
                        q.options.any { opt -> opt.body.orEmpty().lowercase().contains(query) }
                }
            }

            val byUnitId = filtered.groupBy { it.unitId }
            val result = mutableListOf<UnitQuestionGroup>()
            units.sortedBy { it.position }.forEach { unit ->
                val unitQuestions = byUnitId[unit.id].orEmpty()
                if (unitQuestions.isNotEmpty()) {
                    result += UnitQuestionGroup(
                        unitId = unit.id,
                        unitName = unit.name,
                        questions = unitQuestions,
                    )
                }
            }
            val knownUnitIds = units.map { it.id }.toSet()
            val unassigned = filtered.filter { it.unitId == null || it.unitId !in knownUnitIds }
            if (unassigned.isNotEmpty()) {
                result += UnitQuestionGroup(
                    unitId = null,
                    unitName = null,
                    questions = unassigned,
                )
            }
            return result
        }
}

sealed interface QuizBuilderEvent {
    data object NavigateBackWithRefresh : QuizBuilderEvent
}

@HiltViewModel
class QuizBuilderViewModel @Inject constructor(
    private val quizRepository: QuizRepository,
    private val questionRepository: QuestionRepository,
    private val unitRepository: UnitRepository,
) : ViewModel() {

    private var configured = false
    private val _uiState = MutableStateFlow(QuizBuilderUiState())
    val uiState: StateFlow<QuizBuilderUiState> = _uiState.asStateFlow()

    private val _events = Channel<QuizBuilderEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun configure(subjectId: String, quizId: String?, currentUserId: String) {
        if (configured) return
        configured = true
        _uiState.update {
            it.copy(
                subjectId = subjectId,
                editingQuizId = quizId,
                currentUserId = currentUserId,
            )
        }
        loadInitialData()
    }

    fun retryLoad() {
        loadInitialData()
    }

    private fun loadInitialData() {
        val stateSnapshot = _uiState.value
        val subjectId = stateSnapshot.subjectId
        val quizId = stateSnapshot.editingQuizId
        if (subjectId.isBlank()) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(isInitialLoading = true, loadError = null, loadNoInternet = false)
            }
            try {
                val cachedUnits = unitRepository.observeUnits(subjectId).firstOrNull().orEmpty()
                val units = if (cachedUnits.isNotEmpty()) {
                    cachedUnits
                } else {
                    unitRepository.refreshUnits(subjectId)
                    unitRepository.observeUnits(subjectId).firstOrNull().orEmpty()
                }
                val bankQuestions = questionRepository.getQuestionsForSubject(subjectId)

                if (quizId != null) {
                    val detail = quizRepository.getQuizForEdit(quizId)
                    val qz = detail.quiz
                    _uiState.update { state ->
                        state.copy(
                            isInitialLoading = false,
                            units = units,
                            bankQuestions = bankQuestions,
                            editingQuizId = qz.id,
                            editingStatus = qz.status,
                            hasAttempts = detail.hasAttempts,
                            title = qz.title,
                            selectedQuizUnitId = qz.unitId,
                            shuffleQuestions = qz.shuffleQuestions,
                            shuffleOptions = qz.shuffleOptions,
                            maxAttemptsInput = qz.maxAttempts?.toString().orEmpty(),
                            selectedQuestionIds = detail.questionIds,
                        )
                    }
                } else {
                    _uiState.update { state ->
                        state.copy(
                            isInitialLoading = false,
                            units = units,
                            bankQuestions = bankQuestions,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isInitialLoading = false,
                        loadError = ErrorMapper.map(t),
                        loadNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    fun onTitleChange(value: String) {
        _uiState.update {
            it.copy(title = value, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onQuizUnitSelected(unitId: String?) {
        _uiState.update { it.copy(selectedQuizUnitId = unitId, errorMessage = null) }
    }

    fun onShuffleQuestionsChange(enabled: Boolean) {
        _uiState.update { it.copy(shuffleQuestions = enabled) }
    }

    fun onShuffleOptionsChange(enabled: Boolean) {
        _uiState.update { it.copy(shuffleOptions = enabled) }
    }

    fun onMaxAttemptsChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }
        _uiState.update {
            it.copy(maxAttemptsInput = digitsOnly, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onPickerSearchChange(query: String) {
        _uiState.update { it.copy(pickerSearchQuery = query) }
    }

    fun onPickerUnitFilterSelected(filterUnitId: String?) {
        _uiState.update { it.copy(pickerUnitFilterId = filterUnitId) }
    }

    fun onToggleQuestion(questionId: String) {
        _uiState.update { state ->
            if (state.hasAttempts) return@update state
            val updated = if (questionId in state.selectedQuestionIds) {
                state.selectedQuestionIds - questionId
            } else {
                if (state.selectedQuestionIds.size >= QuizRules.MAX_QUESTIONS) {
                    return@update state.copy(
                        errorMessage = UiText.Resource(QuizRules.InvalidQuestionCount.messageRes),
                    )
                }
                state.selectedQuestionIds + questionId
            }
            state.copy(
                selectedQuestionIds = updated,
                errorMessage = null,
                validationErrors = emptyList(),
            )
        }
    }

    fun onMoveSelectedUp(questionId: String) {
        _uiState.update { state ->
            if (state.hasAttempts) return@update state
            val idx = state.selectedQuestionIds.indexOf(questionId)
            if (idx <= 0) return@update state
            val mutable = state.selectedQuestionIds.toMutableList().apply {
                val item = removeAt(idx)
                add(idx - 1, item)
            }
            state.copy(selectedQuestionIds = mutable)
        }
    }

    fun onMoveSelectedDown(questionId: String) {
        _uiState.update { state ->
            if (state.hasAttempts) return@update state
            val idx = state.selectedQuestionIds.indexOf(questionId)
            if (idx < 0 || idx >= state.selectedQuestionIds.lastIndex) return@update state
            val mutable = state.selectedQuestionIds.toMutableList().apply {
                val item = removeAt(idx)
                add(idx + 1, item)
            }
            state.copy(selectedQuestionIds = mutable)
        }
    }

    fun onRemoveSelected(questionId: String) {
        _uiState.update { state ->
            if (state.hasAttempts) return@update state
            state.copy(
                selectedQuestionIds = state.selectedQuestionIds - questionId,
                errorMessage = null,
                validationErrors = emptyList(),
            )
        }
    }

    fun onSave(publish: Boolean) {
        val snapshot = _uiState.value
        if (snapshot.isSaving) return

        val errors = QuizRules.validate(
            title = snapshot.title,
            maxAttemptsRaw = snapshot.maxAttemptsInput,
            questionIds = snapshot.selectedQuestionIds,
        )
        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    validationErrors = errors,
                    errorMessage = UiText.Resource(errors.first().messageRes),
                )
            }
            return
        }

        val params = SaveQuizParams(
            title = QuizRules.normalizeTitle(snapshot.title),
            subjectId = snapshot.subjectId,
            unitId = snapshot.selectedQuizUnitId,
            shuffleQuestions = snapshot.shuffleQuestions,
            shuffleOptions = snapshot.shuffleOptions,
            maxAttempts = QuizRules.parseMaxAttempts(snapshot.maxAttemptsInput),
            questionIds = snapshot.selectedQuestionIds,
        )

        viewModelScope.launch {
            _uiState.update {
                it.copy(isSaving = true, errorMessage = null, isNoInternet = false, validationErrors = emptyList())
            }
            try {
                val editId = snapshot.editingQuizId
                val saved = if (editId == null) {
                    quizRepository.createQuiz(params)
                } else {
                    quizRepository.updateQuiz(editId, params)
                }

                if (publish && saved.quiz.status != QuizStatus.PUBLISHED) {
                    quizRepository.setQuizStatus(
                        quizId = saved.quiz.id,
                        subjectId = snapshot.subjectId,
                        status = QuizStatus.PUBLISHED,
                    )
                }

                _uiState.update { it.copy(isSaving = false) }
                _events.send(QuizBuilderEvent.NavigateBackWithRefresh)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = ErrorMapper.map(t),
                        isNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }
}
