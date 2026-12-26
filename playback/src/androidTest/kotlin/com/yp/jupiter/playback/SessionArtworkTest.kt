package com.yp.jupiter.playback

import androidx.media3.common.util.UnstableApi
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.*
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

@UnstableApi
class SessionArtworkTest {
    @Test fun currentCoverIsPublishedAndLateCoverCannotReplaceNextTrack() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val player = SessionPlayer({}, {})
            val a = Track(TrackId(1), "A", "", "", "", "", 10000, 0, 1)
            val b = a.copy(id = TrackId(2), title = "B")
            fun select(track: Track) {
                val entry = QueueEntry(EntryId(track.title), track.id)
                player.publish(PlaybackState(QueueState(listOf(entry)), track), true)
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
