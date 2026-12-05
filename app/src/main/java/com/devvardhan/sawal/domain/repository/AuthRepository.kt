package com.devvardhan.sawal.domain.repository

import com.devvardhan.sawal.domain.model.AuthSession
import com.devvardhan.sawal.domain.model.SignUpOutcome
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val sessionState: Flow<AuthSession>

    suspend fun signIn(email: String, password: String)

    suspend fun signUp(email: String, password: String): SignUpOutcome

    suspend fun signOut()
}
