package com.yp.jupiter.playback

import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.TransitionSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class EngineFormatTest {
    private val files = EngineFixtures()

    @After fun cleanUp() = files.close()

    @Test
    fun matchedFlacAndMixedLosslessPairsPreserveEveryPcmFrame() = runBlocking {
        verifyPair("flac", "flac", lossless = true)
        verifyPair("wav", "flac", lossless = true)
        verifyPair("flac", "wav", lossless = true)
    }

    @Test fun vbrMp3AndAacEditListDecodeAndAdvance() = runBlocking {
        verifyPair("mp3", "mp3")
        verifyPair("m4a", "m4a")
        verifyPair("mp3", "m4a")
        verifyPair("m4a", "mp3")
    }

    @Test fun oggOpusAndMixedFlacDecodeAndAdvance() = runBlocking {
        verifyPair("ogg", "ogg")
        verifyPair("flac", "ogg")
        verifyPair("ogg", "flac")
    }

    @Test
    fun nonzeroOpusStartAndSeekIntoFlac() = runBlocking {
        val a = files.encoded(0, "ogg")
        val b = files.encoded(1, "flac")
        val reference = ByteBuffer.wrap(files.referencePcm(0)).order(LITTLE_ENDIAN).asShortBuffer()
        val flac = files.referencePcm(1)
        val results = mutableListOf<String>()
        var passed = true
        for ((targetMs, seek) in listOf(200 to false, 320 to true, 327 to true)) {
            EngineRun.run {
                engine.load(a, if (seek) 0 else targetMs.toLong(), play = seek)
                engine.plan(b, TransitionSettings(crossfade = false))
                if (seek) {
                    await("Opus before seek") { engine.positionMs >= 100 && engine.playing }
                    engine.seek(targetMs.toLong())
                } else {
                    await("paused Opus restore") { !engine.buffering }
                    assertFalse(engine.playing)
                    assertFalse(engine.playWhenReady)
                    assertEquals(targetMs.toLong(), engine.positionMs)
                    engine.play()
                }
                await("Opus to FLAC after $targetMs ms") { ends == 1 }
                assertEquals(b.entry, handoffs.single().entry)
                val outputs = decks.single()
                val actual = outputs.last().captured()
                val join = actual.size - flac.size
                assertTrue(join > 0)
                assertArrayEquals(flac, actual.copyOfRange(join, actual.size))
                val delta = join / 2 - (640 - targetMs) * 48
                // Matching counts can hide lost content replaced by the final packet's
                // padding. Compare the last 20 ms to the source triangle (443 units/frame).
                val pcm = ByteBuffer.wrap(actual).order(LITTLE_ENDIAN).asShortBuffer()
                val window = 960
                val rms = sqrt((1..window).sumOf { n ->
                    val error = pcm[join / 2 - n] - reference[reference.limit() - n]
                    error.toDouble() * error
                } / window)
                results += "start=$targetMs seek=$seek outputs=${outputs.map { it.bytesWritten / 2 }} delta=$delta rms=$rms"
                if (abs(delta) > 1 || rms > 443) passed = false
            }
        }
        assertTrue(results.joinToString(), passed)
    }

    private suspend fun verifyPair(from: String, to: String, lossless: Boolean = false) {
        val a = files.encoded(0, from)
        val b = files.encoded(1, to)
        val reference = files.referencePcm(0) + files.referencePcm(1)
        val cell = "${from}_$to"
        EngineRun.run {
            engine.load(a, 0, play = true)
            engine.plan(b, TransitionSettings(crossfade = false))
            await(cell) { ends == 1 }
            assertEquals(cell, b.entry, handoffs.single().entry)
            val outputs = decks.single()
            assertTrue(cell, outputs.isNotEmpty())
            for (output in outputs) {
                assertEquals(cell, 48_000, output.config.sampleRate)
                assertEquals(cell, C.ENCODING_PCM_16BIT, output.config.encoding)
                assertEquals(cell, 1, Integer.bitCount(output.config.channelMask))
                assertTrue(cell, output.bytesWritten > 0)
            }
            val actual = outputs.fold(byteArrayOf()) { bytes, output -> bytes + output.captured() }
            // For lossy pairs, report signed deltas even if the timing gate fails. A successful
            // decode/advance or matching total alone cannot establish correctness of either trim.
            InstrumentationRegistry.getInstrumentation().addResults(Bundle().apply {
                putInt("jupiter_${cell}_outputs", outputs.size)
                putInt("jupiter_${cell}_frame_delta", (actual.size - reference.size) / 2)
            })
            if (lossless) assertArrayEquals(cell, files.withStartupRamp(reference), actual)
            else {
                val delta = (actual.size - reference.size) / 2
                assertTrue("$cell signed frame delta $delta", abs(delta) <= 1)
            }
        }
    }

    @Test
    fun mixedRatesAndChannelsFadeTwiceWithOnlyTwoDecks() = runBlocking {
        val a = files.wav(files.tone(1_600, 440, rate = 44_100, channels = 2), rate = 44_100, channels = 2)
        val b = files.wav(files.tone(2_500, 660))
        val c = files.wav(files.tone(1_600, 880, rate = 44_100, channels = 2), rate = 44_100, channels = 2)
        EngineRun.run {
            val settings = TransitionSettings(seconds = 1)
            engine.load(a, 0, play = true)
            engine.plan(b, settings)
            await("A to B") { handoffs.size == 1 }
            engine.plan(c, settings)
            await("B to C and end") { ends == 1 }
            assertEquals(listOf(b.entry, c.entry), handoffs.map { it.entry })
            assertTrue(handoffs.all { it.overlap })
            assertEquals(2, decks.size)
            assertNull(engine.lastFadeIssue)
        }
    }
}
