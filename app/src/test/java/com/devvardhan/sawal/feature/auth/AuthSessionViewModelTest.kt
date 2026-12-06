package com.devvardhan.sawal.feature.auth

import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.AuthSession
import com.devvardhan.sawal.domain.model.AuthState
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.domain.auth.CredentialStateManager
import com.devvardhan.sawal.domain.repository.LocalCacheCleaner
import com.devvardhan.sawal.fake.FakeAuthRepository
import com.devvardhan.sawal.fake.FakeProfileRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AuthSessionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeCacheCleaner : LocalCacheCleaner {
        var clearCalls = 0
        override suspend fun clearAll() {
            clearCalls++
        }
    }

    private class FakeCredentialManager : CredentialStateManager {
        var clearCalls = 0
        override suspend fun clearCredentialState() {
            clearCalls++
        }
    }

    @Test
    fun `transient Loading session while already signed in preserves Active authState`() {
        val authRepo = FakeAuthRepository().apply {
            sessionState.value = AuthSession.Loading
        }
        val profileRepo = FakeProfileRepository().apply {
            currentProfile.value = UserProfile(
                id = "stu-1",
                role = UserRole.STUDENT,
                status = AccountStatus.ACTIVE,
                name = "Aarav",
            )
        }
        val cacheCleaner = FakeCacheCleaner()

        val vm = AuthSessionViewModel(authRepo, profileRepo, cacheCleaner)
        assertEquals(AuthState.Loading, vm.uiState.value.authState)

        authRepo.sessionState.value = AuthSession.SignedIn("stu-1")
        assertTrue(vm.uiState.value.authState is AuthState.Active)

        // App returns from background and auth plugin temporarily emits Initializing/Loading.
        authRepo.sessionState.value = AuthSession.Loading
        assertTrue(vm.uiState.value.authState is AuthState.Active)

        authRepo.sessionState.value = AuthSession.SignedIn("stu-1")
        assertTrue(vm.uiState.value.authState is AuthState.Active)

        // Explicit sign out still resets cleanly.
        authRepo.sessionState.value = AuthSession.SignedOut
        assertEquals(AuthState.SignedOut, vm.uiState.value.authState)
        assertEquals(1, cacheCleaner.clearCalls)
    }

    @Test
    fun `signOut invokes repository and clears credential state`() {
        val credManager = FakeCredentialManager()
        val authRepo = FakeAuthRepository(credentialStateManager = credManager).apply {
            sessionState.value = AuthSession.SignedIn("stu-1")
            suggestedDisplayName.value = "Aarav"
        }
        val profileRepo = FakeProfileRepository()
        val vm = AuthSessionViewModel(authRepo, profileRepo, FakeCacheCleaner())

        vm.signOut()

        assertEquals(1, authRepo.signOutCalls)
        assertEquals(1, credManager.clearCalls)
        assertEquals(AuthState.SignedOut, vm.uiState.value.authState)
        assertEquals(null, authRepo.suggestedDisplayName.value)
    }
}
