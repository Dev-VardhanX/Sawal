package com.devvardhan.sawal.core.error

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.util.UiText
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Lightweight typed exception usable by domain/repository layers and fake test
 * repositories to carry HTTP-equivalent status codes and server error markers.
 */
class ServerErrorException(
    val statusCode: Int,
    override val message: String,
) : Exception(message)

/**
 * Maps internal network, Supabase, and unexpected exceptions to safe user-facing
 * string resources. Raw exception messages are never returned directly to the UI.
 */
object ErrorMapper {

    fun isConnectivityError(throwable: Throwable): Boolean =
        causeChain(throwable).any { cause ->
            cause is UnknownHostException ||
                cause is ConnectException ||
                cause is NoRouteToHostException
        } || (throwable is HttpRequestException && !isTimeoutError(throwable))

    fun isTimeoutError(throwable: Throwable): Boolean =
        causeChain(throwable).any { cause ->
            cause is SocketTimeoutException || cause is HttpRequestTimeoutException
        }

    fun map(throwable: Throwable): UiText {
        if (isTimeoutError(throwable)) {
            return UiText.Resource(R.string.error_timeout)
        }
        if (isConnectivityError(throwable)) {
            return UiText.Resource(R.string.error_no_internet)
        }
        if (throwable is IllegalStateException && throwable.message == "Backend is not configured") {
            return UiText.Resource(R.string.error_backend_not_configured)
        }

        val restException = causeChain(throwable).filterIsInstance<RestException>().firstOrNull()
        if (restException != null) {
            return mapRestException(restException)
        }

        val serverException = causeChain(throwable).filterIsInstance<ServerErrorException>().firstOrNull()
        if (serverException != null) {
            return mapHttpError(statusCode = serverException.statusCode, rawMessage = serverException.message)
        }

        return UiText.Resource(R.string.error_generic)
    }

    private fun mapRestException(exception: RestException): UiText {
        val combined = buildString {
            append(exception.error)
            append(' ')
            append(exception.description.orEmpty())
            append(' ')
            append(exception.message.orEmpty())
        }
        return mapHttpError(statusCode = exception.statusCode, rawMessage = combined)
    }

    internal fun mapHttpError(statusCode: Int, rawMessage: String): UiText {
        val normalizedMessage = rawMessage.lowercase()

        domainMessageMap.firstOrNull { (needle, _) -> normalizedMessage.contains(needle) }
            ?.let { (_, resId) -> return UiText.Resource(resId) }

        return when (statusCode) {
            401 -> UiText.Resource(R.string.error_unauthorized)
            403 -> UiText.Resource(R.string.error_forbidden)
            404 -> UiText.Resource(R.string.error_not_found)
            409 -> UiText.Resource(R.string.error_conflict)
            400, 422 -> UiText.Resource(R.string.error_invalid_input)
            429 -> UiText.Resource(R.string.error_rate_limited)
            in 500..599 -> UiText.Resource(R.string.error_server)
            else -> UiText.Resource(R.string.error_generic)
        }
    }

    private fun causeChain(root: Throwable): Sequence<Throwable> = sequence {
        var current: Throwable? = root
        val seen = HashSet<Throwable>()
        while (current != null && seen.add(current)) {
            yield(current)
            current = current.cause
        }
    }

    private val domainMessageMap: List<Pair<String, Int>> = listOf(
        // Supabase Auth
        "invalid login credentials" to R.string.error_invalid_credentials,
        "invalid_credentials" to R.string.error_invalid_credentials,
        "user already registered" to R.string.error_email_already_registered,
        "already been registered" to R.string.error_email_already_registered,
        "email not confirmed" to R.string.error_email_not_confirmed,
        "signup is disabled" to R.string.error_signup_disabled,
        "password should be at least" to R.string.error_weak_password,
        "weak_password" to R.string.error_weak_password,
        // Profile onboarding & admin RPCs
        "college roll number is already registered" to R.string.error_duplicate_roll,
        "profiles_college_roll" to R.string.error_duplicate_roll,
        "year must be between 1 and 4" to R.string.error_invalid_year,
        "profile has already been completed" to R.string.error_profile_already_completed,
        "target user is not a pending faculty request" to R.string.error_not_pending_faculty,
        "target user profile not found" to R.string.error_not_found,
        "profile not found" to R.string.error_not_found,
        "only active admins" to R.string.error_forbidden,
        "cannot review your own account" to R.string.error_forbidden,
        "admins cannot" to R.string.error_forbidden,
        "faculty account is already active" to R.string.error_forbidden,
        "authentication required" to R.string.error_unauthorized,
        "name must be between" to R.string.error_invalid_input,
        "branch must be between" to R.string.error_invalid_input,
        "section must be between" to R.string.error_invalid_input,
        "college roll must be between" to R.string.error_invalid_input,
        "department must be at most" to R.string.error_invalid_input,
        // Subjects & units
        "subjects_branch_sem_name_active_uidx" to R.string.error_duplicate_subject,
        "units_subject_name_lower_uidx" to R.string.error_duplicate_unit,
        "subjects_year_matches_semester_chk" to R.string.error_year_semester_mismatch,
        "cannot merge a subject into itself" to R.string.error_merge_same_subject,
        "only active admins can merge subjects" to R.string.error_forbidden,
        "source or target subject not found" to R.string.error_not_found,
        "row-level security policy" to R.string.error_forbidden,
        "permission denied" to R.string.error_forbidden,
        // Quiz & attempt RPCs
        "has not started yet" to R.string.error_quiz_not_started,
        "time limit exceeded" to R.string.error_time_limit_exceeded,
        "already attempted this live quiz" to R.string.error_already_attempted,
        "answers are not available until the live quiz ends" to R.string.error_answers_locked,
    )
}
