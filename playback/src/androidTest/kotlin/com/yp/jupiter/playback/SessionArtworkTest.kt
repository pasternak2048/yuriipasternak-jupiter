package com.yp.jupiter.playback

import androidx.media3.common.util.UnstableApi
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.*
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

@UnstableApi
class SessionArtworkTest {
    @Test fun sessionAdvancesBetweenUpdatesAndPublishesSeeksAndPause() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val track = Track(TrackId(1), "A", "", "", "", "", 10_000, 0, 1)
        val state = PlaybackState(QueueState(listOf(QueueEntry(EntryId("a"), track.id))),
            track, positionMs = 500, playing = true, playWhenReady = true)
        lateinit var player: SessionPlayer
        instrumentation.runOnMainSync {
            player = SessionPlayer({}, {})
            player.publish(state, progressOnly = false)
            check(player.isPlaying)
        }
        Thread.sleep(250)
        instrumentation.runOnMainSync {
            try {
                check(player.currentPosition >= 700) { "Position stalled at ${player.currentPosition}" }
                player.publish(state.copy(positionMs = 750), progressOnly = true)
                player.publish(state.copy(positionMs = 4500), progressOnly = false)
                check(player.currentPosition >= 4500)
                player.publish(state.copy(positionMs = 4550, playing = false, playWhenReady = false), false)
                check(!player.isPlaying && player.currentPosition == 4550L)
            } finally {
                player.release()
            }
        }
    }

    @Test fun currentCoverIsPublishedAndLateCoverCannotReplaceNextTrack() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val player = SessionPlayer({}, {})
            val a = Track(TrackId(1), "A", "", "", "", "", 10000, 0, 1)
            val b = a.copy(id = TrackId(2), title = "B")
            fun select(track: Track) {
                val entry = QueueEntry(EntryId(track.title), track.id)
                player.publish(PlaybackState(QueueState(listOf(entry)), track), progressOnly = false)
            }
            try {
                select(a)
                val bytes = byteArrayOf(1, 2, 3)
                player.publishArtwork(a, bytes)
                assertArrayEquals(bytes, player.mediaMetadata.artworkData)
                select(b)
                player.publishArtwork(a, bytes)
                assertNull(player.mediaMetadata.artworkData)
            } finally {
                player.release()
            }
        }
    }
}
