package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.SaveQuizParams
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.repository.AttemptRepository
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
import java.time.LocalDate
import java.time.LocalTime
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
    val isLiveStartedAtLoad: Boolean = false,
    val kind: QuizKind = QuizKind.OPEN,
    val title: String = "",
    val selectedQuizUnitId: String? = null,
    val shuffleQuestions: Boolean = false,
    val shuffleOptions: Boolean = false,
    val maxAttemptsInput: String = "",
    val initialStartsAtMillis: Long? = null,
    val startsAtMillis: Long? = null,
    val endsAtMillis: Long? = null,
    val totalTimeMinutesInput: String = "15",
    val defaultQuestionTimeSecInput: String = "",
    val maxViolationsInput: String = QuizRules.DEFAULT_MAX_VIOLATIONS.toString(),
    val graceMinutesInput: String = QuizRules.DEFAULT_GRACE_MINUTES.toString(),
    val leaderboardVisibility: LeaderboardVisibility = LeaderboardVisibility.NAMES,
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

    val isLiveScheduleAndQuestionsLocked: Boolean
        get() = isEditing && kind == QuizKind.LIVE && (hasAttempts || isLiveStartedAtLoad)

    val isQuestionSetLocked: Boolean
        get() = hasAttempts || isLiveScheduleAndQuestionsLocked

    val showPublishedLockNotice: Boolean
        get() = editingStatus == QuizStatus.PUBLISHED && !hasAttempts && !isLiveScheduleAndQuestionsLocked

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
    private val attemptRepository: AttemptRepository,
    private val serverClock: ServerClock,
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
                serverClock.refreshFromServer { attemptRepository.getServerTime() }
                val cachedUnits = unitRepository.observeUnits(subjectId).firstOrNull().orEmpty()
                val units = if (cachedUnits.isNotEmpty()) {
                    cachedUnits
                } else {
                    unitRepository.refreshUnits(subjectId)
                    unitRepository.observeUnits(subjectId).firstOrNull().orEmpty()
                }
                val bankQuestions = questionRepository.getQuestionsForSubject(subjectId)
                val nowMs = serverClock.nowMillis()

                if (quizId != null) {
                    val detail = quizRepository.getQuizForEdit(quizId)
                    val qz = detail.quiz
                    val startMs = ServerClock.parseIsoToEpochMillis(qz.startsAt)
                    val endMs = ServerClock.parseIsoToEpochMillis(qz.endsAt)
                    val started = qz.kind == QuizKind.LIVE && startMs != null && nowMs >= startMs

                    _uiState.update { state ->
                        state.copy(
                            isInitialLoading = false,
                            units = units,
                            bankQuestions = bankQuestions,
                            editingQuizId = qz.id,
                            editingStatus = qz.status,
                            hasAttempts = detail.hasAttempts,
                            isLiveStartedAtLoad = started,
                            kind = qz.kind,
                            title = qz.title,
                            selectedQuizUnitId = qz.unitId,
                            shuffleQuestions = qz.shuffleQuestions,
                            shuffleOptions = qz.shuffleOptions,
                            maxAttemptsInput = qz.maxAttempts?.toString().orEmpty(),
                            initialStartsAtMillis = startMs,
                            startsAtMillis = startMs,
                            endsAtMillis = endMs,
                            totalTimeMinutesInput = qz.totalTimeSec?.div(60)?.toString().orEmpty(),
                            defaultQuestionTimeSecInput = qz.defaultTimePerQuestionSec?.toString().orEmpty(),
                            maxViolationsInput = (qz.maxViolations ?: QuizRules.DEFAULT_MAX_VIOLATIONS).toString(),
                            graceMinutesInput = qz.graceMinutes.toString(),
                            leaderboardVisibility = qz.leaderboardVisibility,
                            selectedQuestionIds = detail.questionIds,
                        )
                    }
                } else {
                    val roundedStart = roundUpNextMinute(nowMs + DEFAULT_START_OFFSET_MS)
                    val defaultEnd = roundedStart + DEFAULT_WINDOW_MS
                    _uiState.update { state ->
                        state.copy(
                            isInitialLoading = false,
                            units = units,
                            bankQuestions = bankQuestions,
                            startsAtMillis = roundedStart,
                            endsAtMillis = defaultEnd,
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

    fun onKindSelected(kind: QuizKind) {
        _uiState.update { state ->
            if (state.isEditing) return@update state
            val nowMs = serverClock.nowMillis()
            val start = state.startsAtMillis ?: roundUpNextMinute(nowMs + DEFAULT_START_OFFSET_MS)
            val end = state.endsAtMillis ?: (start + DEFAULT_WINDOW_MS)
            state.copy(
                kind = kind,
                startsAtMillis = start,
                endsAtMillis = end,
                errorMessage = null,
                validationErrors = emptyList(),
            )
        }
    }

    fun onTitleChange(value: String) {
        _uiState.update {
            it.copy(title = value, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onQuizUnitSelected(unitId: String?) {
        _uiState.update {
            if (it.isLiveScheduleAndQuestionsLocked) return@update it
            it.copy(selectedQuizUnitId = unitId, errorMessage = null)
        }
    }

    fun onShuffleQuestionsChange(enabled: Boolean) {
        _uiState.update {
            if (it.isLiveScheduleAndQuestionsLocked) return@update it
            it.copy(shuffleQuestions = enabled)
        }
    }

    fun onShuffleOptionsChange(enabled: Boolean) {
        _uiState.update {
            if (it.isLiveScheduleAndQuestionsLocked) return@update it
            it.copy(shuffleOptions = enabled)
        }
    }

    fun onMaxAttemptsChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }
        _uiState.update {
            it.copy(maxAttemptsInput = digitsOnly, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onStartDatePicked(date: LocalDate) {
        _uiState.update { state ->
            if (state.isLiveScheduleAndQuestionsLocked) return@update state
            val currentTime = state.startsAtMillis?.let { CountdownFormatter.toLocalTime(it) }
                ?: CountdownFormatter.toLocalTime(serverClock.nowMillis() + DEFAULT_START_OFFSET_MS)
            val updatedMs = CountdownFormatter.combineLocalToUtcMillis(date, currentTime)
            state.copy(startsAtMillis = updatedMs, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onStartTimePicked(time: LocalTime) {
        _uiState.update { state ->
            if (state.isLiveScheduleAndQuestionsLocked) return@update state
            val currentDate = state.startsAtMillis?.let { CountdownFormatter.toLocalDate(it) }
                ?: CountdownFormatter.toLocalDate(serverClock.nowMillis())
            val updatedMs = CountdownFormatter.combineLocalToUtcMillis(currentDate, time.withSecond(0).withNano(0))
            state.copy(startsAtMillis = updatedMs, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onEndDatePicked(date: LocalDate) {
        _uiState.update { state ->
            if (state.isLiveScheduleAndQuestionsLocked) return@update state
            val currentTime = state.endsAtMillis?.let { CountdownFormatter.toLocalTime(it) }
                ?: CountdownFormatter.toLocalTime((state.startsAtMillis ?: serverClock.nowMillis()) + DEFAULT_WINDOW_MS)
            val updatedMs = CountdownFormatter.combineLocalToUtcMillis(date, currentTime)
            state.copy(endsAtMillis = updatedMs, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onEndTimePicked(time: LocalTime) {
        _uiState.update { state ->
            if (state.isLiveScheduleAndQuestionsLocked) return@update state
            val currentDate = state.endsAtMillis?.let { CountdownFormatter.toLocalDate(it) }
                ?: CountdownFormatter.toLocalDate((state.startsAtMillis ?: serverClock.nowMillis()) + DEFAULT_WINDOW_MS)
            val updatedMs = CountdownFormatter.combineLocalToUtcMillis(currentDate, time.withSecond(0).withNano(0))
            state.copy(endsAtMillis = updatedMs, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onTotalTimeMinutesChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }
        _uiState.update {
            if (it.isLiveScheduleAndQuestionsLocked) return@update it
            it.copy(totalTimeMinutesInput = digitsOnly, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onDefaultQuestionTimeSecChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }
        _uiState.update {
            if (it.isLiveScheduleAndQuestionsLocked) return@update it
            it.copy(defaultQuestionTimeSecInput = digitsOnly, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onMaxViolationsChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }
        _uiState.update {
            if (it.isLiveScheduleAndQuestionsLocked) return@update it
            it.copy(maxViolationsInput = digitsOnly, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onGraceMinutesChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }
        _uiState.update {
            if (it.isLiveScheduleAndQuestionsLocked) return@update it
            it.copy(graceMinutesInput = digitsOnly, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onLeaderboardVisibilitySelected(visibility: LeaderboardVisibility) {
        _uiState.update {
            it.copy(leaderboardVisibility = visibility, errorMessage = null, validationErrors = emptyList())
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
            if (state.isQuestionSetLocked) return@update state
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
            if (state.isQuestionSetLocked) return@update state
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
            if (state.isQuestionSetLocked) return@update state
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
            if (state.isQuestionSetLocked) return@update state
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

        val nowMs = serverClock.nowMillis()
        val errors = if (snapshot.kind == QuizKind.LIVE) {
            if (snapshot.isLiveScheduleAndQuestionsLocked) {
                QuizRules.validate(
                    title = snapshot.title,
                    maxAttemptsRaw = "",
                    questionIds = snapshot.selectedQuestionIds,
                )
            } else {
                val requireFutureStart = !snapshot.isEditing ||
                    snapshot.startsAtMillis != snapshot.initialStartsAtMillis
                QuizRules.validateLive(
                    title = snapshot.title,
                    questionIds = snapshot.selectedQuestionIds,
                    selectedQuestions = snapshot.selectedQuestions,
                    startsAtMillis = snapshot.startsAtMillis,
                    endsAtMillis = snapshot.endsAtMillis,
                    totalTimeMinutesRaw = snapshot.totalTimeMinutesInput,
                    defaultQuestionTimeSecRaw = snapshot.defaultQuestionTimeSecInput,
                    maxViolationsRaw = snapshot.maxViolationsInput,
                    graceMinutesRaw = snapshot.graceMinutesInput,
                    requireFutureStart = requireFutureStart,
                    nowMillis = nowMs,
                )
            }
        } else {
            QuizRules.validate(
                title = snapshot.title,
                maxAttemptsRaw = snapshot.maxAttemptsInput,
                questionIds = snapshot.selectedQuestionIds,
            )
        }

        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    validationErrors = errors,
                    errorMessage = UiText.Resource(errors.first().messageRes),
                )
            }
            return
        }

        val isLive = snapshot.kind == QuizKind.LIVE
        val params = if (isLive) {
            SaveQuizParams(
                title = QuizRules.normalizeTitle(snapshot.title),
                subjectId = snapshot.subjectId,
                unitId = snapshot.selectedQuizUnitId,
                shuffleQuestions = snapshot.shuffleQuestions,
                shuffleOptions = snapshot.shuffleOptions,
                maxAttempts = null,
                questionIds = snapshot.selectedQuestionIds,
                kind = QuizKind.LIVE,
                startsAt = snapshot.startsAtMillis?.let { CountdownFormatter.formatUtcIso(it) },
                endsAt = snapshot.endsAtMillis?.let { CountdownFormatter.formatUtcIso(it) },
                totalTimeSec = QuizRules.parseOptionalInt(snapshot.totalTimeMinutesInput)?.times(60),
                defaultTimePerQuestionSec = QuizRules.parseOptionalInt(snapshot.defaultQuestionTimeSecInput),
                maxViolations = QuizRules.parseOptionalInt(snapshot.maxViolationsInput)
                    ?: QuizRules.DEFAULT_MAX_VIOLATIONS,
                graceMinutes = QuizRules.parseOptionalInt(snapshot.graceMinutesInput)
                    ?: QuizRules.DEFAULT_GRACE_MINUTES,
                leaderboardVisibility = snapshot.leaderboardVisibility,
            )
        } else {
            SaveQuizParams(
                title = QuizRules.normalizeTitle(snapshot.title),
                subjectId = snapshot.subjectId,
                unitId = snapshot.selectedQuizUnitId,
                shuffleQuestions = snapshot.shuffleQuestions,
                shuffleOptions = snapshot.shuffleOptions,
                maxAttempts = QuizRules.parseMaxAttempts(snapshot.maxAttemptsInput),
                questionIds = snapshot.selectedQuestionIds,
                kind = QuizKind.OPEN,
            )
        }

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

    private companion object {
        const val DEFAULT_START_OFFSET_MS = 5 * 60_000L
        const val DEFAULT_WINDOW_MS = 20 * 60_000L

        fun roundUpNextMinute(epochMs: Long): Long =
            ((epochMs + 59_999L) / 60_000L) * 60_000L
    }
}
