package com.devvardhan.sawal.domain.auth

data class GoogleIdResult(
    val idToken: String,
    val displayName: String? = null,
)

/**
 * Thrown when the user dismisses or cancels the system Google account picker.
 */
class GoogleSignInCancelledException : Exception("Google sign-in cancelled by user")

/**
 * Thrown when no Google account or matching credential exists on the device.
 */
class NoGoogleAccountException : Exception("No Google account available on device")

/**
 * Thrown when the Google ID token is missing, malformed, expired, or fails verification.
 */
class GoogleTokenInvalidException(cause: Throwable? = null) :
    Exception("Google ID token could not be parsed or verified", cause)

/**
 * Thrown when Credential Manager fails for another non-network reason.
 */
class GoogleSignInFailedException(cause: Throwable? = null) :
    Exception("Google sign-in failed", cause)

/**
 * Abstracts Credential Manager state cleanup so sign-out can clear cached account selection
 * and remain unit-testable with fakes.
 */
interface CredentialStateManager {
    suspend fun clearCredentialState()
}
