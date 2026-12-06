package com.devvardhan.sawal.core.error

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.auth.GoogleSignInFailedException
import com.devvardhan.sawal.domain.auth.GoogleTokenInvalidException
import com.devvardhan.sawal.domain.auth.NoGoogleAccountException
import com.devvardhan.sawal.domain.image.ImageTooLargeException
import com.devvardhan.sawal.domain.image.InvalidImageException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ErrorMapperTest {

    @Test
    fun `maps unknown host and connect exceptions to no internet`() {
        val unknownHost = UnknownHostException("api.example.invalid")
        val connect = ConnectException("Connection refused")
        val noRoute = NoRouteToHostException("No route")

        assertTrue(ErrorMapper.isConnectivityError(unknownHost))
        assertTrue(ErrorMapper.isConnectivityError(connect))
        assertTrue(ErrorMapper.isConnectivityError(noRoute))

        assertEquals(UiText.Resource(R.string.error_no_internet), ErrorMapper.map(unknownHost))
        assertEquals(UiText.Resource(R.string.error_no_internet), ErrorMapper.map(connect))
        assertEquals(UiText.Resource(R.string.error_no_internet), ErrorMapper.map(noRoute))
    }

    @Test
    fun `maps wrapped connectivity exception in cause chain to no internet`() {
        val wrapped = IllegalStateException("outer", UnknownHostException("offline"))

        assertTrue(ErrorMapper.isConnectivityError(wrapped))
        assertEquals(UiText.Resource(R.string.error_no_internet), ErrorMapper.map(wrapped))
    }

    @Test
    fun `maps socket timeout to timeout error and not connectivity error`() {
        val timeout = SocketTimeoutException("Read timed out")

        assertTrue(ErrorMapper.isTimeoutError(timeout))
        assertFalse(ErrorMapper.isConnectivityError(timeout))
        assertEquals(UiText.Resource(R.string.error_timeout), ErrorMapper.map(timeout))
    }

    @Test
    fun `maps unknown runtime exception to generic error without leaking raw message`() {
        val secretLeak = RuntimeException("FATAL: relation quiz_answer_keys failed")

        assertEquals(UiText.Resource(R.string.error_generic), ErrorMapper.map(secretLeak))
    }

    @Test
    fun `maps domain server messages to friendly resources`() {
        assertEquals(
            UiText.Resource(R.string.error_invalid_credentials),
            ErrorMapper.mapHttpError(400, "Invalid login credentials"),
        )
        assertEquals(
            UiText.Resource(R.string.error_email_already_registered),
            ErrorMapper.mapHttpError(422, "User already registered"),
        )
        assertEquals(
            UiText.Resource(R.string.error_email_not_confirmed),
            ErrorMapper.mapHttpError(400, "Email not confirmed"),
        )
        assertEquals(
            UiText.Resource(R.string.error_duplicate_roll),
            ErrorMapper.mapHttpError(409, "College roll number is already registered"),
        )
        assertEquals(
            UiText.Resource(R.string.error_invalid_year),
            ErrorMapper.mapHttpError(400, "Year must be between 1 and 4"),
        )
        assertEquals(
            UiText.Resource(R.string.error_profile_already_completed),
            ErrorMapper.mapHttpError(403, "Profile has already been completed and cannot be changed"),
        )
        assertEquals(
            UiText.Resource(R.string.error_forbidden),
            ErrorMapper.mapHttpError(403, "Only active admins can review faculty accounts"),
        )
        assertEquals(
            UiText.Resource(R.string.error_not_pending_faculty),
            ErrorMapper.mapHttpError(400, "Target user is not a pending faculty request"),
        )
        assertEquals(
            UiText.Resource(R.string.error_quiz_not_started),
            ErrorMapper.mapHttpError(400, "Live quiz has not started yet"),
        )
        assertEquals(
            UiText.Resource(R.string.error_time_limit_exceeded),
            ErrorMapper.mapHttpError(400, "Submission rejected: time limit exceeded"),
        )
        assertEquals(
            UiText.Resource(R.string.error_already_attempted),
            ErrorMapper.mapHttpError(409, "You have already attempted this live quiz"),
        )
        assertEquals(
            UiText.Resource(R.string.error_answers_locked),
            ErrorMapper.mapHttpError(403, "Answers are not available until the live quiz ends"),
        )
        assertEquals(
            UiText.Resource(R.string.error_duplicate_subject),
            ErrorMapper.mapHttpError(409, "subjects_branch_sem_name_active_uidx"),
        )
        assertEquals(
            UiText.Resource(R.string.error_duplicate_unit),
            ErrorMapper.mapHttpError(409, "units_subject_name_lower_uidx"),
        )
        assertEquals(
            UiText.Resource(R.string.error_year_semester_mismatch),
            ErrorMapper.mapHttpError(400, "subjects_year_matches_semester_chk"),
        )
        assertEquals(
            UiText.Resource(R.string.error_merge_same_subject),
            ErrorMapper.mapHttpError(400, "Cannot merge a subject into itself"),
        )
        assertEquals(
            UiText.Resource(R.string.error_forbidden),
            ErrorMapper.mapHttpError(403, "new row violates row-level security policy"),
        )
        assertEquals(
            UiText.Resource(R.string.error_question_time_limit_range),
            ErrorMapper.mapHttpError(400, "Per-question time limit must be between 5 and 600 seconds"),
        )
        assertEquals(
            UiText.Resource(R.string.error_invalid_image_path),
            ErrorMapper.mapHttpError(400, "Question image_url must be a relative storage path, not a URL"),
        )
        assertEquals(
            UiText.Resource(R.string.error_invalid_image),
            ErrorMapper.map(InvalidImageException()),
        )
        assertEquals(
            UiText.Resource(R.string.error_image_too_large),
            ErrorMapper.map(ImageTooLargeException()),
        )
        assertEquals(
            UiText.Resource(R.string.error_quiz_locked_attempts),
            ErrorMapper.mapHttpError(400, "Cannot change questions on a quiz that already has student attempts"),
        )
        assertEquals(
            UiText.Resource(R.string.error_question_used_in_published_quiz),
            ErrorMapper.mapHttpError(403, "Cannot remove question because it is used in a published quiz"),
        )
        assertEquals(
            UiText.Resource(R.string.error_quiz_publish_needs_question),
            ErrorMapper.mapHttpError(400, "Publishing a quiz requires at least 1 active question"),
        )
        assertEquals(
            UiText.Resource(R.string.error_no_attempts_left),
            ErrorMapper.mapHttpError(400, "Maximum attempts reached for this quiz"),
        )
        assertEquals(
            UiText.Resource(R.string.error_quiz_not_available),
            ErrorMapper.mapHttpError(403, "Quiz is not published"),
        )
        assertEquals(
            UiText.Resource(R.string.error_attempt_not_in_progress),
            ErrorMapper.mapHttpError(400, "Attempt is not in progress"),
        )
    }

    @Test
    fun `maps http status codes to friendly resources`() {
        assertEquals(UiText.Resource(R.string.error_unauthorized), ErrorMapper.mapHttpError(401, ""))
        assertEquals(UiText.Resource(R.string.error_forbidden), ErrorMapper.mapHttpError(403, ""))
        assertEquals(UiText.Resource(R.string.error_not_found), ErrorMapper.mapHttpError(404, ""))
        assertEquals(UiText.Resource(R.string.error_conflict), ErrorMapper.mapHttpError(409, ""))
        assertEquals(UiText.Resource(R.string.error_invalid_input), ErrorMapper.mapHttpError(422, ""))
        assertEquals(UiText.Resource(R.string.error_rate_limited), ErrorMapper.mapHttpError(429, ""))
        assertEquals(UiText.Resource(R.string.error_server), ErrorMapper.mapHttpError(503, ""))
        assertEquals(UiText.Resource(R.string.error_generic), ErrorMapper.mapHttpError(418, ""))
    }

    @Test
    fun `maps google auth and id token errors to friendly strings`() {
        assertEquals(UiText.Resource(R.string.error_no_google_account), ErrorMapper.map(NoGoogleAccountException()))
        assertEquals(UiText.Resource(R.string.error_google_token_invalid), ErrorMapper.map(GoogleTokenInvalidException()))
        assertEquals(UiText.Resource(R.string.error_google_sign_in_failed), ErrorMapper.map(GoogleSignInFailedException()))
        assertEquals(
            UiText.Resource(R.string.error_google_token_invalid),
            ErrorMapper.mapHttpError(400, "Unacceptable audience in id_token"),
        )
        assertEquals(
            UiText.Resource(R.string.error_google_token_invalid),
            ErrorMapper.mapHttpError(400, "Invalid ID token"),
        )
    }
}
