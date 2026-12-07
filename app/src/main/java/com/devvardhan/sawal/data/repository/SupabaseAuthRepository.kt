package com.devvardhan.sawal.data.repository

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.error.ErrorReporter
import com.devvardhan.sawal.core.error.NoOpErrorReporter
import com.devvardhan.sawal.core.error.reportedCall
import com.devvardhan.sawal.domain.auth.CredentialStateManager
import com.devvardhan.sawal.domain.model.AuthSession
import com.devvardhan.sawal.domain.model.SignUpOutcome
import com.devvardhan.sawal.domain.repository.AuthRepository
import com.devvardhan.sawal.domain.repository.LocalCacheCleaner
import dagger.Lazy
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseAuthRepository @Inject constructor(
    private val supabaseClient: Lazy<SupabaseClient>,
    private val backendConfig: BackendConfig,
    private val dispatchers: DispatcherProvider,
    private val localCacheCleaner: LocalCacheCleaner,
    private val credentialStateManager: CredentialStateManager,
    private val errorReporter: ErrorReporter = NoOpErrorReporter,
) : AuthRepository {

    private val _suggestedDisplayName = MutableStateFlow<String?>(null)
    override val suggestedDisplayName: StateFlow<String?> = _suggestedDisplayName.asStateFlow()

    override val sessionState: Flow<AuthSession>
        get() = if (!backendConfig.isConfigured) {
            flowOf(AuthSession.SignedOut)
        } else {
            supabaseClient.get().auth.sessionStatus
                .map { status ->
                    when (status) {
                        is SessionStatus.Initializing -> AuthSession.Loading
                        is SessionStatus.Authenticated -> {
                            val user = status.session.user
                            val userId = user?.id
                            if (userId != null) {
                                if (_suggestedDisplayName.value == null) {
                                    _suggestedDisplayName.value = extractDisplayName(user.userMetadata)
                                }
                                AuthSession.SignedIn(userId = userId)
                            } else {
                                AuthSession.SignedOut
                            }
                        }
                        is SessionStatus.NotAuthenticated -> {
                            _suggestedDisplayName.value = null
                            AuthSession.SignedOut
                        }
                        is SessionStatus.RefreshFailure -> AuthSession.SignedOut
                    }
                }
                .flowOn(dispatchers.io)
        }

    override suspend fun signIn(email: String, password: String) {
        requireConfigured()
        _suggestedDisplayName.value = null
        reportedCall("auth.signIn", errorReporter) {
            withContext(dispatchers.io) {
                supabaseClient.get().auth.signInWith(Email) {
                    this.email = email.trim()
                    this.password = password
                }
            }
        }
    }

    override suspend fun signUp(email: String, password: String): SignUpOutcome {
        requireConfigured()
        _suggestedDisplayName.value = null
        return reportedCall("auth.signUp", errorReporter) {
            withContext(dispatchers.io) {
                val auth = supabaseClient.get().auth
                auth.signUpWith(Email) {
                    this.email = email.trim()
                    this.password = password
                }
                if (auth.currentSessionOrNull() != null) {
                    SignUpOutcome.SIGNED_IN
                } else {
                    SignUpOutcome.CHECK_EMAIL
                }
            }
        }
    }

    override suspend fun signInWithGoogle(
        idToken: String,
        rawNonce: String,
        displayName: String?,
    ) {
        requireConfigured()
        val normalizedName = displayName?.trim()?.takeIf { it.isNotEmpty() }
        reportedCall("auth.signInWithGoogle", errorReporter) {
            withContext(dispatchers.io) {
                supabaseClient.get().auth.signInWith(IDToken) {
                    this.idToken = idToken
                    this.provider = Google
                    this.nonce = rawNonce
                }
                val metadataName = extractDisplayName(
                    supabaseClient.get().auth.currentUserOrNull()?.userMetadata,
                )
                _suggestedDisplayName.value = normalizedName ?: metadataName
            }
        }
    }

    override suspend fun signOut() {
        _suggestedDisplayName.value = null
        localCacheCleaner.clearAll()
        try {
            credentialStateManager.clearCredentialState()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Credential cleanup is best-effort; never block Supabase sign-out.
        }
        if (!backendConfig.isConfigured) return
        withContext(dispatchers.io) {
            supabaseClient.get().auth.signOut()
        }
    }

    private fun requireConfigured() {
        check(backendConfig.isConfigured) {
            "Backend is not configured"
        }
    }

    companion object {
        internal fun extractDisplayName(metadata: JsonObject?): String? {
            if (metadata == null) return null
            val raw = metadata["full_name"]?.jsonPrimitive?.contentOrNull
                ?: metadata["name"]?.jsonPrimitive?.contentOrNull
            return raw?.trim()?.takeIf { it.isNotEmpty() }
        }
    }
}
