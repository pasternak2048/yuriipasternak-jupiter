package com.yp.jupiter.core

import org.junit.Assert.*
import org.junit.Test

class PoliciesTest {
    @Test fun allSettingsAndLimits() {
        for (seconds in 1..12) {
            for (gapless in listOf(true, false)) {
                val fade = TransitionSettings(gapless, true, seconds)
                assertEquals(TransitionPlan(TransitionMode.CROSSFADE, seconds * 1000L), fade.plan(60000, 60000))
                assertEquals(1000L, fade.plan(60000, 2000).overlapMs)
                val fallback = if (gapless) TransitionMode.GAPLESS else TransitionMode.SEQUENTIAL
                assertEquals(fallback, fade.plan(-1, 4000).mode)
                assertEquals(fallback, fade.copy(crossfade = false).plan(8000, 8000).mode)
            }
        }
        for (invalid in listOf(0, 13)) {
            assertThrows(IllegalArgumentException::class.java) { TransitionSettings(seconds = invalid) }
        }
    }

    @Test fun qualifyingUsesElapsedAudioIncludingOddDurationAndUnknownEnd() {
        assertFalse(qualifies(29_999, 360_000))
        assertTrue(qualifies(30_000, 360_000))
        assertFalse(qualifies(5_000, 10_001))
        assertTrue(qualifies(5_001, 10_001))
        assertFalse(qualifies(0, 1))
        assertFalse(qualifies(0, 0))
        assertTrue(qualifies(30_000, -1))
        val start = ListeningEvent(PlayId("one"), TrackId(4), 10)
        val resumed = start.advance(2000).advance(3000, 10000)
        assertEquals(5000L, resumed.listenedMs)
        assertTrue(resumed.qualified)
        assertTrue(resumed.advance(0, 20000).qualified)
        assertEquals(start.id, resumed.id)
    }

    @Test fun restoredQueueIsPausedAndKeepsDuplicateOccurrenceAndPosition() {
        val first = QueueEntry(EntryId("a"), TrackId(9))
        val second = first.copy(id = EntryId("b"))
        val q = QueueState(listOf(first, second), listOf(second.id, first.id), second.id, shuffle = true, repeat = true)
        val state = PlaybackState.restored(Checkpoint(8, q, 4200), null)
        assertFalse(state.playing)
        assertEquals(q, state.queue)
        assertEquals(4200L, state.positionMs)
        assertEquals(second.id, state.queue.current)
    }
}
