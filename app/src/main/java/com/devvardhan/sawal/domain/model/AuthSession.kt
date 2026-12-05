package com.devvardhan.sawal.domain.model

sealed interface AuthSession {
    data object Loading : AuthSession
    data object SignedOut : AuthSession
    data class SignedIn(val userId: String) : AuthSession
}

enum class SignUpOutcome {
    SIGNED_IN,
    CHECK_EMAIL,
}
