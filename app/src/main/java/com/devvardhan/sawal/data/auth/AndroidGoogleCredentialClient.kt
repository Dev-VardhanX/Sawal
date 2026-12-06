package com.devvardhan.sawal.data.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.domain.auth.CredentialStateManager
import com.devvardhan.sawal.domain.auth.GoogleIdResult
import com.devvardhan.sawal.domain.auth.GoogleSignInCancelledException
import com.devvardhan.sawal.domain.auth.GoogleSignInFailedException
import com.devvardhan.sawal.domain.auth.GoogleTokenInvalidException
import com.devvardhan.sawal.domain.auth.NoGoogleAccountException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidGoogleCredentialClient @Inject constructor(
    @param:ApplicationContext private val applicationContext: Context,
    private val dispatchers: DispatcherProvider,
) : CredentialStateManager {

    override suspend fun clearCredentialState() {
        withContext(dispatchers.main) {
            try {
                CredentialManager.create(applicationContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (_: ClearCredentialException) {
                // Best-effort cleanup so local/Supabase sign-out never gets blocked.
            }
        }
    }

    companion object {
        suspend fun requestGoogleId(
            context: Context,
            webClientId: String,
            hashedNonce: String,
        ): GoogleIdResult {
            val activityContext = context.findActivity() ?: context
            val credentialManager = CredentialManager.create(activityContext)

            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .setNonce(hashedNonce)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val response = try {
                credentialManager.getCredential(
                    context = activityContext,
                    request = request,
                )
            } catch (_: GetCredentialCancellationException) {
                throw GoogleSignInCancelledException()
            } catch (_: NoCredentialException) {
                throw NoGoogleAccountException()
            } catch (e: GetCredentialInterruptedException) {
                throw mapInterruptedOrNetwork(e)
            } catch (e: GetCredentialException) {
                throw mapCredentialException(e)
            }

            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                return try {
                    val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val idToken = googleCredential.idToken.trim()
                    if (idToken.isEmpty()) {
                        throw GoogleTokenInvalidException()
                    }
                    GoogleIdResult(
                        idToken = idToken,
                        displayName = googleCredential.displayName?.trim()?.takeIf { it.isNotEmpty() },
                    )
                } catch (e: GoogleIdTokenParsingException) {
                    throw GoogleTokenInvalidException(e)
                }
            }

            throw GoogleSignInFailedException()
        }

        private fun mapInterruptedOrNetwork(e: GetCredentialException): Throwable {
            val msg = e.message.orEmpty().lowercase()
            return if (msg.contains("network") || msg.contains("timeout") || msg.contains("connect")) {
                UnknownHostException("Credential service unavailable")
            } else {
                GoogleSignInFailedException(e)
            }
        }

        private fun mapCredentialException(e: GetCredentialException): Throwable {
            val msg = "${e.type} ${e.message.orEmpty()}".lowercase()
            return when {
                msg.contains("cancel") -> GoogleSignInCancelledException()
                msg.contains("no_credential") || msg.contains("cannot find a matching credential") ->
                    NoGoogleAccountException()
                msg.contains("network") || msg.contains("unreachable") || msg.contains("connection") ->
                    UnknownHostException("Network error during Google sign-in")
                else -> GoogleSignInFailedException(e)
            }
        }

        private tailrec fun Context.findActivity(): Activity? = when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.findActivity()
            else -> null
        }
    }
}
