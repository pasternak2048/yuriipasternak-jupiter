package com.yp.jupiter.playback

import android.media.AudioTimestamp
import android.media.AudioTrack
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.ForwardingAudioOutput
import java.nio.ByteBuffer

/** The output worker observes the route clock. The main looper reads only immutable samples. */
internal class DeckClock {
    @Volatile var captureSpectrum = true
    @Volatile var spectrum: SpectrumInput? = null
        private set
    data class Anchor(
        val playNs: Long, val frameZeroNs: Long, val sampleNs: Long,
        val prefillNs: Long, val cadenceNs: Long,
    ) {
        val startupNs get() = frameZeroNs - playNs
        fun positionMs(nowNs: Long) = ((nowNs - frameZeroNs) / 1_000_000L).coerceAtLeast(0)

        // A newly opened output can miss a mixer cycle. Discount at most one
        // observed cycle if only the incoming deck was ready that far ahead.
        fun leadNs(nextPrefillNs: Long): Long {
            val cycle = if (prefillNs < cadenceNs && nextPrefillNs >= cadenceNs &&
                cadenceNs in 1..startupNs / 3) cadenceNs else 0L
            return startupNs - cycle
        }
    }

    @Volatile private var current: Anchor? = null
    @Volatile private var owner: Any? = null
    @Volatile private var firstWriteNs = 0L
    fun prefillNs(atNs: Long) = if (firstWriteNs > 0) (atNs - firstWriteNs).coerceAtLeast(0L) else 0L

    fun anchor(nowNs: Long): Anchor? = current?.takeIf {
        nowNs - it.sampleNs in 0L..500_000_000L && it.startupNs in 0L..500_000_000L
    }

    /** Ignore recycled tracks, discontinuous streams and paused clocks until a fresh start. */
    fun invalidate() {
        owner = null
        current = null
        firstWriteNs = 0L
    }

    @UnstableApi
    fun observe(output: AudioOutput, track: AudioTrack): AudioOutput {
        val token = Any()
        invalidate()
        owner = token
        val input = SpectrumInput.create(track)
        spectrum = input
        return object : ForwardingAudioOutput(output) {
            private val timestamp = AudioTimestamp()
            private var playNs = 0L
            private var lastPoll = 0L
            private var lastFrame = 0L
            private var firstDevice: Int? = null
            private val cadence = OutputCadence()

            override fun play() {
                if (playNs == 0L) playNs = System.nanoTime()
                super.play()
            }

            override fun write(buffer: ByteBuffer, encodedAccessUnitCount: Int, presentationTimeUs: Long): Boolean {
                val position = buffer.position()
                val result = super.write(buffer, encodedAccessUnitCount, presentationTimeUs)
                if (buffer.position() > position) input?.write(buffer, position, captureSpectrum)
                if (owner !== token) return result
                if (playNs == 0L) {
                    if (firstWriteNs == 0L && buffer.position() > position) firstWriteNs = System.nanoTime()
                    return result
                }
                val now = System.nanoTime()
                if (now - lastPoll < 20_000_000L) return result
                lastPoll = now
                if (track.getTimestamp(timestamp) && timestamp.framePosition > lastFrame) {
                    val route = track.routedDevice?.id ?: return result
                    if (firstDevice == null) firstDevice = route
                    if (firstDevice != route || track.underrunCount != 0) {
                        invalidate()
                        return result
                    }
                    if (lastFrame > 0) cadence.record(timestamp.framePosition - lastFrame)
                    lastFrame = timestamp.framePosition
                    val zero = timestamp.nanoTime - lastFrame * 1_000_000_000L / track.sampleRate
                    val cycle = cadence.frames * 1_000_000_000L / track.sampleRate
                    if (owner === token) current = Anchor(playNs, zero, now, prefillNs(playNs), cycle)
                }
                return result
            }

            private fun resetClock() {
                if (owner === token) invalidate()
            }
            override fun pause() { if (playNs != 0L) resetClock(); super.pause() }
            override fun flush() { input?.reset(); resetClock(); super.flush() }
            override fun release() {
                if (spectrum === input) spectrum = null
                resetClock()
                super.release()
            }
        }
    }
}

/** Estimate the output's frame quantum from two or more distinct timestamp steps.
 * A single recurring step may just reflect the decoder's own polling interval. */
internal class OutputCadence {
    private var common = 0L
    private var first = 0L
    private var distinct = false
    val frames get() = if (distinct) common else 0

    fun record(step: Long) {
        if (step <= 0) return
        if (first == 0L) first = step
        if (step != first) distinct = true
        var remaining = step
        while (remaining != 0L) {
            val next = common % remaining
            common = remaining
            remaining = next
        }
    }
}
