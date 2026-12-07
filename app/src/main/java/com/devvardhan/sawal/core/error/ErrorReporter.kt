package com.devvardhan.sawal.core.error

import com.devvardhan.sawal.domain.auth.GoogleSignInFailedException
import com.devvardhan.sawal.domain.auth.GoogleTokenInvalidException
import com.devvardhan.sawal.domain.auth.NoGoogleAccountException
import com.devvardhan.sawal.domain.image.ImageTooLargeException
import com.devvardhan.sawal.domain.image.InvalidImageException
import com.devvardhan.sawal.domain.importer.ImportFileTooLargeException
import com.devvardhan.sawal.domain.importer.InvalidImportFileException
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.CancellationException

/**
 * Abstraction over crash and unexpected-error reporting.
 * Uses [NoOpErrorReporter] in debug builds and unit tests, and delegates
 * to Firebase Crashlytics in release builds.
 */
interface ErrorReporter {
    fun setUserContext(userId: String?, role: String?, appVersion: String)

    fun recordUnexpected(area: String, throwable: Throwable)
}

object NoOpErrorReporter : ErrorReporter {
    override fun setUserContext(userId: String?, role: String?, appVersion: String) = Unit

    override fun recordUnexpected(area: String, throwable: Throwable) = Unit
}

/**
 * Filters out expected cancellations, connectivity failures, timeouts, and 4xx/domain
 * validation exceptions so Crashlytics captures only unexpected non-user-facing errors.
 */
object ErrorReportingFilter {
    fun shouldReport(throwable: Throwable): Boolean {
        if (throwable is CancellationException) return false
        if (ErrorMapper.isConnectivityError(throwable) || ErrorMapper.isTimeoutError(throwable)) {
            return false
        }
        val chain = generateSequence(throwable) { it.cause }.take(16).toList()
        val isExpectedClientOrConfig = chain.any { cause ->
            (cause is IllegalStateException && cause.message == "Backend is not configured") ||
                cause is InvalidImageException ||
                cause is ImageTooLargeException ||
                cause is NoGoogleAccountException ||
                cause is GoogleTokenInvalidException ||
                cause is GoogleSignInFailedException ||
                cause is ImportFileTooLargeException ||
                cause is InvalidImportFileException ||
                (cause is RestException && cause.statusCode in 400..499) ||
                (cause is ServerErrorException && cause.statusCode in 400..499)
        }
        return !isExpectedClientOrConfig
    }
}

/**
 * Wraps a repository boundary call so unexpected failures are reported via
 * [ErrorReporter] before rethrowing to callers.
 */
suspend inline fun <T> reportedCall(
    area: String,
    errorReporter: ErrorReporter,
    crossinline block: suspend () -> T,
): T {
    return try {
        block()
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        if (ErrorReportingFilter.shouldReport(throwable)) {
            errorReporter.recordUnexpected(area, throwable)
        }
        throw throwable
    }
}
