package com.yp.jupiter.playback

import com.yp.jupiter.core.TransitionMode
import com.yp.jupiter.core.TransitionSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Media-clock and gain policy only. These tests make no assumptions about decoder or sink timing. */
class FadeWindowTest {
    @Test
    fun everySliderValueUsesTheSameRampWithEitherGaplessSetting() {
        for (gapless in listOf(false, true)) for (seconds in 1..12) {
            val settings = TransitionSettings(gapless, crossfade = true, seconds = seconds)
            val window = checkNotNull(FadeWindow.resolve(settings, 35_000, 24_000))
            val length = seconds * 1_000L
            assertEquals(length, window.overlapMs)
            assertEquals(35_000 - length, window.startMs)
            val first = window.incomingGain(window.startMs, 0)
            assertTrue(first > 0f && first <= 1f / length)
            var previous = first
            for (elapsed in 1L..length) {
                val gain = window.incomingGain(window.startMs + elapsed, elapsed, previous)
                assertEquals(elapsed.toFloat() / length, gain, 0.000001f)
                assertTrue(gain in previous..1f)
                previous = gain
            }
            assertEquals(1f, previous, 0f)
        }
    }

    @Test
    fun disabledFadesAndUnresolvedDurationsUseTheChosenPlaylistPolicy() {
        for (gapless in listOf(false, true)) {
            val fallback = if (gapless) TransitionMode.GAPLESS else TransitionMode.SEQUENTIAL
            val off = TransitionSettings(gapless, crossfade = false)
            val on = off.copy(crossfade = true)
            assertNull(FadeWindow.resolve(off, 40_000, 40_000))
            assertEquals(fallback, off.plan(40_000, 40_000).mode)
            for (duration in listOf(Long.MIN_VALUE, -1L, 0L, 1L)) {
                assertNull(FadeWindow.resolve(on, duration, 40_000))
                assertNull(FadeWindow.resolve(on, 40_000, duration))
                assertEquals(fallback, on.plan(duration, 40_000).mode)
                assertEquals(fallback, on.plan(40_000, duration).mode)
            }
        }
    }

    @Test
    fun shortMiddleTrackCannotHaveTwoSimultaneousFadesButCanLeaveNoPreparationTime() {
        val settings = TransitionSettings(seconds = 12)
        for (middle in listOf(2L, 3L, 1_999L, 2_000L, 23_999L, 24_000L, 24_100L)) {
            val first = checkNotNull(FadeWindow.resolve(settings, 40_000, middle))
            val second = checkNotNull(FadeWindow.resolve(settings, middle, 40_000))
            assertEquals(minOf(12_000, middle / 2), first.overlapMs)
            assertEquals(first.overlapMs, second.overlapMs)
            assertTrue(first.overlapMs <= second.startMs)
            val spare = if (middle > 24_000) middle - 24_000 else middle % 2
            assertEquals(spare, second.startMs - first.overlapMs)
        }
    }

    @Test
    fun frozenClocksFreezeTheRampAndCorrectionsCannotTurnItBackwards() {
        val window = checkNotNull(FadeWindow.resolve(TransitionSettings(), 20_000, 20_000))
        // A has 3 s left, B has played 2 s.
        val gain = window.incomingGain(17_000, 2_000)
        assertEquals(0.4f, gain, 0f)
        repeat(1_000) { assertEquals(gain, window.incomingGain(17_000, 2_000, gain), 0f) }
        assertEquals(gain, window.incomingGain(16_980, 1_990, gain), 0f)
        assertTrue(window.incomingGain(17_020, 2_000, gain) > gain)
        assertTrue(window.incomingGain(17_000, 2_020, gain) > gain)
        assertEquals(1f, window.incomingGain(window.endMs, 4_996), 0f)
        assertEquals(1f, window.incomingGain(window.endMs - 3, 5_000), 0f)
    }
}
