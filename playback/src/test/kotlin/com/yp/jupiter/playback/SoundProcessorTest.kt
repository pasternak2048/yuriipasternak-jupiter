package com.yp.jupiter.playback

import com.yp.jupiter.core.ReplayGainMode
import com.yp.jupiter.core.SoundSettings
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class SoundProcessorTest {
    @Test fun selectionFallbackAndPeakProtection() {
        val tags = GainTags()
        val album = SoundSettings(ReplayGainMode.ALBUM)
        tags.read("REPLAYGAIN_TRACK_GAIN", "NaN")
        assertEquals(1.0, tags.level(album), 0.0)
        tags.read("replaygain_track_gain", "+6.02 dB")
        tags.read("REPLAYGAIN_TRACK_PEAK", "0.8")
        assertEquals(1.25, tags.level(album), .001)
        tags.read("REPLAYGAIN_ALBUM_GAIN", "-6.02 dB")
        assertEquals(.5, tags.level(album), .001)
        assertEquals(2.0, tags.level(SoundSettings(ReplayGainMode.TRACK, false)), .001)
        assertFalse(SoundProcessor(48000, 2, false).active(SoundSettings(), tags))
    }

    @Test fun eachBandBoostsItsCenterWithoutBleedingIntoTheOtherChannel() {
        listOf(60, 230, 910, 3600, 14000).forEachIndexed { index, hz ->
            val processor = SoundProcessor(48000, 2, true)
            val settings = SoundSettings(equalizer = true, bands = List(5) { if (it == index) 6 else 0 })
            assertTrue(processor.active(settings, GainTags()))
            val input = ByteBuffer.allocate(4800 * 8)
            repeat(4800) { input.putFloat((sin(2 * PI * hz * it / 48000) * .1).toFloat()).putFloat(0f) }
            input.flip()
            val result = ByteBuffer.allocate(input.capacity())
            processor.process(input, result)
            assertEquals(0, input.position())
            for (i in 4000 until 4800) {
                assertEquals(input.getFloat(i * 8) * 1.995f, result.getFloat(i * 8), .001f)
                assertEquals(0f, result.getFloat(i * 8 + 4), 0f)
            }
        }
    }
}
