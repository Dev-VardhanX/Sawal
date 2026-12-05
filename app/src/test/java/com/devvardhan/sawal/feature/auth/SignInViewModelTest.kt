package com.devvardhan.sawal.feature.auth

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.ui.UiState
import org.junit.Assert.assertEquals
import org.junit.Test

class SignInViewModelTest {

    @Test
    fun `emits configured true when both url and anon key are non-blank`() {
        val viewModel = SignInViewModel(
            BackendConfig(
                supabaseUrl = "https://test.invalid",
                supabaseAnonKey = "test-key",
            ),
        )

        assertEquals(
            UiState.Content(SignInUiModel(isBackendConfigured = true)),
            viewModel.uiState.value,
        )
    }

    @Test
    fun `emits configured false when url or key is blank`() {
        val missingUrl = SignInViewModel(BackendConfig(supabaseUrl = "", supabaseAnonKey = "key"))
        val missingKey = SignInViewModel(BackendConfig(supabaseUrl = "https://test.invalid", supabaseAnonKey = " "))

        assertEquals(
            UiState.Content(SignInUiModel(isBackendConfigured = false)),
            missingUrl.uiState.value,
        )
        assertEquals(
            UiState.Content(SignInUiModel(isBackendConfigured = false)),
            missingKey.uiState.value,
        )
    }
}
