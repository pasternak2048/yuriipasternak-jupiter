package com.yp.jupiter.playback

import android.media.AudioFormat
import android.media.AudioTrack
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One producer per output. Only the visualizer worker reads or analyzes PCM. */
internal class SpectrumInput private constructor(
    private val track: AudioTrack, private val rate: Int, private val channels: Int, floating: Boolean,
) {
    companion object {
        fun create(track: AudioTrack): SpectrumInput? {
            val encoding = track.audioFormat
            if (encoding != AudioFormat.ENCODING_PCM_16BIT && encoding != AudioFormat.ENCODING_PCM_FLOAT) return null
            if (track.channelCount !in 1..8 || track.sampleRate !in 8000..192000) return null
            return SpectrumInput(track, track.sampleRate, track.channelCount, encoding == AudioFormat.ENCODING_PCM_FLOAT)
        }
    }

    private val pcm = PcmHistory(rate, channels, floating)
    private val analyzer by lazy { BandAnalyzer(rate, channels) }
    fun write(buffer: ByteBuffer, start: Int, capture: Boolean) = pcm.write(buffer, start, capture)
    fun reset() = pcm.reset()
    fun levels(): List<Float>? {
        // Use the head, not the newest queued buffer, so prefill does not animate early.
        val frame = try { track.playbackHeadPosition.toLong() and 0xffffffffL }
            catch (_: IllegalStateException) { return null }
        val samples = pcm.read(frame) ?: return null
        return analyzer.analyze(samples, samples.size)
    }
}

internal fun mixBands(inputs: List<Pair<SpectrumInput, Float>>): List<Float> {
    val bands = FloatArray(8)
    for ((input, gain) in inputs) {
        val values = input.levels() ?: continue
        for (i in bands.indices) bands[i] += values[i] * gain
    }
    return List(8) { bands[it].coerceIn(0f, 1f) }
}

internal class PcmHistory(rate: Int, private val channels: Int, private val floating: Boolean) {
    private val capacity = rate * channels / 2
    private val bytes = if (floating) 4 else 2
    private val window by lazy { ShortArray(rate / 25 * channels) }
    private var ring: ShortArray? = null
    @Volatile private var requestedUntil = 0L
    @Volatile private var revision = 0L
    private var written = 0L
    private var validFrom = 0L

    fun reset() {
        revision++
        written = 0
        validFrom = 0
        revision++
    }

    // Never block the audio writer or modify the caller's position, limit or byte order.
    fun write(buffer: ByteBuffer, start: Int, capture: Boolean = true) {
        val count = (buffer.position() - start) / bytes
        revision++
        if (!capture) {
            // Only track the output cursor so enabling mid-song aligns to the playback head.
            ring = null
            written += count
            validFrom = written
            revision++
            return
        }
        // Retain initial prefill even before isPlaying. A short clip may have no later writes.
        if (written >= capacity && System.nanoTime() > requestedUntil) {
            validFrom = written + count
        } else {
            val data = ring ?: ShortArray(capacity).also { ring = it }
            val source = buffer.duplicate().order(ByteOrder.nativeOrder())
            var index = (written % capacity).toInt()
            for (i in 0 until count) {
                val offset = start + i * bytes
                data[index] = if (floating) {
                    (source.getFloat(offset).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                } else source.getShort(offset)
                if (++index == capacity) index = 0
            }
        }
        written += count
        revision++
    }

    fun read(frame: Long): ShortArray? {
        requestedUntil = System.nanoTime() + 150_000_000L
        val stamp = revision
        if (stamp % 2L != 0L) return null
        val data = ring ?: return null
        val end = frame * channels
        val start = end - window.size
        if (start < maxOf(validFrom, written - capacity) || end > written) return null
        val index = (start % capacity).toInt()
        val first = minOf(window.size, capacity - index)
        data.copyInto(window, 0, index, index + first)
        if (first < window.size) data.copyInto(window, first, 0, window.size - first)
        // A concurrent write invalidates only this visual frame.
        return window.takeIf { revision == stamp }
    }
}
