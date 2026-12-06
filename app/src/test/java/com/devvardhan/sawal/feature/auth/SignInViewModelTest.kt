package com.devvardhan.sawal.feature.auth

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.auth.GoogleIdResult
import com.devvardhan.sawal.domain.auth.GoogleNoncePair
import com.devvardhan.sawal.domain.auth.GoogleSignInCancelledException
import com.devvardhan.sawal.domain.auth.GoogleTokenInvalidException
import com.devvardhan.sawal.domain.auth.NoGoogleAccountException
import com.devvardhan.sawal.domain.auth.NonceGenerator
import com.devvardhan.sawal.domain.model.SignUpOutcome
import com.devvardhan.sawal.fake.FakeAuthRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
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

    private val fixedNonceGenerator = NonceGenerator {
        GoogleNoncePair(rawNonce = "raw-nonce-123", hashedNonce = "hashed-nonce-abc")
    }

    private fun createViewModel(
        configured: Boolean = true,
        googleWebClientId: String = "web-client-id.apps.googleusercontent.com",
        authRepository: FakeAuthRepository = FakeAuthRepository(),
        nonceGenerator: NonceGenerator = fixedNonceGenerator,
    ): SignInViewModel = SignInViewModel(
        authRepository = authRepository,
        backendConfig = if (configured) {
            BackendConfig(
                supabaseUrl = "https://test.invalid",
                supabaseAnonKey = "test-key",
                googleWebClientId = googleWebClientId,
            )
        } else {
            BackendConfig(supabaseUrl = "", supabaseAnonKey = "", googleWebClientId = googleWebClientId)
        },
        nonceGenerator = nonceGenerator,
    )

    @Test
    fun `reflects backend configured flag and hides Google button when client ID is empty`() {
        assertTrue(createViewModel(configured = true, googleWebClientId = "cid").uiState.value.isBackendConfigured)
        assertTrue(createViewModel(configured = true, googleWebClientId = "cid").uiState.value.isGoogleSignInEnabled)

        assertFalse(createViewModel(configured = true, googleWebClientId = "").uiState.value.isGoogleSignInEnabled)
        assertFalse(createViewModel(configured = true, googleWebClientId = "   ").uiState.value.isGoogleSignInEnabled)
        assertFalse(createViewModel(configured = false, googleWebClientId = "cid").uiState.value.isBackendConfigured)
        assertFalse(createViewModel(configured = false, googleWebClientId = "cid").uiState.value.isGoogleSignInEnabled)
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

    @Test
    fun `google sign in transitions through loading to success with hashed nonce for Google and raw nonce for Supabase`() {
        val repo = FakeAuthRepository()
        val vm = createViewModel(authRepository = repo, googleWebClientId = "my-web-client")
        val gate = CompletableDeferred<GoogleIdResult>()
        var capturedClientId: String? = null
        var capturedHashedNonce: String? = null

        assertFalse(vm.uiState.value.isSubmitting)

        vm.signInWithGoogle { webClientId, hashedNonce ->
            capturedClientId = webClientId
            capturedHashedNonce = hashedNonce
            gate.await()
        }

        assertTrue(vm.uiState.value.isSubmitting)
        assertNull(vm.uiState.value.error)

        gate.complete(GoogleIdResult(idToken = "id-token-xyz", displayName = "Ananya Verma"))

        assertFalse(vm.uiState.value.isSubmitting)
        assertNull(vm.uiState.value.error)
        assertEquals("my-web-client", capturedClientId)
        assertEquals("hashed-nonce-abc", capturedHashedNonce)
        assertEquals(1, repo.googleSignInCalls)
        assertEquals("id-token-xyz", repo.lastGoogleIdToken)
        assertEquals("raw-nonce-123", repo.lastGoogleRawNonce)
        assertEquals("Ananya Verma", repo.suggestedDisplayName.value)
    }

    @Test
    fun `google user cancellation resets loading silently with no error`() {
        val repo = FakeAuthRepository()
        val vm = createViewModel(authRepository = repo)

        vm.signInWithGoogle { _, _ -> throw GoogleSignInCancelledException() }

        assertFalse(vm.uiState.value.isSubmitting)
        assertNull(vm.uiState.value.error)
        assertFalse(vm.uiState.value.isNoInternet)
        assertEquals(0, repo.googleSignInCalls)
    }

    @Test
    fun `maps google no-account, network, and invalid token errors cleanly`() {
        val repo = FakeAuthRepository()
        val vm = createViewModel(authRepository = repo)

        vm.signInWithGoogle { _, _ -> throw NoGoogleAccountException() }
        assertEquals(UiText.Resource(R.string.error_no_google_account), vm.uiState.value.error)
        assertFalse(vm.uiState.value.isNoInternet)
        assertTrue(vm.uiState.value.lastAttemptedGoogle)

        vm.signInWithGoogle { _, _ -> throw UnknownHostException("offline") }
        assertEquals(UiText.Resource(R.string.error_no_internet), vm.uiState.value.error)
        assertTrue(vm.uiState.value.isNoInternet)

        vm.signInWithGoogle { _, _ -> throw GoogleTokenInvalidException() }
        assertEquals(UiText.Resource(R.string.error_google_token_invalid), vm.uiState.value.error)
        assertFalse(vm.uiState.value.isNoInternet)

        repo.googleSignInError = ServerErrorException(
            statusCode = 400,
            message = "Passed nonce and nonce in id_token should either both exist or not",
        )
        vm.signInWithGoogle { _, _ -> GoogleIdResult(idToken = "expired-token") }
        assertEquals(UiText.Resource(R.string.error_google_token_invalid), vm.uiState.value.error)
    }
}
