package com.devvardhan.sawal.navigation

import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.AuthState
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRouterTest {

    private fun profile(role: UserRole, status: AccountStatus = AccountStatus.ACTIVE) = UserProfile(
        id = "user-${role.name}",
        role = role,
        status = status,
        name = "Test ${role.name}",
    )

    @Test
    fun `resolveDestination maps every AuthState and role consistently`() {
        assertEquals(LoadingRoute, resolveDestination(AuthState.Loading))
        assertEquals(SignInRoute, resolveDestination(AuthState.SignedOut))
        assertEquals(
            StudentProfileRoute,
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
            resolveDestination(AuthState.Active(UserRole.STUDENT, profile(UserRole.STUDENT))),
        )
        assertEquals(
            FacultyHomeRoute,
            resolveDestination(AuthState.Active(UserRole.FACULTY, profile(UserRole.FACULTY))),
        )
        assertEquals(
            AdminHomeRoute,
            resolveDestination(AuthState.Active(UserRole.ADMIN, profile(UserRole.ADMIN))),
        )
    }

    @Test
    fun `shouldNavigate is idempotent for repeated identical states across every role and state`() {
        val allStates = listOf(
            AuthState.Loading,
            AuthState.SignedOut,
            AuthState.NeedsOnboarding(profile(UserRole.STUDENT, AccountStatus.INCOMPLETE)),
            AuthState.Pending(profile(UserRole.FACULTY, AccountStatus.PENDING)),
            AuthState.Rejected(profile(UserRole.FACULTY, AccountStatus.REJECTED)),
            AuthState.Active(UserRole.STUDENT, profile(UserRole.STUDENT)),
            AuthState.Active(UserRole.FACULTY, profile(UserRole.FACULTY)),
            AuthState.Active(UserRole.ADMIN, profile(UserRole.ADMIN)),
        )

        for (state in allStates) {
            val destination = resolveDestination(state)
            val key = AuthRouter.destinationKey(destination)
            assertFalse(
                "Expected repeated state $state to NOT re-navigate",
                AuthRouter.shouldNavigate(lastRoutedKey = key, nextRoute = destination),
            )
        }
    }

    @Test
    fun `shouldNavigate ignores transient Loading after a route is already established`() {
        for (role in UserRole.entries) {
            val activeKey = AuthRouter.destinationKey(resolveDestination(AuthState.Active(role, profile(role))))
            assertFalse(AuthRouter.shouldNavigate(lastRoutedKey = activeKey, nextRoute = LoadingRoute))
        }
        assertFalse(
            AuthRouter.shouldNavigate(
                lastRoutedKey = AuthRouter.destinationKey(SignInRoute),
                nextRoute = LoadingRoute,
            ),
        )
    }

    @Test
    fun `shouldNavigate returns true only when destination actually changes`() {
        val loadingKey = AuthRouter.destinationKey(LoadingRoute)
        val signInKey = AuthRouter.destinationKey(SignInRoute)
        val studentKey = AuthRouter.destinationKey(StudentHomeRoute)
        val facultyKey = AuthRouter.destinationKey(FacultyHomeRoute)
        val adminKey = AuthRouter.destinationKey(AdminHomeRoute)

        assertTrue(AuthRouter.shouldNavigate(loadingKey, SignInRoute))
        assertTrue(AuthRouter.shouldNavigate(signInKey, StudentHomeRoute))
        assertTrue(AuthRouter.shouldNavigate(studentKey, SignInRoute))
        assertTrue(AuthRouter.shouldNavigate(signInKey, FacultyHomeRoute))
        assertTrue(AuthRouter.shouldNavigate(signInKey, AdminHomeRoute))
        assertFalse(AuthRouter.shouldNavigate(studentKey, StudentHomeRoute))
        assertFalse(AuthRouter.shouldNavigate(facultyKey, FacultyHomeRoute))
        assertFalse(AuthRouter.shouldNavigate(adminKey, AdminHomeRoute))
    }
}
