package com.yp.jupiter.playback

import android.media.AudioTimestamp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioTrackAudioOutput
import androidx.media3.exoplayer.audio.ForwardingAudioOutput
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.PlaybackFailure
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A real Media3 output for each decoder. Capture the bytes actually accepted by AudioTrack,
 * including partial non-blocking writes. Gain commands are observed separately from PCM.
 * Only the explicitly selected calibration test can send nonzero gains to a track.
 */
internal class EngineOutput(
    private val sink: AudioTrackAudioOutput,
    val config: AudioOutputProvider.OutputConfig,
    private val calibrating: Boolean,
) : ForwardingAudioOutput(sink) {
    private val pcm = ByteArrayOutputStream()
    private val gains = mutableListOf<Float>()
    private var scratch = ByteArray(0)
    private val timestamp = AudioTimestamp()
    private var lastSampleNs = 0L
    private var volume = 1f
    private val trace = StringBuilder()
    @Volatile var observedUnderruns = 0
        private set
    @Volatile var firstPlayNs = 0L
        private set
    @Volatile var bytesWritten = 0L
        private set

    init {
        // Mute before even the first write, including renderers that omit a unity gain update.
        super.setVolume(0f)
    }

    @Synchronized
    override fun setVolume(volume: Float) {
        this.volume = volume
        gains += volume
        super.setVolume(if (calibrating) volume else 0f)
    }

    override fun play() {
        if (firstPlayNs == 0L) firstPlayNs = System.nanoTime()
        super.play()
    }

    @Synchronized
    override fun write(buffer: ByteBuffer, encodedAccessUnitCount: Int, presentationTimeUs: Long): Boolean {
        val start = buffer.position()
        val complete = super.write(buffer, encodedAccessUnitCount, presentationTimeUs)
        val written = buffer.position() - start
        bytesWritten += written
        sampleRoute()
        if (!calibrating && written > 0) {
            if (scratch.size < written) scratch = ByteArray(written)
            val accepted = buffer.duplicate()
            accepted.position(start)
            accepted.get(scratch, 0, written)
            pcm.write(scratch, 0, written)
        }
        return complete
    }

    fun presentationLagMs(): Double? {
        val sample = AudioTimestamp()
        val track = sink.audioTrack
        val head = track.playbackHeadPosition.toLong()
        if (!track.getTimestamp(sample) || sample.framePosition <= 0) return null
        return (head - sample.framePosition) * 1000.0 / track.sampleRate +
            (sample.nanoTime - System.nanoTime()) / 1e6
    }

    private fun sampleRoute() {
        val now = System.nanoTime()
        if (now - lastSampleNs < 20_000_000) return
        lastSampleNs = now
        val track = sink.audioTrack
        val valid = track.getTimestamp(timestamp)
        observedUnderruns = maxOf(observedUnderruns, track.underrunCount)
        trace.append(now).append(',').append(bytesWritten).append(',').append(volume)
            .append(',').append(track.routedDevice?.type ?: -1)
            .append(',').append(observedUnderruns)
            .append(',').append(if (valid) timestamp.framePosition else -1)
            .append(',').append(if (valid) timestamp.nanoTime else -1).append('\n')
    }

    @Synchronized fun captured() = pcm.toByteArray()
    @Synchronized fun commands() = gains.toList()
    @Synchronized fun routeSamples() = trace.toString()
}

@UnstableApi
internal class EngineRun private constructor(calibrating: Boolean) : PlaybackEngine.Listener {
    data class Handoff(val entry: EntryId, val positionMs: Long, val timeNs: Long, val overlap: Boolean)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    val decks = mutableListOf<CopyOnWriteArrayList<EngineOutput>>()
    val handoffs = mutableListOf<Handoff>()
    val failures = mutableListOf<PlaybackFailure>()
    var ends = 0
        private set

    val effects = kotlinx.coroutines.flow.MutableStateFlow(com.yp.jupiter.core.SoundSettings())
    private val factory = DeckFactory(context) {
        val outputs = CopyOnWriteArrayList<EngineOutput>()
        decks.add(outputs)
        return@DeckFactory { sink, config -> EngineOutput(sink, config, calibrating).also { outputs += it } }
    }.also { it.sound = effects }
    val engine = ExoEngine(factory).apply {
        listener = this@EngineRun
        setGain(if (calibrating) 0.15f else 0f)
    }

    override fun onChanged() = Unit
    override fun onHandoff(next: EngineTrack) {
        handoffs += Handoff(next.entry, engine.positionMs, System.nanoTime(), engine.overlapPlaying)
    }
    override fun onEnded() { ends++ }
    override fun onFailure(reason: PlaybackFailure) { failures += reason }

    suspend fun await(label: String, timeoutMs: Long = 8_000, condition: () -> Boolean) {
        val reached = withTimeoutOrNull(timeoutMs) {
            while (!condition()) {
                check(failures.isEmpty()) { "Failed waiting for $label, errors=$failures" }
                delay(10)
            }
            true
        }
        check(reached == true) {
            "Timed out waiting for $label, handoffs=$handoffs, ends=$ends, " +
                "positionMs=${engine.positionMs}, issue=${engine.lastFadeIssue}"
        }
    }

    companion object {
        suspend fun run(calibrating: Boolean = false, block: suspend EngineRun.() -> Unit) {
            require(!calibrating || InstrumentationRegistry.getArguments().getString("jupiterOutput") == "calibrated")
            withContext(Dispatchers.Main) {
                val run = EngineRun(calibrating)
                try {
                    run.block()
                } finally {
                    run.engine.release()
                }
            }
        }
    }
}
