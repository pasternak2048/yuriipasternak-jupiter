package com.yp.jupiter.playback

import android.media.AudioTimestamp
import android.media.AudioTrack
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.ForwardingAudioOutput
import java.nio.ByteBuffer

/** The output worker observes the route clock. The main looper reads only immutable samples. */
internal class DeckClock(private val onRoute: ((android.media.AudioDeviceInfo) -> Unit)? = null) {
    @Volatile var captureSpectrum = true
    @Volatile var spectrum: SpectrumInput? = null
        private set
    data class Anchor(
        val playNs: Long, val frameZeroNs: Long, val sampleNs: Long,
        val prefillNs: Long, val cadenceNs: Long, val drainOriginNs: Long? = null,
    ) {
        val startupNs get() = frameZeroNs - playNs
        fun positionMs(nowNs: Long) = ((nowNs - frameZeroNs) / 1_000_000L).coerceAtLeast(0)

        // A newly opened output can miss a mixer cycle. Discount at most one
        // observed cycle if only the incoming deck was ready that far ahead.
        fun leadNs(nextPrefillNs: Long): Long {
            val cycle = if (prefillNs < cadenceNs && nextPrefillNs >= cadenceNs &&
                cadenceNs in 1..startupNs / 3) cadenceNs else 0L
            val fallback = startupNs - cycle
            val origin = drainOriginNs ?: return fallback
            if (cadenceNs !in 1..startupNs / 3 || nextPrefillNs < cadenceNs) return fallback
            // A refill follows a mixer read. Aim inside that cycle, allowing for
            // polling and dispatch latency instead of replaying the cold start phase.
            val lead = frameZeroNs - origin - cadenceNs / 3
            return if (lead in (fallback - cadenceNs)..(fallback + cadenceNs)) lead else fallback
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
        val main = onRoute?.let { android.os.Handler(android.os.Looper.getMainLooper()) }
        val route = onRoute?.let { callback ->
            android.media.AudioRouting.OnRoutingChangedListener {
                if (spectrum === input && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.routedDevice?.let(callback)
                }
            }.also { track.addOnRoutingChangedListener(it, main) }
        }
        return object : ForwardingAudioOutput(output) {
            private val timestamp = AudioTimestamp()
            private var playNs = 0L
            private var lastPoll = 0L
            private var lastFrame = 0L
            private var firstDevice: Int? = null
            private val cadence = OutputCadence()
            private val frameBytes = if (track.audioFormat == android.media.AudioFormat.ENCODING_PCM_16BIT)
                track.channelCount * 2 else 0
            private val rate = track.sampleRate
            // Some Bluetooth routes allocate >1 s. Keep the effective queue close
            // to the 200 ms deck target so short successors do not reach EOS early.
            private val lagThresholdUs = if (track.bufferCapacityInFrames > rate) 120_000L else 500_000L
            private val capacity = track.bufferSizeInFrames.let { frames ->
                if (frames > rate / 2) track.setBufferSizeInFrames(rate / 5).takeIf { it > 0 } ?: frames
                else frames
            }
            private var writtenBytes = 0L
            private var drainOriginNs: Long? = null

            private var useMixerHead = false
            private var drainStartNs = 0L
            private var drainStartUs = 0L

            override fun stop() {
                // AudioTrack resets its head at stop even while the last buffer drains.
                val position = getPositionUs()
                if (useMixerHead && drainStartNs == 0L) {
                    drainStartUs = position
                    drainStartNs = System.nanoTime()
                }
                super.stop()
            }

            override fun getPositionUs(): Long {
                val reported = super.getPositionUs()
                if (drainStartNs != 0L && frameBytes > 0) {
                    val drained = drainStartUs + (System.nanoTime() - drainStartNs) / 1000L
                    val end = writtenBytes / frameBytes * 1_000_000L / rate
                    return maxOf(reported, minOf(drained, end))
                }
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING || reported < 0) return reported
                // Some A2DP routes report a presentation clock ~1.7 s behind the mixer.
                // Media3 then holds successor PCM until the actual output has run dry.
                val headUs = (track.playbackHeadPosition.toLong() and 0xffffffffL) * 1_000_000L / rate
                if (!useMixerHead && headUs - reported > lagThresholdUs && input?.isBluetooth() == true) {
                    useMixerHead = true
                }
                return if (useMixerHead) maxOf(reported, headUs - 100_000L) else reported
            }

            override fun play() {
                if (playNs == 0L) playNs = System.nanoTime()
                super.play()
                if (route != null) main?.post { route.onRoutingChanged(track) }
            }

            override fun write(buffer: ByteBuffer, encodedAccessUnitCount: Int, presentationTimeUs: Long): Boolean {
                val position = buffer.position()
                val result = super.write(buffer, encodedAccessUnitCount, presentationTimeUs)
                if (buffer.position() > position) input?.write(buffer, position, captureSpectrum)
                writtenBytes += buffer.position() - position
                if (owner !== token) return result
                if (playNs == 0L) {
                    if (firstWriteNs == 0L && buffer.position() > position) firstWriteNs = System.nanoTime()
                    return result
                }
                val now = System.nanoTime()
                // Accepted frames beyond capacity must already have left the buffer.
                // The earliest estimate rejects late polls and partially filled writes.
                if (frameBytes > 0 && capacity > 0 && buffer.position() > position) {
                    val drained = writtenBytes / frameBytes - capacity
                    if (drained > 0) {
                        val origin = now - drained * 1_000_000_000L / rate
                        if (origin < (drainOriginNs ?: Long.MAX_VALUE)) drainOriginNs = origin
                    }
                }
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
                    if (owner === token) current = Anchor(playNs, zero, now, prefillNs(playNs), cycle, drainOriginNs)
                }
                return result
            }

            private fun resetClock() {
                if (owner === token) invalidate()
            }
            override fun pause() { if (playNs != 0L) resetClock(); super.pause() }
            override fun flush() {
                useMixerHead = false
                drainStartNs = 0L
                writtenBytes = 0L
                input?.reset()
                resetClock()
                super.flush()
            }
            override fun release() {
                if (route != null) track.removeOnRoutingChangedListener(route)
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
