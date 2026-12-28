package com.yp.jupiter.playback

import org.junit.Assert.*
import org.junit.Test

class PresentationSyncTest {
    private val sync = PresentationSync(48000)
    private val now = 2_000_000_000L

    @Test fun extrapolatesPresentationTimeAndAppliesCorrectionOnce() {
        assertTrue(sync.shouldPoll("a", now))
        sync.anchor(48000, 38400, now - 50_000_000, now)
        assertEquals(38400L, sync.frame(48000, 50, now))
        assertFalse(sync.shouldPoll("a", now + 30_000_000))
        assertTrue(sync.shouldPoll("b", now + 40_000_000))
        assertEquals(46800L, sync.frame(48000, -100, now + 40_000_000))
        assertFalse(sync.shouldPoll(null, now + 50_000_000))
    }

    @Test fun doesNotDoubleDelayAnAlreadySynchronizedHead() {
        sync.shouldPoll("a", now)
        sync.anchor(48000, 47520, now - 10_000_000, now)
        assertEquals(48000L, sync.frame(48000, 0, now))
    }

    @Test fun ignoresStaleSamplesAndLimitsTimingJumps() {
        sync.shouldPoll("a", now)
        sync.anchor(48000, 10000, now - 700_000_000L, now)
        sync.anchor(96000, 14400, now, now)
        assertEquals(42000L, sync.frame(48000, 0, now))
        assertEquals(41616L, sync.frame(48000, 500, now + 32_000_000))
        sync.clear()
        assertEquals(18000L, sync.frame(48000, 500, now))
    }
}
