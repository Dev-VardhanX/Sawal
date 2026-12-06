package com.devvardhan.sawal.core.time

import com.devvardhan.sawal.fake.FakeTimeSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerClockTest {

    @Test
    fun `computes positive and negative server clock offset from device time`() {
        val fakeTime = FakeTimeSource(nowMillis = 1_765_000_000_000L)
        val clock = ServerClock(fakeTime)

        // Server is 15 seconds ahead of device clock
        clock.updateFromServerMillis(1_765_000_015_000L)
        assertEquals(15_000L, clock.offsetMillis.value)
        assertEquals(1_765_000_015_000L, clock.nowMillis())

        fakeTime.advanceBySeconds(5)
        assertEquals(1_765_000_020_000L, clock.nowMillis())

        // Server is 8 seconds behind device clock
        clock.updateFromServerMillis(fakeTime.nowMillis - 8_000L)
        assertEquals(-8_000L, clock.offsetMillis.value)
        assertEquals(fakeTime.nowMillis - 8_000L, clock.nowMillis())
    }

    @Test
    fun `parses ISO8601 UTC timestamps with Z or +00 00 offset`() = runTest {
        val fakeTime = FakeTimeSource(nowMillis = 1_765_022_400_000L) // 2026-12-06T12:00:00Z
        val clock = ServerClock(fakeTime)

        val expected = ServerClock.parseIsoToEpochMillis("2026-12-06T12:00:10Z")
        val withOffset = ServerClock.parseIsoToEpochMillis("2026-12-06T12:00:10+00:00")
        assertEquals(expected, withOffset)
        assertNull(ServerClock.parseIsoToEpochMillis("not-a-timestamp"))

        val refreshed = clock.refreshFromServer { "2026-12-06T12:00:10.000000+00:00" }
        assertTrue(refreshed)
        assertEquals(expected, clock.nowMillis())

        val failed = clock.refreshFromServer { throw IllegalStateException("offline") }
        assertFalse(failed)
        // Retains previous offset when refresh fails
        assertEquals(expected, clock.nowMillis())
    }
}
