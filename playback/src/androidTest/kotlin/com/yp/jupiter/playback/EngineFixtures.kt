package com.yp.jupiter.playback

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Only files created by this test are played or removed. No music library access. */
internal class EngineFixtures : AutoCloseable {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val files = mutableListOf<File>()

    private fun item(extension: String, durationMs: Long, write: (File) -> Unit): EngineTrack {
        val file = File.createTempFile("engine-", ".$extension", instrumentation.targetContext.cacheDir)
        files += file
        write(file)
        val id = files.size.toLong()
        val track = Track(TrackId(id), "Tone $id", "Test", "", "", "", durationMs, 0, 0)
        return EngineTrack(EntryId("entry-$id"), track, Uri.fromFile(file).toString())
    }

    fun missing() = item("wav", 2_000) { check(it.delete()) }
    fun malformed() = item("wav", 2_000) { it.writeBytes(ByteArray(8_192)) }

    fun taggedFlac() = item("flac", 640) { file ->
        val src = instrumentation.context.assets.open("Engine0.flac").use { it.readBytes() }
        // Replace the empty comment count in the fixture's final Vorbis block.
        check(src[42] == 0x84.toByte() && src[45] == 14.toByte())
        val tag = "REPLAYGAIN_TRACK_GAIN=-6.0206 dB".toByteArray()
        src[45] = (14 + 4 + tag.size).toByte()
        file.outputStream().use {
            it.write(src, 0, 56)
            it.write(byteArrayOf(1, 0, 0, 0, tag.size.toByte(), 0, 0, 0))
            it.write(tag)
            it.write(src, 60, src.size - 60)
        }
    }

    fun encoded(part: Int, extension: String): EngineTrack {
        if (extension == "wav") return wav(referencePcm(part))
        return item(extension, 640) { file ->
            instrumentation.context.assets.open("Engine$part.$extension").use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    // Matches EngineFixtures.ps1 exactly, including the nonzero sample at the join.
    fun referencePcm(part: Int): ByteArray {
        val frames = 30_720
        val pcm = ByteBuffer.allocate(frames * 2).order(LITTLE_ENDIAN)
        repeat(frames) { frame ->
            val phase = ((part * frames + frame) * 443 + 7_000) % 48_000
            pcm.putShort((abs(phase - 24_000) - 12_000).toShort())
        }
        return pcm.array()
    }

    // Media3 1.11.1 DefaultAudioSink applies a 20 ms startup ramp in 32-bit fixed point.
    // Model it exactly once per expected output, never at a joined playlist boundary.
    fun withStartupRamp(pcm: ByteArray, channels: Int = 1, rate: Int = 48_000): ByteArray {
        val expected = pcm.copyOf()
        val samples = ByteBuffer.wrap(expected).order(LITTLE_ENDIAN).asShortBuffer()
        val rampFrames = rate / 50
        repeat(minOf(samples.capacity(), rampFrames * channels)) { index ->
            val fixed = samples[index].toLong() shl 16
            val scaled = fixed * (index / channels) / rampFrames
            samples.put(index, (scaled shr 16).toShort())
        }
        return expected
    }

    fun tone(
        durationMs: Int,
        frequency: Int,
        rate: Int = 48_000,
        channels: Int = 1,
        offsetFrames: Int = 0,
    ): ByteArray {
        val frames = (durationMs.toLong() * rate / 1_000).toInt()
        val pcm = ByteBuffer.allocate(frames * channels * 2).order(LITTLE_ENDIAN)
        repeat(frames) { frame ->
            val angle = 2 * PI * frequency * (frame + offsetFrames) / rate + PI / 4
            val sample = (sin(angle) * 12_000).roundToInt().toShort()
            repeat(channels) { pcm.putShort(sample) }
        }
        return pcm.array()
    }

    fun wav(pcm: ByteArray, rate: Int = 48_000, channels: Int = 1): EngineTrack {
        val frameBytes = 2 * channels
        require(pcm.size % frameBytes == 0)
        val durationMs = 1_000L * pcm.size / frameBytes / rate
        return item("wav", durationMs) { file ->
            val header = ByteBuffer.allocate(44).order(LITTLE_ENDIAN)
                .put("RIFF".toByteArray()).putInt(pcm.size + 36).put("WAVEfmt ".toByteArray())
                .putInt(16).putShort(1).putShort(channels.toShort())
                .putInt(rate).putInt(rate * frameBytes).putShort(frameBytes.toShort()).putShort(16)
                .put("data".toByteArray()).putInt(pcm.size)
            file.outputStream().use {
                it.write(header.array())
                it.write(pcm)
            }
        }
    }

    override fun close() {
        files.forEach { it.delete() }
    }
}
