package com.yp.jupiter.data

import com.yp.jupiter.core.Checkpoint
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.ListeningEvent
import com.yp.jupiter.core.PlayId
import com.yp.jupiter.core.QueueEntry
import com.yp.jupiter.core.QueueState
import com.yp.jupiter.core.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoragePoliciesTest {
    private val first = EntryId("1")
    private val second = EntryId("2")
    private val track = TrackId(7)
    private val queue = QueueState(
        entries = listOf(QueueEntry(first, track), QueueEntry(second, track)),
        order = listOf(second, first),
    )

    @Test
    fun repeatedTracksKeepTheirIndependentOccurrences() {
        assertEquals(
            listOf(QueueRow("1", 7, 0, 1), QueueRow("2", 7, 1, 0)),
            queue.rows(),
        )
        assertNull(queue.copy(current = EntryId("gone")).rows())
        assertNull(queue.copy(order = listOf(first, first)).rows())
        assertNull(queue.copy(order = listOf(first)).rows())
        assertNull(queue.copy(entries = List(2) { QueueEntry(second, track) }).rows())
    }

    @Test
    fun challengeEvidenceSurvivesDuplicateCheckpointsAndShuffleChanges() {
        val start = ListeningEvent(PlayId("play"), track, startedAtMs = 1, durationMs = 20_000)
        val shuffled = Checkpoint(queue = queue.copy(shuffle = true))
        val initial = checkNotNull(start.row(first, shuffled, null))
        assertTrue(initial.shuffled)
        assertFalse(initial.finished || initial.interrupted)
        val paused = checkNotNull(start.advance(500).row(first, Checkpoint(interruption = true), initial))
        assertTrue(paused.interrupted && paused.shuffled)
        assertFalse(paused.finished)
        val end = start.advance(20_000)
        val finished = checkNotNull(end.row(first, Checkpoint(naturalEnd = true), paused))
        assertTrue(finished.finished && finished.shuffled && finished.interrupted)
        assertEquals(finished, end.row(first, Checkpoint(), finished))
    }

    @Test
    fun qualificationFollowsElapsedListeningEvenAcrossSeeksAndDurationCorrections() {
        val start = ListeningEvent(PlayId("play"), track, startedAtMs = 1, durationMs = 7_001)
        val short = checkNotNull(start.advance(3_500).row(first, Checkpoint(positionMs = 7_000), null))
        assertFalse(short.qualified)
        val qualified = checkNotNull(short.event().advance(1).row(first, Checkpoint(positionMs = 10), short))
        assertTrue(qualified.qualified)
        val corrected = qualified.event().copy(durationMs = 10_000, qualified = false)
        assertTrue(checkNotNull(corrected.row(first, Checkpoint(positionMs = 10), qualified)).qualified)
        assertNull(short.event().row(first, Checkpoint(positionMs = 100), qualified))
        assertNull(corrected.row(second, Checkpoint(positionMs = 10), qualified))
        assertNull(corrected.copy(track = TrackId(8)).row(first, Checkpoint(positionMs = 10), qualified))
        assertNull(corrected.copy(startedAtMs = 2).row(first, Checkpoint(positionMs = 10), qualified))
    }

    @Test
    fun qualificationSurvivesAnUpwardDurationCorrectionBeforeFirstSave() {
        val start = ListeningEvent(PlayId("play"), track, startedAtMs = 1, durationMs = 5_000)
        val corrected = start.advance(2_500).advance(elapsedMs = 100, duration = 90_000)
        assertTrue(checkNotNull(corrected.row(first, Checkpoint(positionMs = 2_600), null)).qualified)
    }

    @Test
    fun unknownDurationUsesThirtySecondsUntilDurationBecomesKnown() {
        val start = ListeningEvent(PlayId("play"), track, startedAtMs = 1)
        val pending = checkNotNull(start.advance(29_999).row(first, Checkpoint(positionMs = 0), null))
        assertFalse(pending.qualified)
        assertTrue(checkNotNull(pending.event().advance(1).row(first, Checkpoint(positionMs = 0), pending)).qualified)
        assertTrue(checkNotNull(pending.event().copy(durationMs = 40_000).row(first, Checkpoint(positionMs = 0), pending)).qualified)
    }

    @Test
    fun playlistNameKeysProtectFavoritesAndNormalizeUnicode() {
        assertNull(playlistNameKey("   "))
        assertNull(playlistNameKey("  УЛЮБЛЕНІ  "))
        assertNull(playlistNameKey("Favorites"))
        assertEquals(playlistNameKey("Київ"), playlistNameKey(" КИІ\u0308В  "))
        assertEquals(playlistNameKey("Café"), playlistNameKey("cafe\u0301"))
    }
}
