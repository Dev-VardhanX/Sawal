package com.devvardhan.sawal.feature.subjects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.domain.repository.AttemptRepository
import com.devvardhan.sawal.domain.repository.QuizRepository
import com.devvardhan.sawal.domain.repository.SubjectRepository
import com.devvardhan.sawal.domain.util.QuizRules
import com.devvardhan.sawal.domain.util.SubjectRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeLiveQuizUi(
    val quiz: QuizSummary,
    val subjectName: String?,
    val displayState: QuizDisplayState,
    val remainingMillis: Long,
)

data class SubjectsContentModel(
    val subjects: List<Subject>,
    val availableBranches: List<String>,
    val selectedSemester: Int?,
    val selectedBranch: String?,
    val showArchived: Boolean,
    val liveNowQuizzes: List<HomeLiveQuizUi> = emptyList(),
    val upcomingQuizzes: List<HomeLiveQuizUi> = emptyList(),
)

data class CreateSubjectFormState(
    val isOpen: Boolean = false,
    val semester: Int = 1,
    val branch: String = "",
    val isNewBranch: Boolean = false,
    val name: String = "",
    val duplicateWarning: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: UiText? = null,
    val isNoInternet: Boolean = false,
)

data class SubjectsScreenState(
    val listState: UiState<SubjectsContentModel> = UiState.Loading,
    val isRefreshing: Boolean = false,
    val refreshError: UiText? = null,
    val refreshNoInternet: Boolean = false,
    val createForm: CreateSubjectFormState = CreateSubjectFormState(),
)

private data class FilterSelection(
    val selectedSemester: Int? = null,
    val selectedBranch: String? = null,
    val showArchived: Boolean = false,
    val userTouchedBranch: Boolean = false,
    val studentBranch: String? = null,
    val role: UserRole = UserRole.STUDENT,
)

private data class RefreshStatus(
    val hasCompletedInitialLoad: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: UiText? = null,
    val isNoInternet: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubjectsViewModel @Inject constructor(
    private val subjectRepository: SubjectRepository,
    private val quizRepository: QuizRepository,
    private val attemptRepository: AttemptRepository,
    private val serverClock: ServerClock,
) : ViewModel() {

    private val filterSelection = MutableStateFlow(FilterSelection())
    private val refreshStatus = MutableStateFlow(RefreshStatus())
    private val _createForm = MutableStateFlow(CreateSubjectFormState())
    private val clockTick = MutableStateFlow(0L)
    private val _screenState = MutableStateFlow(SubjectsScreenState())
    val screenState: StateFlow<SubjectsScreenState> = _screenState.asStateFlow()

    private var configuredForUserId: String? = null
    private var latestAllSubjects: List<Subject> = emptyList()

    init {
        observeCachedAndFilters()
    }

    fun configure(profile: UserProfile) {
        if (configuredForUserId == profile.id && filterSelection.value.role == profile.role) {
            return
        }
        configuredForUserId = profile.id
        val initialSemester = if (profile.role == UserRole.STUDENT) {
            SubjectRules.defaultSemesterForYear(profile.year)
        } else {
            null
        }
        filterSelection.value = FilterSelection(
            selectedSemester = initialSemester,
            selectedBranch = null,
            showArchived = false,
            userTouchedBranch = false,
            studentBranch = profile.branch,
            role = profile.role,
        )
        refresh()
    }

    fun onClockTick() {
        clockTick.value += 1L
    }

    private fun observeCachedAndFilters() {
        viewModelScope.launch {
            val subjectsFlow = filterSelection.flatMapLatest { filter ->
                subjectRepository.observeSubjects(
                    includeArchived = filter.role == UserRole.ADMIN && filter.showArchived,
                )
            }
            val liveQuizzesFlow = combine(
                quizRepository.observePublishedLiveQuizzes(),
                clockTick,
                serverClock.offsetMillis,
            ) { liveQuizzes, _, _ ->
                liveQuizzes
            }

            combine(
                subjectsFlow,
                filterSelection,
                refreshStatus,
                _createForm,
                liveQuizzesFlow,
            ) { subjects, filter, refresh, form, liveQuizzes ->
                latestAllSubjects = subjects
                val branches = subjects
                    .map { it.branch }
                    .distinctBy { it.lowercase() }
                    .sortedBy { it.lowercase() }

                val effectiveBranch = if (!filter.userTouchedBranch && filter.role == UserRole.STUDENT) {
                    SubjectRules.defaultBranchForStudent(filter.studentBranch, branches)
                } else {
                    filter.selectedBranch
                }

                val filtered = subjects.filter { subject ->
                    val semMatches = filter.selectedSemester == null || subject.semester == filter.selectedSemester
                    val branchMatches = effectiveBranch == null ||
                        subject.branch.equals(effectiveBranch, ignoreCase = true)
                    semMatches && branchMatches
                }

                val subjectNameById = subjects.associate { it.id to it.name }
                val nowMs = serverClock.nowMillis()
                val liveNow = mutableListOf<HomeLiveQuizUi>()
                val upcoming = mutableListOf<HomeLiveQuizUi>()

                if (filter.role == UserRole.STUDENT) {
                    liveQuizzes.forEach { qz ->
                        when (val ds = QuizRules.classify(qz, nowMs)) {
                            QuizDisplayState.LIVE_NOW -> {
                                val endMs = ServerClock.parseIsoToEpochMillis(qz.endsAt) ?: nowMs
                                liveNow += HomeLiveQuizUi(
                                    quiz = qz,
                                    subjectName = subjectNameById[qz.subjectId],
                                    displayState = ds,
                                    remainingMillis = (endMs - nowMs).coerceAtLeast(0L),
                                )
                            }
                            QuizDisplayState.UPCOMING -> {
                                val startMs = ServerClock.parseIsoToEpochMillis(qz.startsAt) ?: nowMs
                                upcoming += HomeLiveQuizUi(
                                    quiz = qz,
                                    subjectName = subjectNameById[qz.subjectId],
                                    displayState = ds,
                                    remainingMillis = (startMs - nowMs).coerceAtLeast(0L),
                                )
                            }
                            else -> Unit
                        }
                    }
                }

                val contentModel = SubjectsContentModel(
                    subjects = filtered,
                    availableBranches = branches,
                    selectedSemester = filter.selectedSemester,
                    selectedBranch = effectiveBranch,
                    showArchived = filter.showArchived,
                    liveNowQuizzes = liveNow,
                    upcomingQuizzes = upcoming,
                )

                val hasAnyContent = filtered.isNotEmpty() || liveNow.isNotEmpty() || upcoming.isNotEmpty()
                val listState: UiState<SubjectsContentModel> = when {
                    subjects.isEmpty() && !refresh.hasCompletedInitialLoad && refresh.isRefreshing -> UiState.Loading
                    subjects.isEmpty() && refresh.error != null -> {
                        if (refresh.isNoInternet) UiState.NoInternet else UiState.Error(refresh.error)
                    }
                    !hasAnyContent -> UiState.Empty
                    else -> UiState.Content(contentModel)
                }

                val nonBlockingError = if (subjects.isNotEmpty()) refresh.error else null
                val nonBlockingNoInternet = if (subjects.isNotEmpty()) refresh.isNoInternet else false

                SubjectsScreenState(
                    listState = listState,
                    isRefreshing = refresh.isRefreshing,
                    refreshError = nonBlockingError,
                    refreshNoInternet = nonBlockingNoInternet,
                    createForm = form.copy(
                        duplicateWarning = if (form.isOpen) {
                            SubjectRules.hasDuplicateSubject(
                                subjects = subjects,
                                branch = form.branch,
                                semester = form.semester,
                                name = form.name,
                            )
                        } else {
                            false
                        },
                    ),
                )
            }.collect { state ->
                _screenState.value = state
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            refreshStatus.update { it.copy(isRefreshing = true, error = null, isNoInternet = false) }
            try {
                subjectRepository.refreshSubjects()
                if (filterSelection.value.role == UserRole.STUDENT) {
                    serverClock.refreshFromServer { attemptRepository.getServerTime() }
                    quizRepository.refreshPublishedLiveQuizzes()
                }
                refreshStatus.update {
                    it.copy(hasCompletedInitialLoad = true, isRefreshing = false, error = null, isNoInternet = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                refreshStatus.update {
                    it.copy(
                        hasCompletedInitialLoad = true,
                        isRefreshing = false,
                        error = ErrorMapper.map(t),
                        isNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    fun selectSemester(semester: Int?) {
        filterSelection.update { it.copy(selectedSemester = semester) }
    }

    fun selectBranch(branch: String?) {
        filterSelection.update { it.copy(selectedBranch = branch, userTouchedBranch = true) }
    }

    fun toggleShowArchived(showArchived: Boolean) {
        filterSelection.update { it.copy(showArchived = showArchived) }
    }

    fun openCreateDialog() {
        val currentBranches = latestAllSubjects
            .map { it.branch }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
        val defaultSem = filterSelection.value.selectedSemester ?: 1
        val preselectedBranch = filterSelection.value.selectedBranch
            ?: currentBranches.firstOrNull().orEmpty()
        _createForm.value = CreateSubjectFormState(
            isOpen = true,
            semester = defaultSem,
            branch = preselectedBranch,
            isNewBranch = currentBranches.isEmpty(),
        )
    }

    fun closeCreateDialog() {
        _createForm.value = CreateSubjectFormState()
    }

    fun onCreateSemesterChange(semester: Int) {
        _createForm.update { it.copy(semester = semester, error = null, isNoInternet = false) }
    }

    fun onSelectExistingBranch(branch: String) {
        _createForm.update {
            it.copy(branch = branch, isNewBranch = false, error = null, isNoInternet = false)
        }
    }

    fun onChooseNewBranch() {
        _createForm.update {
            it.copy(branch = "", isNewBranch = true, error = null, isNoInternet = false)
        }
    }

    fun onCreateBranchInputChange(branch: String) {
        _createForm.update { it.copy(branch = branch, error = null, isNoInternet = false) }
    }

    fun onCreateNameChange(name: String) {
        _createForm.update { it.copy(name = name, error = null, isNoInternet = false) }
    }

    fun submitCreateSubject() {
        val form = _createForm.value
        if (form.isSubmitting) return

        val branchError = SubjectRules.validateBranch(form.branch)
        if (branchError != null) {
            _createForm.update {
                it.copy(error = UiText.Resource(R.string.error_branch_length), isNoInternet = false)
            }
            return
        }

        val nameError = SubjectRules.validateName(form.name)
        if (nameError != null) {
            _createForm.update {
                it.copy(error = UiText.Resource(R.string.error_subject_name_length), isNoInternet = false)
            }
            return
        }

        if (form.semester !in 1..8) {
            _createForm.update {
                it.copy(error = UiText.Resource(R.string.error_year_semester_mismatch), isNoInternet = false)
            }
            return
        }

        viewModelScope.launch {
            _createForm.update { it.copy(isSubmitting = true, error = null, isNoInternet = false) }
            try {
                subjectRepository.createSubject(
                    branch = SubjectRules.normalizeBranch(form.branch),
                    semester = form.semester,
                    name = form.name.trim(),
                )
                _createForm.value = CreateSubjectFormState()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _createForm.update {
                    it.copy(
                        isSubmitting = false,
                        error = ErrorMapper.map(t),
                        isNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }
}
