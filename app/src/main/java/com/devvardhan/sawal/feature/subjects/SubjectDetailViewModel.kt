package com.devvardhan.sawal.feature.subjects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.domain.repository.AttemptRepository
import com.devvardhan.sawal.domain.repository.QuizRepository
import com.devvardhan.sawal.domain.repository.SubjectRepository
import com.devvardhan.sawal.domain.repository.UnitRepository
import com.devvardhan.sawal.domain.util.QuizRules
import com.devvardhan.sawal.domain.util.SubjectRules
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

data class QuizListItemUi(
    val quiz: QuizSummary,
    val unitName: String?,
    val canManage: Boolean,
    val displayState: QuizDisplayState = QuizDisplayState.OPEN_PUBLISHED,
    val remainingMillis: Long? = null,
)

data class SubjectDetailUiModel(
    val subject: Subject,
    val units: List<SubjectUnit>,
    val quizzes: List<QuizListItemUi>,
    val mergeTargets: List<Subject>,
    val canEditSubject: Boolean,
    val canManageUnits: Boolean,
    val canDeleteUnit: Boolean,
    val canMerge: Boolean,
)

enum class SubjectDetailTab {
    UNITS,
    QUIZZES,
}

data class SubjectDetailScreenState(
    val contentState: UiState<SubjectDetailUiModel> = UiState.Loading,
    val selectedTab: SubjectDetailTab = SubjectDetailTab.UNITS,
    val isRefreshing: Boolean = false,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
    val isMutating: Boolean = false,
    val mergedCompleted: Boolean = false,
    // Dialog states
    val renameSubjectInput: String? = null,
    val duplicateSubjectWarning: Boolean = false,
    val addUnitInput: String? = null,
    val renameUnitTarget: SubjectUnit? = null,
    val renameUnitInput: String = "",
    val duplicateUnitWarning: Boolean = false,
    val deleteUnitTarget: SubjectUnit? = null,
    val deleteQuizTarget: QuizSummary? = null,
    val isMergePickerOpen: Boolean = false,
    val mergeConfirmTarget: Subject? = null,
)

private data class DetailConfig(
    val subjectId: String,
    val viewerRole: UserRole,
    val currentUserId: String,
)

private data class DetailFlags(
    val selectedTab: SubjectDetailTab = SubjectDetailTab.UNITS,
    val hasRefreshed: Boolean = false,
    val isRefreshing: Boolean = false,
    val refreshError: UiText? = null,
    val refreshNoInternet: Boolean = false,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
    val isMutating: Boolean = false,
    val mergedCompleted: Boolean = false,
    val renameSubjectInput: String? = null,
    val addUnitInput: String? = null,
    val renameUnitTarget: SubjectUnit? = null,
    val renameUnitInput: String = "",
    val deleteUnitTarget: SubjectUnit? = null,
    val deleteQuizTarget: QuizSummary? = null,
    val isMergePickerOpen: Boolean = false,
    val mergeConfirmTarget: Subject? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubjectDetailViewModel @Inject constructor(
    private val subjectRepository: SubjectRepository,
    private val unitRepository: UnitRepository,
    private val quizRepository: QuizRepository,
    private val attemptRepository: AttemptRepository,
    private val serverClock: ServerClock,
) : ViewModel() {

    private val config = MutableStateFlow<DetailConfig?>(null)
    private val flags = MutableStateFlow(DetailFlags())
    private val clockTick = MutableStateFlow(0L)
    private val _screenState = MutableStateFlow(SubjectDetailScreenState())
    val screenState: StateFlow<SubjectDetailScreenState> = _screenState.asStateFlow()

    private var latestSubject: Subject? = null
    private var latestUnits: List<SubjectUnit> = emptyList()
    private var latestAllSubjects: List<Subject> = emptyList()

    init {
        observeDetail()
    }

    fun onClockTick() {
        clockTick.value += 1L
    }

    fun configure(subjectId: String, viewerRole: UserRole, currentUserId: String) {
        val existing = config.value
        if (existing?.subjectId == subjectId &&
            existing.viewerRole == viewerRole &&
            existing.currentUserId == currentUserId
        ) {
            return
        }
        config.value = DetailConfig(subjectId, viewerRole, currentUserId)
        refreshUnits()
    }

    private fun observeDetail() {
        viewModelScope.launch {
            config.filterNotNull().flatMapLatest { cfg ->
                val quizzesWithClock = combine(
                    quizRepository.observeQuizzes(cfg.subjectId),
                    clockTick,
                    serverClock.offsetMillis,
                ) { quizzes, _, _ -> quizzes }

                combine(
                    subjectRepository.observeSubject(cfg.subjectId),
                    unitRepository.observeUnits(cfg.subjectId),
                    quizzesWithClock,
                    subjectRepository.observeSubjects(includeArchived = cfg.viewerRole == UserRole.ADMIN),
                    flags,
                ) { subject, units, quizzes, allSubjects, fl ->
                    latestSubject = subject
                    latestUnits = units
                    latestAllSubjects = allSubjects

                    val unitNames = units.associate { it.id to it.name }
                    val nowMs = serverClock.nowMillis()
                    val visibleQuizzes = when (cfg.viewerRole) {
                        UserRole.STUDENT -> quizzes.filter { it.status == QuizStatus.PUBLISHED }
                        UserRole.FACULTY, UserRole.ADMIN -> quizzes
                    }.map { qz ->
                        val ds = QuizRules.classify(qz, nowMs)
                        val remaining = when (ds) {
                            QuizDisplayState.UPCOMING ->
                                ServerClock.parseIsoToEpochMillis(qz.startsAt)?.let { (it - nowMs).coerceAtLeast(0L) }
                            QuizDisplayState.LIVE_NOW ->
                                ServerClock.parseIsoToEpochMillis(qz.endsAt)?.let { (it - nowMs).coerceAtLeast(0L) }
                            else -> null
                        }
                        QuizListItemUi(
                            quiz = qz,
                            unitName = qz.unitId?.let { unitNames[it] },
                            canManage = QuizRules.canManageQuiz(cfg.viewerRole, cfg.currentUserId, qz.createdBy),
                            displayState = ds,
                            remainingMillis = remaining,
                        )
                    }

                    val contentState: UiState<SubjectDetailUiModel> = when {
                        subject == null && !fl.hasRefreshed && fl.isRefreshing -> UiState.Loading
                        subject == null && fl.refreshError != null -> {
                            if (fl.refreshNoInternet) UiState.NoInternet else UiState.Error(fl.refreshError)
                        }
                        subject == null -> UiState.Empty
                        else -> {
                            val isAdmin = cfg.viewerRole == UserRole.ADMIN
                            val isFaculty = cfg.viewerRole == UserRole.FACULTY
                            UiState.Content(
                                SubjectDetailUiModel(
                                    subject = subject,
                                    units = units,
                                    quizzes = visibleQuizzes,
                                    mergeTargets = allSubjects.filter { it.id != subject.id },
                                    canEditSubject = isAdmin || (isFaculty && subject.createdBy == cfg.currentUserId),
                                    canManageUnits = isFaculty || isAdmin,
                                    canDeleteUnit = isAdmin,
                                    canMerge = isAdmin,
                                ),
                            )
                        }
                    }

                    val dupSubjectWarning = if (subject != null && fl.renameSubjectInput != null) {
                        SubjectRules.hasDuplicateSubject(
                            subjects = allSubjects,
                            branch = subject.branch,
                            semester = subject.semester,
                            name = fl.renameSubjectInput,
                            excludeSubjectId = subject.id,
                        )
                    } else {
                        false
                    }

                    val unitInputToCheck = fl.addUnitInput ?: if (fl.renameUnitTarget != null) fl.renameUnitInput else null
                    val dupUnitWarning = if (unitInputToCheck != null) {
                        SubjectRules.hasDuplicateUnit(
                            units = units,
                            name = unitInputToCheck,
                            excludeUnitId = fl.renameUnitTarget?.id,
                        )
                    } else {
                        false
                    }

                    SubjectDetailScreenState(
                        contentState = contentState,
                        selectedTab = fl.selectedTab,
                        isRefreshing = fl.isRefreshing,
                        actionError = fl.actionError ?: if (subject != null) fl.refreshError else null,
                        actionNoInternet = fl.actionNoInternet || (subject != null && fl.refreshNoInternet),
                        isMutating = fl.isMutating,
                        mergedCompleted = fl.mergedCompleted,
                        renameSubjectInput = fl.renameSubjectInput,
                        duplicateSubjectWarning = dupSubjectWarning,
                        addUnitInput = fl.addUnitInput,
                        renameUnitTarget = fl.renameUnitTarget,
                        renameUnitInput = fl.renameUnitInput,
                        duplicateUnitWarning = dupUnitWarning,
                        deleteUnitTarget = fl.deleteUnitTarget,
                        deleteQuizTarget = fl.deleteQuizTarget,
                        isMergePickerOpen = fl.isMergePickerOpen,
                        mergeConfirmTarget = fl.mergeConfirmTarget,
                    )
                }
            }.collect { state ->
                _screenState.value = state
            }
        }
    }

    fun selectTab(tab: SubjectDetailTab) {
        flags.update { it.copy(selectedTab = tab) }
    }

    fun refreshUnits() {
        val subjectId = config.value?.subjectId ?: return
        viewModelScope.launch {
            flags.update { it.copy(isRefreshing = true, refreshError = null, refreshNoInternet = false) }
            try {
                serverClock.refreshFromServer { attemptRepository.getServerTime() }
                if (latestSubject == null) {
                    subjectRepository.refreshSubjects()
                }
                unitRepository.refreshUnits(subjectId)
                quizRepository.refreshQuizzes(subjectId)
                flags.update {
                    it.copy(hasRefreshed = true, isRefreshing = false, refreshError = null, refreshNoInternet = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                flags.update {
                    it.copy(
                        hasRefreshed = true,
                        isRefreshing = false,
                        refreshError = ErrorMapper.map(t),
                        refreshNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    fun openRenameSubjectDialog() {
        val current = latestSubject ?: return
        flags.update { it.copy(renameSubjectInput = current.name, actionError = null, actionNoInternet = false) }
    }

    fun onRenameSubjectInputChange(value: String) {
        flags.update { it.copy(renameSubjectInput = value, actionError = null, actionNoInternet = false) }
    }

    fun dismissRenameSubjectDialog() {
        flags.update { it.copy(renameSubjectInput = null, actionError = null, actionNoInternet = false) }
    }

    fun submitRenameSubject() {
        val subject = latestSubject ?: return
        val rawName = flags.value.renameSubjectInput ?: return
        if (SubjectRules.validateName(rawName) != null) {
            flags.update { it.copy(actionError = UiText.Resource(R.string.error_subject_name_length)) }
            return
        }
        runMutation {
            subjectRepository.renameSubject(subject.id, rawName.trim())
            flags.update { it.copy(renameSubjectInput = null) }
        }
    }

    fun toggleArchiveSubject() {
        val subject = latestSubject ?: return
        runMutation {
            subjectRepository.setSubjectArchived(subject.id, !subject.archived)
        }
    }

    fun openAddUnitDialog() {
        flags.update { it.copy(addUnitInput = "", actionError = null, actionNoInternet = false) }
    }

    fun onAddUnitInputChange(value: String) {
        flags.update { it.copy(addUnitInput = value, actionError = null, actionNoInternet = false) }
    }

    fun dismissAddUnitDialog() {
        flags.update { it.copy(addUnitInput = null, actionError = null, actionNoInternet = false) }
    }

    fun submitAddUnit() {
        val subject = latestSubject ?: return
        val rawName = flags.value.addUnitInput ?: return
        if (SubjectRules.validateName(rawName) != null) {
            flags.update { it.copy(actionError = UiText.Resource(R.string.error_unit_name_length)) }
            return
        }
        val nextPosition = (latestUnits.maxOfOrNull { it.position } ?: -1) + 1
        runMutation {
            unitRepository.createUnit(subject.id, rawName.trim(), nextPosition)
            flags.update { it.copy(addUnitInput = null) }
        }
    }

    fun openRenameUnitDialog(unit: SubjectUnit) {
        flags.update {
            it.copy(renameUnitTarget = unit, renameUnitInput = unit.name, actionError = null, actionNoInternet = false)
        }
    }

    fun onRenameUnitInputChange(value: String) {
        flags.update { it.copy(renameUnitInput = value, actionError = null, actionNoInternet = false) }
    }

    fun dismissRenameUnitDialog() {
        flags.update {
            it.copy(renameUnitTarget = null, renameUnitInput = "", actionError = null, actionNoInternet = false)
        }
    }

    fun submitRenameUnit() {
        val target = flags.value.renameUnitTarget ?: return
        val rawName = flags.value.renameUnitInput
        if (SubjectRules.validateName(rawName) != null) {
            flags.update { it.copy(actionError = UiText.Resource(R.string.error_unit_name_length)) }
            return
        }
        runMutation {
            unitRepository.renameUnit(target.id, target.subjectId, rawName.trim())
            flags.update { it.copy(renameUnitTarget = null, renameUnitInput = "") }
        }
    }

    fun moveUnitUp(unitId: String) {
        val index = latestUnits.indexOfFirst { it.id == unitId }
        if (index <= 0) return
        val reordered = latestUnits.toMutableList().apply {
            val item = removeAt(index)
            add(index - 1, item)
        }
        val subjectId = latestSubject?.id ?: return
        runMutation {
            unitRepository.reorderUnits(subjectId, reordered)
        }
    }

    fun moveUnitDown(unitId: String) {
        val index = latestUnits.indexOfFirst { it.id == unitId }
        if (index < 0 || index >= latestUnits.lastIndex) return
        val reordered = latestUnits.toMutableList().apply {
            val item = removeAt(index)
            add(index + 1, item)
        }
        val subjectId = latestSubject?.id ?: return
        runMutation {
            unitRepository.reorderUnits(subjectId, reordered)
        }
    }

    fun openDeleteUnitDialog(unit: SubjectUnit) {
        flags.update { it.copy(deleteUnitTarget = unit, actionError = null, actionNoInternet = false) }
    }

    fun dismissDeleteUnitDialog() {
        flags.update { it.copy(deleteUnitTarget = null) }
    }

    fun confirmDeleteUnit() {
        val target = flags.value.deleteUnitTarget ?: return
        runMutation {
            unitRepository.deleteUnit(target.id, target.subjectId)
            flags.update { it.copy(deleteUnitTarget = null) }
        }
    }

    fun openMergePicker() {
        flags.update { it.copy(isMergePickerOpen = true, actionError = null, actionNoInternet = false) }
    }

    fun dismissMergePicker() {
        flags.update { it.copy(isMergePickerOpen = false) }
    }

    fun selectMergeTarget(target: Subject) {
        flags.update { it.copy(isMergePickerOpen = false, mergeConfirmTarget = target) }
    }

    fun dismissMergeConfirm() {
        flags.update { it.copy(mergeConfirmTarget = null) }
    }

    fun confirmMerge() {
        val source = latestSubject ?: return
        val target = flags.value.mergeConfirmTarget ?: return
        runMutation {
            subjectRepository.mergeSubjects(source.id, target.id)
            flags.update { it.copy(mergeConfirmTarget = null, mergedCompleted = true) }
        }
    }

    fun publishQuiz(quiz: QuizSummary) {
        runMutation {
            quizRepository.setQuizStatus(quiz.id, quiz.subjectId, QuizStatus.PUBLISHED)
        }
    }

    fun archiveQuiz(quiz: QuizSummary) {
        runMutation {
            quizRepository.setQuizStatus(quiz.id, quiz.subjectId, QuizStatus.ARCHIVED)
        }
    }

    fun openDeleteQuizDialog(quiz: QuizSummary) {
        flags.update { it.copy(deleteQuizTarget = quiz, actionError = null, actionNoInternet = false) }
    }

    fun dismissDeleteQuizDialog() {
        flags.update { it.copy(deleteQuizTarget = null) }
    }

    fun confirmDeleteQuiz() {
        val target = flags.value.deleteQuizTarget ?: return
        runMutation {
            quizRepository.deleteQuiz(target.id, target.subjectId)
            flags.update { it.copy(deleteQuizTarget = null) }
        }
    }

    private fun runMutation(block: suspend () -> Unit) {
        if (flags.value.isMutating) return
        viewModelScope.launch {
            flags.update { it.copy(isMutating = true, actionError = null, actionNoInternet = false) }
            try {
                block()
                flags.update { it.copy(isMutating = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                flags.update {
                    it.copy(
                        isMutating = false,
                        actionError = ErrorMapper.map(t),
                        actionNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }
}
