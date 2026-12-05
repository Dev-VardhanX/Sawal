package com.devvardhan.sawal.domain.model

/**
 * Single source of truth for top-level app navigation, derived from the
 * current auth session plus the server-side [UserProfile].
 */
sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data class NeedsOnboarding(val profile: UserProfile) : AuthState
    data class Pending(val profile: UserProfile) : AuthState
    data class Rejected(val profile: UserProfile) : AuthState
    data class Active(val role: UserRole, val profile: UserProfile) : AuthState

    companion object {
        fun fromProfile(profile: UserProfile): AuthState = when (profile.status) {
            AccountStatus.INCOMPLETE -> NeedsOnboarding(profile)
            AccountStatus.PENDING -> Pending(profile)
            AccountStatus.REJECTED -> Rejected(profile)
            AccountStatus.ACTIVE -> Active(role = profile.role, profile = profile)
        }
    }
}
