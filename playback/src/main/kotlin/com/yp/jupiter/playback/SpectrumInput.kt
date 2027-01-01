package com.yp.jupiter.playback

import android.media.AudioDeviceInfo
import android.media.AudioTimestamp
import com.yp.jupiter.core.BluetoothSync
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

    // Bluetooth may queue over a second ahead. Keep that prefill in addition to the sync window.
    private val pcm = PcmHistory(rate, channels, floating, track.bufferCapacityInFrames + rate * 12 / 10)
    private val analyzer by lazy { BandAnalyzer(rate, channels) }
    fun write(buffer: ByteBuffer, start: Int, capture: Boolean) = pcm.write(buffer, start, capture)
    private val timestamp = AudioTimestamp()
    private val sync = PresentationSync(rate)
    @Volatile private var generation = 0
    private var observed = 0

    fun reset() {
        pcm.reset()
        generation++
    }

    fun isBluetooth() = bluetoothOutput() != null

    fun bluetoothDevice(): Pair<String, String>? {
        val device = bluetoothOutput() ?: return null
        val name = device.productName.toString()
        val address = try { device.address } catch (_: SecurityException) { "" }
        val id = if (address.isBlank() || address == "02:00:00:00:00:00" || address == "00:00:00:00:00:00")
            "${device.type}:$name" else address
        return java.util.UUID.nameUUIDFromBytes(id.toByteArray()).toString() to name
    }

    private fun bluetoothOutput(): AudioDeviceInfo? {
        val device = try { track.routedDevice } catch (_: IllegalStateException) { null } ?: return null
        when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST, AudioDeviceInfo.TYPE_HEARING_AID -> Unit
            else -> return null
        }
        return device
    }

    fun levels(route: BluetoothSync?): List<Float>? {
        val frame = try {
            val head = track.playbackHeadPosition.toLong() and 0xffffffffL
            if (observed != generation) {
                observed = generation
                sync.clear()
            }
            val now = System.nanoTime()
            if (sync.shouldPoll(route?.deviceKey, now) && track.getTimestamp(timestamp)) {
                sync.anchor(head, timestamp.framePosition, timestamp.nanoTime, now)
            }
            if (route == null) head else sync.frame(head, route.offsetMs, now)
        } catch (_: IllegalStateException) { return null }
        val samples = pcm.read(frame, allowAhead = route != null && route.offsetMs < 0) ?: return null
        return analyzer.analyze(samples, samples.size)
    }
}

internal fun mixBands(inputs: List<Pair<SpectrumInput, Float>>, route: BluetoothSync? = null): List<Float> {
    // The normal single-deck path is already normalized.
    if (inputs.size == 1 && inputs[0].second == 1f) return inputs[0].first.levels(route) ?: quietBands
    val bands = FloatArray(8)
    for ((input, gain) in inputs) {
        val values = input.levels(route) ?: continue
        for (i in bands.indices) bands[i] += values[i] * gain
    }
    return List(8) { bands[it].coerceIn(0f, 1f) }
}

private val quietBands = List(8) { 0f }

internal class PcmHistory(rate: Int, private val channels: Int, private val floating: Boolean, historyFrames: Int = rate / 2) {
    private val capacity = historyFrames * channels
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
            if (floating) {
                for (i in 0 until count) {
                    data[index] = (source.getFloat(start + i * bytes).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    if (++index == capacity) index = 0
                }
            } else {
                // Copy only the accepted PCM16 span, even for a partial AudioTrack write.
                // A large prefill only needs the last ringful of samples.
                val kept = minOf(count, capacity)
                val skipped = count - kept
                source.position(start + skipped * bytes)
                val samples = source.asShortBuffer()
                index = ((written + skipped) % capacity).toInt()
                val first = minOf(kept, capacity - index)
                samples.get(data, index, first)
                if (first < kept) samples.get(data, 0, kept - first)
            }
        }
        written += count
        revision++
    }

    fun read(frame: Long, allowAhead: Boolean = false): ShortArray? {
        requestedUntil = System.nanoTime() + 150_000_000L
        val stamp = revision
        if (stamp % 2L != 0L) return null
        val data = ring ?: return null
        val end = if (allowAhead) minOf(frame * channels, written) else frame * channels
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
