package com.yp.jupiter.playback

import com.yp.jupiter.core.ReplayGainMode
import com.yp.jupiter.core.SoundSettings
import java.nio.ByteBuffer
import kotlin.math.*

internal class GainTags {
    private var track: Double? = null
    private var album: Double? = null
    private var trackPeak: Double? = null
    private var albumPeak: Double? = null

    fun read(key: String?, text: String?) {
        val value = text?.trim()?.substringBefore(" ")?.lowercase()?.removeSuffix("db")
            ?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return
        when (key?.uppercase()) {
            "REPLAYGAIN_TRACK_GAIN" -> track = value
            "REPLAYGAIN_ALBUM_GAIN" -> album = value
            "REPLAYGAIN_TRACK_PEAK" -> if (value > 0) trackPeak = value
            "REPLAYGAIN_ALBUM_PEAK" -> if (value > 0) albumPeak = value
        }
    }

    fun level(settings: SoundSettings): Double {
        if (settings.replayGain == ReplayGainMode.OFF) return 1.0
        val useAlbum = settings.replayGain == ReplayGainMode.ALBUM && album != null
        val db = (if (useAlbum) album else track) ?: return 1.0
        val peak = if (useAlbum) albumPeak ?: trackPeak else trackPeak
        val gain = 10.0.pow(db.coerceIn(-60.0, 24.0) / 20)
        return if (settings.preventClipping && peak != null) min(gain, 1 / peak) else gain
    }
}

internal class SoundProcessor(private val rate: Int, private val channels: Int, private val floating: Boolean) {
    private var previous: SoundSettings? = null
    private var metadata: GainTags? = null
    private var gain = 1.0
    private var filters = emptyArray<Peak>()
    private var limiter = 1.0
    private val recovery = 1 - exp(-1.0 / (rate * .08))
    private val frame = DoubleArray(channels)

    fun clear() {
        previous = null
        limiter = 1.0
    }

    fun active(settings: SoundSettings, tags: GainTags): Boolean {
        if (previous !== settings || metadata !== tags) {
            gain = tags.level(settings)
            filters = if (!settings.equalizer) emptyArray() else
                listOf(60, 230, 910, 3600, 14000).mapIndexedNotNull { i, hz ->
                    val db = settings.bands[i]
                    if (db == 0 || hz * 2 >= rate) null else Peak(2 * PI * hz / rate, db, channels)
                }.toTypedArray()
            previous = settings
            metadata = tags
            limiter = 1.0
        }
        return gain != 1.0 || filters.isNotEmpty()
    }

    fun process(input: ByteBuffer, out: ByteBuffer) {
        var pos = input.position()
        val bytes = if (floating) 4 else 2
        val protect = previous?.preventClipping == true
        while (pos + channels * bytes <= input.limit()) {
            var peak = 1.0
            for (ch in frame.indices) {
                var x = if (floating) input.getFloat(pos).toDouble() else input.getShort(pos) / 32768.0
                pos += bytes
                x *= gain
                for (filter in filters) x = filter.sample(x, ch)
                frame[ch] = x
                peak = max(peak, abs(x))
            }
            // Linked channels preserve the stereo image during EQ overshoots.
            if (protect) limiter = min(1 / peak, limiter + (1 - limiter) * recovery)
            for (sample in frame) {
                val x = (sample * limiter).coerceIn(-1.0, 1.0)
                if (floating) out.putFloat(x.toFloat())
                else out.putShort((x * 32768).roundToInt().coerceIn(-32768, 32767).toShort())
            }
        }
        while (pos < input.limit()) out.put(input.get(pos++))
    }

    // Peaking biquad, transposed direct form II with independent channel delays.
    private class Peak(w: Double, db: Int, channels: Int) {
        private val a = 10.0.pow(db / 40.0)
        private val alpha = sin(w) / (2 * .8)
        private val norm = 1 + alpha / a
        private val b0 = (1 + alpha * a) / norm
        private val b1 = -2 * cos(w) / norm
        private val b2 = (1 - alpha * a) / norm
        private val a2 = (1 - alpha / a) / norm
        private val z1 = DoubleArray(channels)
        private val z2 = DoubleArray(channels)

        fun sample(x: Double, ch: Int): Double {
            val y = b0 * x + z1[ch]
            z1[ch] = b1 * (x - y) + z2[ch]
            z2[ch] = b2 * x - a2 * y
            return y
        }
    }
}
