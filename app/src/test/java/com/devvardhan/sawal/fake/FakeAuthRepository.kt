package com.devvardhan.sawal.fake

import com.devvardhan.sawal.domain.auth.CredentialStateManager
import com.devvardhan.sawal.domain.model.AuthSession
import com.devvardhan.sawal.domain.model.SignUpOutcome
import com.devvardhan.sawal.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeAuthRepository(
    private val credentialStateManager: CredentialStateManager? = null,
) : AuthRepository {
    override val sessionState = MutableStateFlow<AuthSession>(AuthSession.SignedOut)
    override val suggestedDisplayName = MutableStateFlow<String?>(null)

    var signInError: Throwable? = null
    var signUpError: Throwable? = null
    var googleSignInError: Throwable? = null
    var signUpOutcome: SignUpOutcome = SignUpOutcome.SIGNED_IN
    var signInCalls = 0
    var signUpCalls = 0
    var googleSignInCalls = 0
    var signOutCalls = 0
    var lastEmail: String? = null
    var lastGoogleIdToken: String? = null
    var lastGoogleRawNonce: String? = null
    var lastGoogleDisplayName: String? = null

    override suspend fun signIn(email: String, password: String) {
        signInCalls++
        lastEmail = email
        suggestedDisplayName.value = null
        signInError?.let { throw it }
        sessionState.value = AuthSession.SignedIn("user-1")
    }

    override suspend fun signUp(email: String, password: String): SignUpOutcome {
        signUpCalls++
        lastEmail = email
        suggestedDisplayName.value = null
        signUpError?.let { throw it }
        if (signUpOutcome == SignUpOutcome.SIGNED_IN) {
            sessionState.value = AuthSession.SignedIn("user-1")
        }
        return signUpOutcome
    }

    override suspend fun signInWithGoogle(
        idToken: String,
        rawNonce: String,
        displayName: String?,
    ) {
        googleSignInCalls++
        lastGoogleIdToken = idToken
        lastGoogleRawNonce = rawNonce
        lastGoogleDisplayName = displayName
        googleSignInError?.let { throw it }
        suggestedDisplayName.value = displayName?.trim()?.takeIf { it.isNotEmpty() }
        sessionState.value = AuthSession.SignedIn("google-user-1")
    }

    override suspend fun signOut() {
        signOutCalls++
        suggestedDisplayName.value = null
        credentialStateManager?.clearCredentialState()
        sessionState.value = AuthSession.SignedOut
    }
}
