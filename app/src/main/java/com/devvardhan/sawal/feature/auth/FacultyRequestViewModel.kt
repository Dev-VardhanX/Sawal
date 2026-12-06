package com.devvardhan.sawal.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.repository.AuthRepository
import com.devvardhan.sawal.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FacultyRequestUiState(
    val name: String = "",
    val department: String = "",
    val isSubmitting: Boolean = false,
    val error: UiText? = null,
    val isNoInternet: Boolean = false,
)

@HiltViewModel
class FacultyRequestViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
    authRepository: AuthRepository,
) : ViewModel() {

    private var userEditedName = false

    private val _uiState = MutableStateFlow(
        FacultyRequestUiState(
            name = authRepository.suggestedDisplayName.value?.trim().orEmpty(),
        ),
    )
    val uiState: StateFlow<FacultyRequestUiState> = _uiState.asStateFlow()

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
    }

    fun onNameChange(value: String) {
        userEditedName = true
        _uiState.update { it.copy(name = value, error = null, isNoInternet = false) }
    }

    fun onDepartmentChange(value: String) {
        _uiState.update { it.copy(department = value, error = null, isNoInternet = false) }
    }

    fun submit() {
        val current = _uiState.value
        if (current.isSubmitting) return

        val name = current.name.trim()
        val department = current.department.trim().takeIf { it.isNotEmpty() }

        val validationError = when {
            name.length !in 1..120 -> UiText.Resource(R.string.error_name_required)
            department != null && department.length > 120 -> UiText.Resource(R.string.error_department_too_long)
            else -> null
        }

        if (validationError != null) {
            _uiState.update { it.copy(error = validationError, isNoInternet = false) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, isNoInternet = false) }
            try {
                profileRepository.requestFaculty(
                    name = name,
                    department = department,
                )
                _uiState.update { it.copy(isSubmitting = false) }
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
