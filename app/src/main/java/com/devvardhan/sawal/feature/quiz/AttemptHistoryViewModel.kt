package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.repository.AttemptRepository
import com.devvardhan.sawal.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AttemptHistoryScreenState(
    val contentState: UiState<List<AttemptHistoryItem>> = UiState.Loading,
    val studentName: String? = null,
    val isRefreshing: Boolean = false,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
    val noticeMessage: UiText? = null,
)

@HiltViewModel
class AttemptHistoryViewModel @Inject constructor(
    private val attemptRepository: AttemptRepository,
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private data class Flags(
        val hasRefreshed: Boolean = false,
        val isRefreshing: Boolean = false,
        val error: UiText? = null,
        val noInternet: Boolean = false,
        val noticeMessage: UiText? = null,
    )

    private val flags = MutableStateFlow(Flags())
    private val _screenState = MutableStateFlow(AttemptHistoryScreenState())
    val screenState: StateFlow<AttemptHistoryScreenState> = _screenState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                attemptRepository.observeHistory(null),
                profileRepository.currentProfile,
                flags,
            ) { items, profile, fl ->
                val contentState: UiState<List<AttemptHistoryItem>> = when {
                    items.isEmpty() && !fl.hasRefreshed && fl.isRefreshing -> UiState.Loading
                    items.isEmpty() && fl.error != null -> {
                        if (fl.noInternet) UiState.NoInternet else UiState.Error(fl.error)
                    }
                    items.isEmpty() -> UiState.Empty
                    else -> UiState.Content(items)
                }

                AttemptHistoryScreenState(
                    contentState = contentState,
                    studentName = profile?.name,
                    isRefreshing = fl.isRefreshing,
                    actionError = if (items.isNotEmpty()) fl.error else null,
                    actionNoInternet = items.isNotEmpty() && fl.noInternet,
                    noticeMessage = fl.noticeMessage,
                )
            }.collect { state ->
                _screenState.value = state
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            flags.update { it.copy(isRefreshing = true, error = null, noInternet = false, noticeMessage = null) }
            try {
                attemptRepository.refreshHistory(null)
                flags.update { it.copy(hasRefreshed = true, isRefreshing = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                flags.update {
                    it.copy(
                        hasRefreshed = true,
                        isRefreshing = false,
                        error = ErrorMapper.map(t),
                        noInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    fun showReviewLockedNotice(message: UiText) {
        flags.update { it.copy(noticeMessage = message) }
    }

    fun clearNotice() {
        flags.update { it.copy(noticeMessage = null) }
    }
}
