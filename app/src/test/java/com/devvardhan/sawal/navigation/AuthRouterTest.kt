package com.devvardhan.sawal.navigation

import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.AuthState
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthRouterTest {

    private fun profile(role: UserRole, status: AccountStatus) = UserProfile(
        id = "u1",
        role = role,
        status = status,
        name = "Test User",
    )

    @Test
    fun `routes every AuthState and UserRole to exact destination`() {
        assertEquals(LoadingRoute, resolveDestination(AuthState.Loading))
        assertEquals(SignInRoute, resolveDestination(AuthState.SignedOut))
        assertEquals(
            RoleChoiceRoute,
            resolveDestination(AuthState.NeedsOnboarding(profile(UserRole.STUDENT, AccountStatus.INCOMPLETE))),
        )
        assertEquals(
            PendingRoute,
            resolveDestination(AuthState.Pending(profile(UserRole.FACULTY, AccountStatus.PENDING))),
        )
        assertEquals(
            RejectedRoute,
            resolveDestination(AuthState.Rejected(profile(UserRole.FACULTY, AccountStatus.REJECTED))),
        )
        assertEquals(
            StudentHomeRoute,
            resolveDestination(
                AuthState.Active(UserRole.STUDENT, profile(UserRole.STUDENT, AccountStatus.ACTIVE)),
            ),
        )
        assertEquals(
            FacultyHomeRoute,
            resolveDestination(
                AuthState.Active(UserRole.FACULTY, profile(UserRole.FACULTY, AccountStatus.ACTIVE)),
            ),
        )
        assertEquals(
            AdminHomeRoute,
            resolveDestination(
                AuthState.Active(UserRole.ADMIN, profile(UserRole.ADMIN, AccountStatus.ACTIVE)),
            ),
        )
    }
}
