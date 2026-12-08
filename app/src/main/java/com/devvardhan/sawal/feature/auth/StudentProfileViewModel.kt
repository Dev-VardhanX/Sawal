package com.devvardhan.sawal.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.repository.AuthRepository
import com.devvardhan.sawal.domain.repository.ProfileRepository
import com.devvardhan.sawal.domain.repository.SubjectRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StudentProfileUiState(
    val name: String = "",
    val branch: String = "",
    val availableBranches: List<String> = emptyList(),
    val year: Int = 1,
    val section: String = "",
    val collegeRoll: String = "",
    val isSubmitting: Boolean = false,
    val error: UiText? = null,
    val isNoInternet: Boolean = false,
)

@HiltViewModel
class StudentProfileViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
    authRepository: AuthRepository,
    private val subjectRepository: SubjectRepository,
) : ViewModel() {

    private var userEditedName = false

    private val _uiState = MutableStateFlow(
        StudentProfileUiState(
            name = authRepository.suggestedDisplayName.value?.trim().orEmpty(),
        ),
    )
    val uiState: StateFlow<StudentProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.suggestedDisplayName.collect { suggested ->
                val trimmed = suggested?.trim().orEmpty()
                if (trimmed.isNotEmpty() && !userEditedName) {
                    _uiState.update { current ->
                        if (current.name.isEmpty()) current.copy(name = trimmed) else current
                    }
                }
            }
        }
        viewModelScope.launch {
            subjectRepository.observeSubjects(includeArchived = false).collect { subjects ->
                val branches = subjects
                    .map { it.branch.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .sorted()
                _uiState.update { it.copy(availableBranches = branches) }
            }
        }
        viewModelScope.launch {
            runCatching { subjectRepository.refreshSubjects() }
        }
    }

    fun onNameChange(value: String) {
        userEditedName = true
        _uiState.update { it.copy(name = value, error = null, isNoInternet = false) }
    }

    fun onBranchChange(value: String) {
        _uiState.update { it.copy(branch = value, error = null, isNoInternet = false) }
    }

    fun onYearChange(value: Int) {
        _uiState.update { it.copy(year = value, error = null, isNoInternet = false) }
    }

    fun onSectionChange(value: String) {
        _uiState.update { it.copy(section = value, error = null, isNoInternet = false) }
    }

    fun onCollegeRollChange(value: String) {
        _uiState.update { it.copy(collegeRoll = value, error = null, isNoInternet = false) }
    }

    fun submit() {
        val current = _uiState.value
        if (current.isSubmitting) return

        val name = current.name.trim()
        val branch = current.branch.trim()
        val section = current.section.trim()
        val collegeRoll = current.collegeRoll.trim()

        val validationError = when {
            name.length !in 1..120 -> UiText.Resource(R.string.error_name_required)
            branch.length !in 1..80 -> UiText.Resource(R.string.error_branch_required)
            current.year !in 1..4 -> UiText.Resource(R.string.error_invalid_year)
            section.length !in 1..20 -> UiText.Resource(R.string.error_section_required)
            collegeRoll.length !in 1..40 -> UiText.Resource(R.string.error_college_roll_required)
            else -> null
        }

        if (validationError != null) {
            _uiState.update { it.copy(error = validationError, isNoInternet = false) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, isNoInternet = false) }
            try {
                profileRepository.completeProfile(
                    name = name,
                    branch = branch,
                    year = current.year,
                    section = section,
                    collegeRoll = collegeRoll,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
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
