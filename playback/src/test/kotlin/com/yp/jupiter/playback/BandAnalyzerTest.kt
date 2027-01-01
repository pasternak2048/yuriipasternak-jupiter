package com.yp.jupiter.playback

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class BandAnalyzerTest {
    @Test fun distinctStereoBandsMatchIndependentChannels() {
        val left = tone(125)
        val right = tone(8000)
        val stereo = ShortArray(left.size * 2) { if (it % 2 == 0) left[it / 2] else right[it / 2] }
        val mixed = BandAnalyzer(48000, 2).analyze(stereo, stereo.size)
        val mono = BandAnalyzer(48000, 1)
        val a = mono.analyze(left, left.size)
        val b = mono.analyze(right, right.size)
        for (i in mixed.indices) {
            val peak = maxOf(a[i], b[i])
            if (peak > .2f) assertEquals(peak - .050172f, mixed[i], .001f) // −3.01 dB
            else assertTrue(mixed[i] <= peak + .001f)
        }
    }

    private fun tone(hz: Int, rate: Int = 48000, amplitude: Int = 20000) =
        ShortArray(rate / 25) { (amplitude * sin(2 * PI * hz * it / rate)).toInt().toShort() }

    @Test fun allEightBandsRespondToTheirOwnFrequency() {
        for (rate in listOf(44100, 48000, 96000)) {
            val analyzer = BandAnalyzer(rate, 1)
            listOf(50, 125, 250, 500, 1000, 2000, 4000, 8000).forEachIndexed { band, hz ->
                val samples = tone(hz, rate)
                val levels = analyzer.analyze(samples, samples.size)
                assertEquals(8, levels.size)
                assertEquals("$rate Hz, tone $hz", band, levels.indices.maxBy { levels[it] })
                assertTrue(levels[band] > 0.8f)
                assertTrue(levels.all { it in 0f..1f })
            }
        }
    }

    @Test fun silenceAndDcResetPreviousSignalAndIgnoreTrailingStorage() {
        val analyzer = BandAnalyzer(48000, 1)
        val signal = tone(500)
        val zero = List(8) { 0f }
        assertNotEquals(zero, analyzer.analyze(signal, signal.size))
        val buffered = signal + ShortArray(signal.size) + signal
        assertEquals(zero, analyzer.analyze(buffered, 2 * signal.size))
        assertEquals(zero, analyzer.analyze(ShortArray(800) { 32000 }, 800))
        assertEquals(zero, analyzer.analyze(signal, 0))
    }

    @Test fun stereoPhaseDoesNotCancelAndVolumeAffectsLevel() {
        val samples = tone(1000)
        val stereo = ShortArray(samples.size * 2) {
            val v = samples[it / 2]
            if (it % 2 == 0) v else (-v).toShort()
        }
        val mono = BandAnalyzer(48000, 1)
        val loud = mono.analyze(samples, samples.size)
        val quiet = mono.analyze(tone(1000, amplitude = 2000), samples.size)
        assertEquals(1f / 3, loud[4] - quiet[4], 0.001f)
        assertEquals(loud, BandAnalyzer(48000, 2).analyze(stereo, stereo.size))
    }

    @Test fun incompleteStereoFrameAndLowSampleRateDoNotInventTreble() {
        val analyzer = BandAnalyzer(8000, 2)
        val samples = tone(1000, rate = 8000)
        val stereo = ShortArray(samples.size * 2) { samples[it / 2] }
        val levels = analyzer.analyze(stereo, stereo.size)
        assertEquals(0f, levels.last())
        assertEquals(levels, analyzer.analyze(stereo + Short.MAX_VALUE, stereo.size + 1))
    }
}
