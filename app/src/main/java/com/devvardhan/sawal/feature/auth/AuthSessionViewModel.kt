package com.devvardhan.sawal.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.error.ErrorReporter
import com.devvardhan.sawal.core.error.NoOpErrorReporter
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AuthSession
import com.devvardhan.sawal.domain.model.AuthState
import com.devvardhan.sawal.domain.repository.AuthRepository
import com.devvardhan.sawal.domain.repository.LocalCacheCleaner
import com.devvardhan.sawal.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthSessionUiState(
    val authState: AuthState = AuthState.Loading,
    val error: UiText? = null,
    val isNoInternet: Boolean = false,
    val isRefreshing: Boolean = false,
)

@HiltViewModel
class AuthSessionViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val localCacheCleaner: LocalCacheCleaner,
    private val backendConfig: BackendConfig = BackendConfig("", ""),
    private val errorReporter: ErrorReporter = NoOpErrorReporter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthSessionUiState())
    val uiState: StateFlow<AuthSessionUiState> = _uiState.asStateFlow()

    private var currentUserId: String? = null
    private var profileJob: Job? = null

    init {
        observeSession()
        observeCachedProfile()
    }

    private fun observeSession() {
        viewModelScope.launch {
            authRepository.sessionState.collectLatest { session ->
                when (session) {
                    is AuthSession.Loading -> {
                        if (currentUserId == null) {
                            _uiState.value = AuthSessionUiState(authState = AuthState.Loading)
                        }
                    }
                    is AuthSession.SignedOut -> {
                        currentUserId = null
                        profileJob?.cancel()
                        profileRepository.clearCachedProfile()
                        localCacheCleaner.clearAll()
                        errorReporter.setUserContext(
                            userId = null,
                            role = null,
                            appVersion = backendConfig.appVersionName,
                        )
                        _uiState.value = AuthSessionUiState(authState = AuthState.SignedOut)
                    }
                    is AuthSession.SignedIn -> {
                        val previousUserId = currentUserId
                        currentUserId = session.userId
                        errorReporter.setUserContext(
                            userId = session.userId,
                            role = profileRepository.currentProfile.value?.role?.name?.lowercase(),
                            appVersion = backendConfig.appVersionName,
                        )
                        if (previousUserId != session.userId || profileRepository.currentProfile.value == null) {
                            _uiState.value = AuthSessionUiState(authState = AuthState.Loading)
                            loadProfile(session.userId)
                        }
                    }
                }
            }
        }
    }

    private fun observeCachedProfile() {
        viewModelScope.launch {
            profileRepository.currentProfile.collect { profile ->
                if (profile != null && currentUserId == profile.id) {
                    errorReporter.setUserContext(
                        userId = profile.id,
                        role = profile.role.name.lowercase(),
                        appVersion = backendConfig.appVersionName,
                    )
                    _uiState.update {
                        it.copy(
                            authState = AuthState.fromProfile(profile),
                            error = null,
                            isNoInternet = false,
                            isRefreshing = false,
                        )
                    }
                }
            }
        }
    }

    fun retryProfileLoad() {
        val userId = currentUserId ?: return
        _uiState.update { it.copy(authState = AuthState.Loading, error = null, isNoInternet = false) }
        loadProfile(userId)
    }

    fun refreshProfile() {
        val userId = currentUserId ?: return
        _uiState.update { it.copy(isRefreshing = true, error = null, isNoInternet = false) }
        loadProfile(userId)
    }

    fun signOut() {
        viewModelScope.launch {
            runCatching { authRepository.signOut() }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    _uiState.update {
                        it.copy(
                            error = ErrorMapper.map(throwable),
                            isNoInternet = ErrorMapper.isConnectivityError(throwable),
                        )
                    }
                }
        }
    }

    private fun loadProfile(userId: String) {
        profileJob?.cancel()
        profileJob = viewModelScope.launch {
            try {
                val profile = profileRepository.fetchMyProfile(userId)
                errorReporter.setUserContext(
                    userId = profile.id,
                    role = profile.role.name.lowercase(),
                    appVersion = backendConfig.appVersionName,
                )
                _uiState.value = AuthSessionUiState(authState = AuthState.fromProfile(profile))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        error = ErrorMapper.map(t),
                        isNoInternet = ErrorMapper.isConnectivityError(t),
                        isRefreshing = false,
                    )
                }
            }
        }
    }
}
