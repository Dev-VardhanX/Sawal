package com.devvardhan.sawal.core.error

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.util.UiText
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
            UiText.Resource(R.string.error_duplicate_roll),
            ErrorMapper.mapHttpError(409, "College roll number is already registered"),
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
}
