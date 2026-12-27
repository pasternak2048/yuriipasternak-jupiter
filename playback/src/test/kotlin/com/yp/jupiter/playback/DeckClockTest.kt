package com.yp.jupiter.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class DeckClockTest {
    @Test fun prefilledDeckTargetsInsideMixerWindowAcrossColdStartPhases() {
        for (startup in listOf(195_960_000L, 235_670_000L)) {
            val clock = DeckClock.Anchor(0, startup, 0, 0, 40_000_000, startup - 188_000_000)
            assertEquals(174_666_667L, clock.leadNs(80_000_000))
            assertEquals(startup, clock.leadNs(0))
            assertEquals(startup - 40_000_000, clock.copy(drainOriginNs = startup).leadNs(80_000_000))
        }
    }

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
