package com.devvardhan.sawal.fake

import com.devvardhan.sawal.domain.model.AuthSession
import com.devvardhan.sawal.domain.model.SignUpOutcome
import com.devvardhan.sawal.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeAuthRepository : AuthRepository {
    override val sessionState = MutableStateFlow<AuthSession>(AuthSession.SignedOut)

    var signInError: Throwable? = null
    var signUpError: Throwable? = null
    var signUpOutcome: SignUpOutcome = SignUpOutcome.SIGNED_IN
    var signInCalls = 0
    var signUpCalls = 0
    var signOutCalls = 0
    var lastEmail: String? = null

    override suspend fun signIn(email: String, password: String) {
        signInCalls++
        lastEmail = email
        signInError?.let { throw it }
        sessionState.value = AuthSession.SignedIn("user-1")
    }

    override suspend fun signUp(email: String, password: String): SignUpOutcome {
        signUpCalls++
        lastEmail = email
        signUpError?.let { throw it }
        if (signUpOutcome == SignUpOutcome.SIGNED_IN) {
            sessionState.value = AuthSession.SignedIn("user-1")
        }
        return signUpOutcome
    }

    override suspend fun signOut() {
        signOutCalls++
        sessionState.value = AuthSession.SignedOut
    }
}
