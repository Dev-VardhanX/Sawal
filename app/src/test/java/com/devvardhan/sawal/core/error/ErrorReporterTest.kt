package com.devvardhan.sawal.core.error

import com.devvardhan.sawal.domain.auth.GoogleSignInFailedException
import com.devvardhan.sawal.domain.auth.NoGoogleAccountException
import com.devvardhan.sawal.domain.image.ImageTooLargeException
import com.devvardhan.sawal.domain.importer.ImportFileTooLargeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ErrorReporterTest {

    private class RecordingErrorReporter : ErrorReporter {
        val recorded = mutableListOf<Pair<String, Throwable>>()
        override fun setUserContext(userId: String?, role: String?, appVersion: String) = Unit
        override fun recordUnexpected(area: String, throwable: Throwable) {
            recorded += area to throwable
        }
    }

    @Test
    fun `filter ignores cancellations, connectivity, validation, and 4xx client errors`() {
        assertFalse(ErrorReportingFilter.shouldReport(CancellationException("cancelled")))
        assertFalse(ErrorReportingFilter.shouldReport(UnknownHostException("offline")))
        assertFalse(ErrorReportingFilter.shouldReport(SocketTimeoutException("timeout")))
        assertFalse(ErrorReportingFilter.shouldReport(IllegalStateException("Backend is not configured")))
        assertFalse(ErrorReportingFilter.shouldReport(ImageTooLargeException()))
        assertFalse(ErrorReportingFilter.shouldReport(NoGoogleAccountException()))
        assertFalse(ErrorReportingFilter.shouldReport(GoogleSignInFailedException()))
        assertFalse(ErrorReportingFilter.shouldReport(ImportFileTooLargeException()))
        assertFalse(ErrorReportingFilter.shouldReport(ServerErrorException(400, "bad input")))
        assertFalse(ErrorReportingFilter.shouldReport(ServerErrorException(403, "forbidden")))
        assertFalse(ErrorReportingFilter.shouldReport(ServerErrorException(409, "conflict")))
    }

    @Test
    fun `filter reports unexpected 5xx server and serialization failures`() {
        assertTrue(ErrorReportingFilter.shouldReport(ServerErrorException(500, "internal error")))
        assertTrue(ErrorReportingFilter.shouldReport(SerializationException("unexpected json key")))
        assertTrue(ErrorReportingFilter.shouldReport(RuntimeException("unexpected state")))
    }

    @Test
    fun `reportedCall records unexpected error once and rethrows`() = runTest {
        val reporter = RecordingErrorReporter()
        val boom = SerializationException("bad schema")

        val caught = runCatching {
            reportedCall("quiz.refresh", reporter) {
                throw boom
            }
        }.exceptionOrNull()

        assertEquals(boom, caught)
        assertEquals(1, reporter.recorded.size)
        assertEquals("quiz.refresh", reporter.recorded.single().first)
    }

    @Test
    fun `reportedCall skips expected client and connectivity errors`() = runTest {
        val reporter = RecordingErrorReporter()

        runCatching {
            reportedCall("quiz.create", reporter) {
                throw ServerErrorException(422, "validation error")
            }
        }
        runCatching {
            reportedCall("subject.refresh", reporter) {
                throw UnknownHostException("no internet")
            }
        }

        assertTrue(reporter.recorded.isEmpty())
    }
}
