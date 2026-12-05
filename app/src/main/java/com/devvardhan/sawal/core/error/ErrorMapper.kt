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

        val restException = causeChain(throwable).filterIsInstance<RestException>().firstOrNull()
        if (restException != null) {
            return mapRestException(restException)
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
        "college roll number is already registered" to R.string.error_duplicate_roll,
        "profiles_college_roll" to R.string.error_duplicate_roll,
        "has not started yet" to R.string.error_quiz_not_started,
        "time limit exceeded" to R.string.error_time_limit_exceeded,
        "already attempted this live quiz" to R.string.error_already_attempted,
        "answers are not available until the live quiz ends" to R.string.error_answers_locked,
    )
}

