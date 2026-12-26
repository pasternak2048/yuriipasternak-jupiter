package com.yp.jupiter.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

/** Single-consumer PCM16 meter. Scratch buffers belong to the analysis worker. */
internal class BandAnalyzer(sampleRate: Int, private val channels: Int) {
    init {
        require(sampleRate > 0 && channels > 0)
    }

    // Up to 40 ms, including at 192 kHz. Pad to a power of two for the FFT.
    private val capacity = (sampleRate / 25).coerceIn(8, 8192)
    private val size = Integer.highestOneBit(capacity - 1) * 2
    private val reversed = IntArray(size) { Integer.reverse(it) ushr (32 - size.countTrailingZeroBits()) }
    private val cosine = DoubleArray(size / 2) { cos(2 * PI * it / size) }
    private val sine = DoubleArray(size / 2) { -sin(2 * PI * it / size) }
    private val real = DoubleArray(size)
    private val imaginary = DoubleArray(size)
    private val power = DoubleArray(8)
    private val window = DoubleArray(capacity)
    private var windowFrames = 0
    private val band = IntArray(size / 2 + 1) { bin ->
        val hz = bin.toDouble() * sampleRate / size
        var index = 0
        while (index < 7 && hz >= (90 shl index)) index++
        if (hz in 20.0..20_000.0) index else -1
    }

    /** Bass to treble, with octave boundaries from 90 to 5,760 Hz. */
    fun analyze(pcm: ShortArray, count: Int): List<Float> {
        require(count in 0..pcm.size)
        val end = count / channels
        val frames = minOf(end, capacity)
        if (frames < 8) return List(8) { 0f }
        if (frames != windowFrames) {
            for (i in 0 until frames) window[i] = 0.5 - 0.5 * cos(2 * PI * i / frames)
            windowFrames = frames
        }

        power.fill(0.0)
        for (channel in 0 until channels) {
            val start = (end - frames) * channels + channel
            var sum = 0.0
            for (i in 0 until frames) sum += pcm[start + i * channels]
            val mean = sum / frames
            real.fill(0.0)
            imaginary.fill(0.0)
            for (i in 0 until frames) {
                real[reversed[i]] = (pcm[start + i * channels] - mean) * window[i] / 32768.0
            }
            transform()
            // Sum power, not signed samples, so opposite-phase stereo stays visible.
            for (i in band.indices) {
                val index = band[i]
                if (index < 0) continue
                val energy = real[i] * real[i] + imaginary[i] * imaginary[i]
                power[index] += if (i == size / 2) energy else energy * 2
            }
        }
        // Parseval normalization including periodic Hann mean square (3/8).
        val scale = size * 0.375 * frames * channels
        return List(8) { i ->
            val db = 10 * log10((power[i] / scale).coerceAtLeast(1e-6))
            ((db + 60) / 60).coerceIn(0.0, 1.0).toFloat()
        }
    }

    private fun transform() {
        var width = 2
        while (width <= size) {
            val half = width / 2
            val stride = size / width
            for (base in 0 until size step width) {
                for (j in 0 until half) {
                    val a = base + j
                    val b = a + half
                    val c = cosine[j * stride]
                    val s = sine[j * stride]
                    val x = c * real[b] - s * imaginary[b]
                    val y = s * real[b] + c * imaginary[b]
                    real[b] = real[a] - x
                    imaginary[b] = imaginary[a] - y
                    real[a] += x
                    imaginary[a] += y
                }
            }
            width *= 2
        }
    }
}
