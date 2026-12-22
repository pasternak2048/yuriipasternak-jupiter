package com.yp.jupiter.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class DeckClockTest {
    @Test fun regularPollingAloneIsInsufficientEvidenceOfAnOutputCycle() {
        val cadence = OutputCadence()
        repeat(4) { cadence.record(3840) }
        assertEquals(0, cadence.frames)
        cadence.record(5760)
        assertEquals(1920, cadence.frames)
        cadence.record(960)
        assertEquals(960, cadence.frames)
    }

    @Test fun onlyAPrefilledSuccessorCanRecoverOneMeasuredStartupCycle() {
        val start = DeckClock.Anchor(1_000_000_000L, 1_210_000_000L, 1_450_000_000L, 0, 40_000_000)
        assertEquals(170_000_000L, start.leadNs(100_000_000))
        assertEquals(210_000_000L, start.leadNs(0))
        assertEquals(210_000_000L, start.copy(prefillNs = 60_000_000).leadNs(100_000_000))
        assertEquals(210_000_000L, start.copy(cadenceNs = 100_000_000).leadNs(100_000_000))
        assertEquals(240L, start.positionMs(start.sampleNs))
        assertEquals(0L, start.positionMs(start.playNs))
    }
}
