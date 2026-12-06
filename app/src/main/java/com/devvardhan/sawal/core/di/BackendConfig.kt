package com.devvardhan.sawal.core.di

/**
 * Holds build-time backend configuration loaded from [BuildConfig].
 * Never exposes or logs raw credentials in UI or crash reports.
 */
data class BackendConfig(
    val supabaseUrl: String,
    val supabaseAnonKey: String,
    val googleWebClientId: String = "",
) {
    val isConfigured: Boolean
        get() = supabaseUrl.isNotBlank() && supabaseAnonKey.isNotBlank()

    val isGoogleSignInEnabled: Boolean
        get() = isConfigured && googleWebClientId.isNotBlank()
}

