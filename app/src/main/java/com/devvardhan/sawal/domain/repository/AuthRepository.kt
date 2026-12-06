package com.devvardhan.sawal.domain.repository

import com.devvardhan.sawal.domain.model.AuthSession
import com.devvardhan.sawal.domain.model.SignUpOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    val sessionState: Flow<AuthSession>

    /**
     * Best-known display name from the active Google sign-in session (if available),
     * used only as an editable default during initial onboarding.
     */
    val suggestedDisplayName: StateFlow<String?>

    suspend fun signIn(email: String, password: String)

    suspend fun signUp(email: String, password: String): SignUpOutcome

    suspend fun signInWithGoogle(
        idToken: String,
        rawNonce: String,
        displayName: String? = null,
    )

    suspend fun signOut()
}
