package com.devvardhan.sawal.feature.auth

import androidx.lifecycle.ViewModel
import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.ui.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

data class SignInUiModel(
    val isBackendConfigured: Boolean,
)

@HiltViewModel
class SignInViewModel @Inject constructor(
    backendConfig: BackendConfig,
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<SignInUiModel>>(
        UiState.Content(SignInUiModel(isBackendConfigured = backendConfig.isConfigured))
    )
    val uiState: StateFlow<UiState<SignInUiModel>> = _uiState.asStateFlow()
}

