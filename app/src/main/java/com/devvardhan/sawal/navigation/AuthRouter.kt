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
    is AuthState.NeedsOnboarding -> StudentProfileRoute
    is AuthState.Pending -> PendingRoute
    is AuthState.Rejected -> RejectedRoute
    is AuthState.Active -> when (authState.role) {
        UserRole.STUDENT -> StudentHomeRoute
        UserRole.FACULTY -> FacultyHomeRoute
        UserRole.ADMIN -> AdminHomeRoute
    }
}

/**
 * Ensures top-level auth routing only navigates when the destination actually changes,
 * preserving sub-screen back stacks across Activity recreation and process death.
 */
object AuthRouter {
    fun destinationKey(route: AppRoute): String = when (route) {
        LoadingRoute -> "loading"
        SignInRoute -> "signin"
        StudentProfileRoute -> "student_profile"
        PendingRoute -> "pending"
        RejectedRoute -> "rejected"
        StudentHomeRoute -> "student_home"
        FacultyHomeRoute -> "faculty_home"
        AdminHomeRoute -> "admin_home"
        else -> route::class.qualifiedName ?: route.toString()
    }

    fun shouldNavigate(
        lastRoutedKey: String?,
        nextRoute: AppRoute,
    ): Boolean {
        if (lastRoutedKey != null && nextRoute == LoadingRoute) {
            return false
        }
        return lastRoutedKey != destinationKey(nextRoute)
    }
}
