package com.devvardhan.sawal.feature.auth

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.SignUpOutcome
import com.devvardhan.sawal.fake.FakeAuthRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

class SignInViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createViewModel(
        configured: Boolean = true,
        authRepository: FakeAuthRepository = FakeAuthRepository(),
    ): SignInViewModel = SignInViewModel(
        authRepository = authRepository,
        backendConfig = if (configured) {
            BackendConfig(supabaseUrl = "https://test.invalid", supabaseAnonKey = "test-key")
        } else {
            BackendConfig(supabaseUrl = "", supabaseAnonKey = "")
        },
    )

    @Test
    fun `reflects backend configured flag from BackendConfig`() {
        assertTrue(createViewModel(configured = true).uiState.value.isBackendConfigured)
        assertFalse(createViewModel(configured = false).uiState.value.isBackendConfigured)
    }

    @Test
    fun `rejects invalid email and short password before calling repository`() {
        val repo = FakeAuthRepository()
        val vm = createViewModel(authRepository = repo)

        vm.onEmailChange("not-an-email")
        vm.onPasswordChange("12345678")
        vm.submit()
        assertEquals(UiText.Resource(R.string.error_invalid_email), vm.uiState.value.error)
        assertEquals(0, repo.signInCalls)

        vm.onEmailChange("user@college.edu")
        vm.onPasswordChange("1234567")
        vm.submit()
        assertEquals(UiText.Resource(R.string.error_password_too_short), vm.uiState.value.error)
        assertEquals(0, repo.signInCalls)
    }

    @Test
    fun `maps sign in connectivity failure and clears error on input or mode switch`() {
        val repo = FakeAuthRepository().apply {
            signInError = UnknownHostException("offline")
        }
        val vm = createViewModel(authRepository = repo)

        vm.onEmailChange(" user@college.edu ")
        vm.onPasswordChange("password123")
        vm.submit()

        assertEquals(1, repo.signInCalls)
        assertEquals("user@college.edu", repo.lastEmail)
        assertEquals(UiText.Resource(R.string.error_no_internet), vm.uiState.value.error)
        assertTrue(vm.uiState.value.isNoInternet)

        vm.toggleMode()
        assertEquals(AuthMode.SIGN_UP, vm.uiState.value.mode)
        assertNull(vm.uiState.value.error)
        assertFalse(vm.uiState.value.isNoInternet)
    }

    @Test
    fun `shows check email message when sign up returns no session`() {
        val repo = FakeAuthRepository().apply {
            signUpOutcome = SignUpOutcome.CHECK_EMAIL
        }
        val vm = createViewModel(authRepository = repo)

        vm.toggleMode()
        vm.onEmailChange("new@college.edu")
        vm.onPasswordChange("password123")
        vm.submit()

        assertEquals(1, repo.signUpCalls)
        assertTrue(vm.uiState.value.checkEmailMessage)
        assertNull(vm.uiState.value.error)
    }
}
