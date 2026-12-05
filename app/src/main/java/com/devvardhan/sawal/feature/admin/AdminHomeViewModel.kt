package com.devvardhan.sawal.feature.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AdminQueueActionState(
    val reviewingUserId: String? = null,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
)

@HiltViewModel
class AdminHomeViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val _queueState = MutableStateFlow<UiState<List<UserProfile>>>(UiState.Loading)
    val queueState: StateFlow<UiState<List<UserProfile>>> = _queueState.asStateFlow()

    private val _actionState = MutableStateFlow(AdminQueueActionState())
    val actionState: StateFlow<AdminQueueActionState> = _actionState.asStateFlow()

    init {
        loadPendingFaculty()
    }

    fun loadPendingFaculty() {
        viewModelScope.launch {
            _queueState.value = UiState.Loading
            _actionState.update { it.copy(actionError = null, actionNoInternet = false) }
            try {
                val pending = profileRepository.listPendingFaculty()
                _queueState.value = if (pending.isEmpty()) {
                    UiState.Empty
                } else {
                    UiState.Content(pending)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _queueState.value = if (ErrorMapper.isConnectivityError(t)) {
                    UiState.NoInternet
                } else {
                    UiState.Error(ErrorMapper.map(t))
                }
            }
        }
    }

    fun reviewFaculty(userId: String, approve: Boolean) {
        if (_actionState.value.reviewingUserId != null) return

        viewModelScope.launch {
            _actionState.value = AdminQueueActionState(reviewingUserId = userId)
            try {
                profileRepository.reviewFaculty(userId = userId, approve = approve)
                _actionState.value = AdminQueueActionState()
                loadPendingFaculty()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _actionState.value = AdminQueueActionState(
                    reviewingUserId = null,
                    actionError = ErrorMapper.map(t),
                    actionNoInternet = ErrorMapper.isConnectivityError(t),
                )
            }
        }
    }
}
