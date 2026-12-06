package com.devvardhan.sawal.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.auth.GoogleIdResult
import com.devvardhan.sawal.domain.auth.GoogleSignInCancelledException
import com.devvardhan.sawal.domain.auth.NonceGenerator
import com.devvardhan.sawal.domain.model.SignUpOutcome
import com.devvardhan.sawal.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AuthMode {
    SIGN_IN,
    SIGN_UP,
}

data class SignInUiState(
    val isBackendConfigured: Boolean,
    val isGoogleSignInEnabled: Boolean = false,
    val mode: AuthMode = AuthMode.SIGN_IN,
    val email: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: UiText? = null,
    val isNoInternet: Boolean = false,
    val checkEmailMessage: Boolean = false,
    val lastAttemptedGoogle: Boolean = false,
)

@HiltViewModel
class SignInViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val backendConfig: BackendConfig,
    private val nonceGenerator: NonceGenerator,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SignInUiState(
            isBackendConfigured = backendConfig.isConfigured,
            isGoogleSignInEnabled = backendConfig.isGoogleSignInEnabled,
        ),
    )
    val uiState: StateFlow<SignInUiState> = _uiState.asStateFlow()

    fun onEmailChange(value: String) {
        _uiState.update {
            it.copy(email = value, error = null, isNoInternet = false, checkEmailMessage = false)
        }
    }

    fun onPasswordChange(value: String) {
        _uiState.update {
            it.copy(password = value, error = null, isNoInternet = false, checkEmailMessage = false)
        }
    }

    fun togglePasswordVisibility() {
        _uiState.update { it.copy(passwordVisible = !it.passwordVisible) }
    }

    fun toggleMode() {
        _uiState.update {
            it.copy(
                mode = if (it.mode == AuthMode.SIGN_IN) AuthMode.SIGN_UP else AuthMode.SIGN_IN,
                error = null,
                isNoInternet = false,
                checkEmailMessage = false,
            )
        }
    }

    fun submit() {
        val current = _uiState.value
        if (current.isSubmitting) return

        val trimmedEmail = current.email.trim()
        if (!EMAIL_REGEX.matches(trimmedEmail)) {
            _uiState.update {
                it.copy(
                    error = UiText.Resource(R.string.error_invalid_email),
                    isNoInternet = false,
                    lastAttemptedGoogle = false,
                )
            }
            return
        }
        if (current.password.length < MIN_PASSWORD_LENGTH) {
            _uiState.update {
                it.copy(
                    error = UiText.Resource(R.string.error_password_too_short),
                    isNoInternet = false,
                    lastAttemptedGoogle = false,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmitting = true,
                    error = null,
                    isNoInternet = false,
                    checkEmailMessage = false,
                    lastAttemptedGoogle = false,
                )
            }
            try {
                when (current.mode) {
                    AuthMode.SIGN_IN -> {
                        authRepository.signIn(trimmedEmail, current.password)
                        _uiState.update { it.copy(isSubmitting = false) }
                    }
                    AuthMode.SIGN_UP -> {
                        val outcome = authRepository.signUp(trimmedEmail, current.password)
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                checkEmailMessage = outcome == SignUpOutcome.CHECK_EMAIL,
                            )
                        }
                    }
                }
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

    fun signInWithGoogle(
        requestGoogleId: suspend (webClientId: String, hashedNonce: String) -> GoogleIdResult,
    ) {
        if (_uiState.value.isSubmitting) return

        if (!backendConfig.isConfigured) {
            _uiState.update {
                it.copy(
                    error = UiText.Resource(R.string.error_backend_not_configured),
                    isNoInternet = false,
                    lastAttemptedGoogle = true,
                )
            }
            return
        }

        val webClientId = backendConfig.googleWebClientId.trim()
        if (webClientId.isEmpty()) {
            _uiState.update {
                it.copy(
                    error = UiText.Resource(R.string.error_google_not_configured),
                    isNoInternet = false,
                    lastAttemptedGoogle = true,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmitting = true,
                    error = null,
                    isNoInternet = false,
                    checkEmailMessage = false,
                    lastAttemptedGoogle = true,
                )
            }
            try {
                val noncePair = nonceGenerator.generate()
                val credential = requestGoogleId(webClientId, noncePair.hashedNonce)
                authRepository.signInWithGoogle(
                    idToken = credential.idToken,
                    rawNonce = noncePair.rawNonce,
                    displayName = credential.displayName,
                )
                _uiState.update { it.copy(isSubmitting = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: GoogleSignInCancelledException) {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        error = null,
                        isNoInternet = false,
                    )
                }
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

    companion object {
        const val MIN_PASSWORD_LENGTH = 8
        private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    }
}
