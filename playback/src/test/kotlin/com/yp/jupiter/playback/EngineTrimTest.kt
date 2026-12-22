package com.yp.jupiter.playback

import org.junit.Assert.assertEquals
import org.junit.Test

/** Packet arithmetic only. EngineFormatTest exercises the decoder and actual AudioTrack writes. */
class EngineTrimTest {
    @Test
    fun packetTimestampsRetainSubMillisecondPrecision() {
        assertEquals(648L, opusFrames(13_500))
        assertEquals(30_408L, opusFrames(633_500))
        // Ogg timestamps truncate fractional microseconds, including non-default pre-skip values.
        for (frame in listOf(1L, 2L, 3L, 119L, 280L, 65_535L, 48_000L * 60 * 60 * 5 + 1)) {
            assertEquals(frame, opusFrames(frame * 1_000 / 48))
        }
        assertEquals(-1L, opusFrames(-1))
        assertEquals(-1L, opusFrames(Long.MAX_VALUE))
    }

    @Test
    fun clipsOnlyTheConfirmedPacketWithTheExpectedPreSkip() {
        val boundary = OpusBoundary(preSkip = 312)
        boundary.observe(start = 29_760, frames = 960, finalGranule = 31_032)
        assertEquals(0, boundary.padding(decodedFrames = 29_448, bufferFrames = 960))
        boundary.observe(start = 30_720, frames = 960, finalGranule = 31_032)
        assertEquals(648, boundary.padding(decodedFrames = 30_408, bufferFrames = 960))
        // A decoder may batch multiple complete packets ending at the exact same frame.
        assertEquals(648, boundary.padding(29_448, 1_920))
        // Already trimmed, partial packet, a seek, and a decoder that omitted pre-skip.
        assertEquals(0, boundary.padding(30_408, 312))
        assertEquals(0, boundary.padding(30_888, 480))
        assertEquals(0, boundary.padding(14_400, 960))
        assertEquals(0, boundary.padding(30_720, 960))
    }

    @Test
    fun singleShortPacketAndOtherPacketSizesUseDeclaredGranules() {
        val first = OpusBoundary(preSkip = 280)
        first.observe(start = 0, frames = 480, finalGranule = 400)
        assertEquals(80, first.padding(0, 200))
        val last = OpusBoundary(preSkip = 0)
        last.observe(start = 1_920, frames = 2_880, finalGranule = 4_799)
        assertEquals(1, last.padding(1_920, 2_880))
    }

    @Test
    fun absentInvalidAndExactlyAlignedGranulesDoNotInventPadding() {
        for (granule in listOf(-1L, 0L, 312L, 960L, 1_920L, 2_880L)) {
            val boundary = OpusBoundary(preSkip = 312)
            boundary.observe(start = 960, frames = 960, finalGranule = granule)
            assertEquals(0, boundary.padding(648, 960))
        }
    }
}
