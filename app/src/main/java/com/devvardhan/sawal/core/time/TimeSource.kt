package com.devvardhan.sawal.core.time

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.OffsetDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Abstraction over device wall clock so countdowns, debounces, and retry windows
 * are deterministic and testable.
 */
interface TimeSource {
    fun currentTimeMillis(): Long
}

@Singleton
class SystemTimeSource @Inject constructor() : TimeSource {
    override fun currentTimeMillis(): Long = System.currentTimeMillis()
}

/**
 * Tracks `(serverTime - deviceTime)` offset from server responses (`get_server_time()`
 * and attempt payloads). Countdowns always use `deviceTime + offset` for display;
 * the server enforces every real cutoff.
 */
@Singleton
class ServerClock @Inject constructor(
    private val timeSource: TimeSource,
) {
    private val _offsetMillis = MutableStateFlow(0L)
    val offsetMillis: StateFlow<Long> = _offsetMillis.asStateFlow()

    fun nowMillis(): Long = timeSource.currentTimeMillis() + _offsetMillis.value

    fun deviceNowMillis(): Long = timeSource.currentTimeMillis()

    fun updateFromServerMillis(serverMillis: Long) {
        _offsetMillis.value = serverMillis - timeSource.currentTimeMillis()
    }

    fun updateFromServerIso(serverIso: String?): Boolean {
        val parsed = parseIsoToEpochMillis(serverIso) ?: return false
        updateFromServerMillis(parsed)
        return true
    }

    suspend fun refreshFromServer(fetchServerIso: suspend () -> String): Boolean =
        try {
            updateFromServerIso(fetchServerIso())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }

    companion object {
        fun parseIsoToEpochMillis(raw: String?): Long? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            return runCatching {
                OffsetDateTime.parse(trimmed).toInstant().toEpochMilli()
            }.recoverCatching {
                Instant.parse(trimmed).toEpochMilli()
            }.getOrNull()
        }
    }
}
