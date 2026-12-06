package com.devvardhan.sawal.fake

import com.devvardhan.sawal.core.time.TimeSource

class FakeTimeSource(
    var nowMillis: Long = 1_765_000_000_000L,
) : TimeSource {
    override fun currentTimeMillis(): Long = nowMillis

    fun advanceByMillis(deltaMs: Long) {
        nowMillis += deltaMs
    }

    fun advanceBySeconds(seconds: Long) {
        nowMillis += seconds * 1_000L
    }
}
