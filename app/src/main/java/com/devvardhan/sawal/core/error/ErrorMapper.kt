package com.devvardhan.sawal.core.error

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.auth.GoogleSignInFailedException
import com.devvardhan.sawal.domain.auth.GoogleTokenInvalidException
import com.devvardhan.sawal.domain.auth.NoGoogleAccountException
import com.devvardhan.sawal.domain.image.ImageTooLargeException
import com.devvardhan.sawal.domain.image.InvalidImageException
import com.devvardhan.sawal.domain.importer.ImportFileTooLargeException
import com.devvardhan.sawal.domain.importer.InvalidImportFileException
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
        if (causeChain(throwable).any { it is InvalidImageException }) {
            return UiText.Resource(R.string.error_invalid_image)
        }
        if (causeChain(throwable).any { it is ImageTooLargeException }) {
            return UiText.Resource(R.string.error_image_too_large)
        }
        if (causeChain(throwable).any { it is NoGoogleAccountException }) {
            return UiText.Resource(R.string.error_no_google_account)
        }
        if (causeChain(throwable).any { it is GoogleTokenInvalidException }) {
            return UiText.Resource(R.string.error_google_token_invalid)
        }
        if (causeChain(throwable).any { it is GoogleSignInFailedException }) {
            return UiText.Resource(R.string.error_google_sign_in_failed)
        }
        if (causeChain(throwable).any { it is ImportFileTooLargeException }) {
            return UiText.Resource(R.string.error_import_file_too_large)
        }
        if (causeChain(throwable).any { it is InvalidImportFileException }) {
            return UiText.Resource(R.string.error_import_invalid_file)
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
        "unacceptable audience" to R.string.error_google_token_invalid,
        "passed nonce and nonce in id_token" to R.string.error_google_token_invalid,
        "invalid id token" to R.string.error_google_token_invalid,
        "unable to verify" to R.string.error_google_token_invalid,
        "bad_id_token" to R.string.error_google_token_invalid,
        "invalid jwt" to R.string.error_google_token_invalid,
        "token is expired" to R.string.error_google_token_invalid,
        "bad_oauth_callback" to R.string.error_google_sign_in_failed,
        "provider is not enabled" to R.string.error_google_sign_in_failed,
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
        // Questions & storage
        "question body or image is required" to R.string.error_question_content_required,
        "question body must be at most" to R.string.error_question_body_too_long,
        "explanation must be at most 1000" to R.string.error_explanation_too_long,
        "per-question time limit must be between 5 and 600" to R.string.error_question_time_limit_range,
        "questions must have between 2 and 4 options" to R.string.error_option_count,
        "must have body text or an image_url" to R.string.error_option_content_required,
        "body must be at most 1000" to R.string.error_option_body_too_long,
        "single-answer questions must have exactly one correct option" to R.string.error_correct_option_required,
        "at least one correct option index is required" to R.string.error_correct_option_required,
        "relative storage path" to R.string.error_invalid_image_path,
        "cannot add questions to an archived subject" to R.string.error_archived_subject,
        "cannot remove question because it is used in a published quiz" to R.string.error_question_used_in_published_quiz,
        // Quiz builder (open & live)
        "quiz title must be between 3 and 100" to R.string.error_quiz_title_length,
        "quiz must contain between 1 and 100" to R.string.error_quiz_question_count,
        "duplicate questions are not allowed" to R.string.error_quiz_duplicate_questions,
        "max attempts must be at least 1" to R.string.error_quiz_max_attempts_invalid,
        "cannot change questions on a quiz that already has student attempts" to R.string.error_quiz_locked_attempts,
        "cannot change questions on a live quiz once it has started" to R.string.error_live_locked_started,
        "live quiz schedule and timing cannot change" to R.string.error_live_locked_started,
        "ends_at must be after starts_at" to R.string.error_live_end_before_start,
        "starts_at must be in the future" to R.string.error_live_start_in_past,
        "total_time_sec must be between" to R.string.error_live_total_time_range,
        "total_time_sec cannot exceed the quiz window length" to R.string.error_live_total_exceeds_window,
        "default_time_per_question_sec must be between" to R.string.error_live_default_q_time_range,
        "max_violations must be between" to R.string.error_live_max_violations_range,
        "grace_minutes must be between" to R.string.error_live_grace_range,
        "require total_time_sec or per-question timing" to R.string.error_live_timing_rule_required,
        "cannot publish a live quiz once its start time has passed" to R.string.error_live_publish_past_start,
        "only draft quizzes can be deleted" to R.string.error_quiz_delete_only_draft,
        "cannot delete a quiz that has student attempts" to R.string.error_quiz_delete_only_draft,
        "publishing a quiz requires at least 1 active question" to R.string.error_quiz_publish_needs_question,
        "published or archived quizzes cannot return to draft status" to R.string.error_quiz_revert_to_draft,
        "cannot create a quiz in an archived subject" to R.string.error_archived_subject_quiz,
        "faculty can only edit their own quizzes" to R.string.error_forbidden,
        "faculty can only update status on their own quizzes" to R.string.error_forbidden,
        "faculty can only delete their own quizzes" to R.string.error_forbidden,
        "faculty can only view results for their own quizzes" to R.string.error_forbidden,
        "only active faculty or admins can view quiz results" to R.string.error_forbidden,
        "quiz not found" to R.string.error_not_found,
        "only active faculty or admins can" to R.string.error_forbidden,
        "faculty can only edit their own" to R.string.error_forbidden,
        "faculty can only remove their own" to R.string.error_forbidden,
        "question not found" to R.string.error_not_found,
        "payload too large" to R.string.error_image_too_large,
        "exceeded the maximum allowed size" to R.string.error_image_too_large,
        "mime type" to R.string.error_invalid_image_type,
        "row-level security policy" to R.string.error_forbidden,
        "permission denied" to R.string.error_forbidden,
        // Quiz & attempt RPCs
        "has not started yet" to R.string.error_quiz_not_started,
        "per-question time limit exceeded" to R.string.error_question_time_limit_exceeded,
        "attempt deadline exceeded" to R.string.error_time_limit_exceeded,
        "time limit exceeded" to R.string.error_time_limit_exceeded,
        "only save answers for the current question" to R.string.error_live_non_current_question,
        "forward-only" to R.string.error_live_forward_only,
        "already attempted this live quiz" to R.string.error_already_attempted,
        "answers are not available until the live quiz closes" to R.string.error_answers_locked,
        "answers are not available until the live quiz ends" to R.string.error_answers_locked,
        "answers are not available during a live quiz attempt" to R.string.error_answers_locked,
        "maximum attempts reached for this quiz" to R.string.error_no_attempts_left,
        "quiz is not published" to R.string.error_quiz_not_available,
        "quiz has no active questions" to R.string.error_quiz_not_available,
        "attempt is not in progress" to R.string.error_attempt_not_in_progress,
        "attempt has already been submitted" to R.string.error_attempt_not_in_progress,
        "cannot save answers on a finalized attempt" to R.string.error_attempt_not_in_progress,
        "attempt review is only available after submission" to R.string.error_attempt_not_submitted,
        "only the attempt owner" to R.string.error_forbidden,
        "attempt not found" to R.string.error_not_found,
        "question does not belong to this attempt" to R.string.error_not_found,
    )
}
