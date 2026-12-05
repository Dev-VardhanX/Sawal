package com.devvardhan.sawal.navigation

import com.devvardhan.sawal.domain.model.AuthState
import com.devvardhan.sawal.domain.model.UserRole

/**
 * Pure mapping from [AuthState] to the single top-level navigation destination.
 * Enforces role-based graph separation in the UI (server enforces all permissions).
 */
fun resolveDestination(authState: AuthState): AppRoute = when (authState) {
    is AuthState.Loading -> LoadingRoute
    is AuthState.SignedOut -> SignInRoute
    is AuthState.NeedsOnboarding -> RoleChoiceRoute
    is AuthState.Pending -> PendingRoute
    is AuthState.Rejected -> RejectedRoute
    is AuthState.Active -> when (authState.role) {
        UserRole.STUDENT -> StudentHomeRoute
        UserRole.FACULTY -> FacultyHomeRoute
        UserRole.ADMIN -> AdminHomeRoute
    }
}
