package com.yp.jupiter.app

import android.graphics.BitmapFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import org.junit.Assert.*
import org.junit.Test

class PlanetArtworkTest {
    @Test fun stableAcrossAlbumAndSessionSizes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val art = PlanetArtwork(context)
        val track = Track(TrackId(1), "Song", "A", "North", "", "Music", 1000, 0, 0)
        val png = art.render(track, 512)
        assertArrayEquals(png, art.render(track.copy(id = TrackId(2), artist = "B"), 512))
        val other = art.render(track.copy(album = "Afterglow"), 512)
        assertFalse(png.contentEquals(other))
        val thumb = art.render(track, 96)
        assertEquals(96, BitmapFactory.decodeByteArray(thumb, 0, thumb.size).width)
        if (InstrumentationRegistry.getArguments().getString("screenshots") == "true") {
            listOf(png, other, thumb).forEachIndexed { i, data ->
                context.openFileOutput("planet$i.png", 0).use { it.write(data) }
            }
        }
    }
}
