package com.yp.jupiter.playback

import android.content.Context
import com.yp.jupiter.core.SoundSettings
import kotlinx.coroutines.flow.StateFlow
import android.media.AudioTrack
import android.net.Uri
import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.container.OpusUtil
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ForwardingExtractor
import androidx.media3.extractor.ForwardingExtractorOutput
import androidx.media3.extractor.ForwardingExtractorsFactory
import androidx.media3.extractor.ForwardingTrackOutput
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.ogg.OggExtractor
import java.nio.ByteBuffer

// Invert the extractor's integer conversion without rounding to whole milliseconds.
internal fun opusFrames(us: Long) = if (us in 0..(Long.MAX_VALUE / 48 - 1_000)) {
    (us * 48 + 500) / 1_000
} else -1L

/** A per-stream hint shared by the extractor and the decoder. Granules are 48 kHz frames. */
internal class OpusBoundary(private val preSkip: Int) {
    private data class Tail(val start: Long, val end: Long, val padding: Int)
    @Volatile private var tail: Tail? = null

    fun observe(start: Long, frames: Int, finalGranule: Long) {
        if (start < 0 || frames !in 1..5_760 || finalGranule <= preSkip) return
        val remainder = finalGranule - start
        if (remainder <= 0 || remainder >= frames) return
        tail = Tail((start - preSkip).coerceAtLeast(0), start + frames - preSkip, frames - remainder.toInt())
    }

    // Require a matching, complete packet and decoder pre-skip. A seek, previously applied
    // trim or different platform decoder behavior must not discard unrelated audio.
    fun padding(decodedFrames: Long, bufferFrames: Int): Int {
        val expected = tail ?: return 0
        return if (decodedFrames <= expected.start && decodedFrames + bufferFrames == expected.end) {
            expected.padding
        } else 0
    }

}

/** Media3 1.11.1 counts all samples in the final Ogg Opus packet, including its padding. */
@UnstableApi
internal class TrimExtractors : ForwardingExtractorsFactory(DefaultExtractorsFactory()) {
    override fun createExtractors() = wrap(super.createExtractors())
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>) =
        wrap(super.createExtractors(uri, responseHeaders))

    private fun wrap(extractors: Array<Extractor>): Array<Extractor> {
        for ((index, extractor) in extractors.withIndex()) {
            if (extractor is OggExtractor) {
                extractors[index] = object : ForwardingExtractor(extractor) {
                    private lateinit var ogg: OggOutput

                    override fun init(output: ExtractorOutput) {
                        ogg = OggOutput(output)
                        super.init(ogg)
                    }

                    override fun seek(position: Long, timeUs: Long) {
                        // RFC 7845 §4.6. Ask for decoder history when reloading from disk.
                        val startUs = if (ogg.opus != null && timeUs > 0) (timeUs - 80_000).coerceAtLeast(0) else timeUs
                        super.seek(position, startUs)
                    }
                }
            }
        }
        return extractors
    }

    private class OggOutput(output: ExtractorOutput) : ForwardingExtractorOutput(output) {
        private var finalGranule = -1L
        var opus: OpusBoundary? = null
            private set

        override fun seekMap(seekMap: SeekMap) {
            finalGranule = if (seekMap.isSeekable) opusFrames(seekMap.durationUs) else -1L
            super.seekMap(seekMap)
        }

        override fun track(id: Int, type: Int): TrackOutput {
            val target = super.track(id, type)
            if (type != C.TRACK_TYPE_AUDIO) return target
            return object : ForwardingTrackOutput(target) {
                private var packetFrames = 0

                override fun format(format: Format) {
                    val head = format.initializationData.firstOrNull()
                    if (format.sampleMimeType == MimeTypes.AUDIO_OPUS && format.customData == null &&
                        format.encoderPadding == 0 && format.encoderDelay == 0 && head != null && head.size >= 12
                    ) {
                        opus = OpusBoundary(OpusUtil.getPreSkipSamples(head))
                        super.format(format.buildUpon().setCustomData(opus).build())
                    } else {
                        opus = null
                        super.format(format)
                    }
                }

                override fun sampleData(data: ParsableByteArray, length: Int) {
                    packetFrames = if (opus != null && length > 0 && data.position == 0) {
                        opusFrames(OpusUtil.getPacketDurationUs(data.data)).toInt()
                    } else 0
                    super.sampleData(data, length)
                }

                override fun sampleMetadata(
                    timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?,
                ) {
                    opus?.observe(opusFrames(timeUs), packetFrames, finalGranule)
                    super.sampleMetadata(timeUs, flags, size, offset, cryptoData)
                }
            }
        }
    }
}

@UnstableApi
internal class TrimRenderers(context: Context, private val sound: StateFlow<SoundSettings>) : DefaultRenderersFactory(context) {
    override fun buildAudioRenderers(
        context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean, audioSink: AudioSink, eventHandler: Handler,
        eventListener: AudioRendererEventListener, out: ArrayList<Renderer>,
    ) {
        val effects = SoundSink(audioSink, sound)
        val sink = TrimSink(effects)
        out += object : MediaCodecAudioRenderer(
            context, codecAdapterFactory, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, sink,
        ) {
            // A large Bluetooth buffer can otherwise put the renderer to sleep
            // for most of a fade, delaying both position updates and gain changes.
            override fun getDurationToProgressUs(
                positionUs: Long, elapsedRealtimeUs: Long, isOnBufferAvailableListenerRegistered: Boolean,
            ): Long {
                val delay = super.getDurationToProgressUs(positionUs, elapsedRealtimeUs, isOnBufferAvailableListenerRegistered)
                return if (state == Renderer.STATE_STARTED && sink.audioTrackBufferSizeUs > 500_000L)
                    minOf(delay, 40_000L) else delay
            }

            // A flushed Android Opus codec unconditionally drops its seek pre-roll even
            // when an in-buffer seek started at the target packet. Recreate it so a seek
            // and a cold start both apply the declared pre-skip exactly once.
            override fun shouldReleaseCodecInsteadOfFlushing() =
                codecInputFormat?.customData is OpusBoundary || super.shouldReleaseCodecInsteadOfFlushing()

            override fun processOutputBuffer(
                positionUs: Long, elapsedRealtimeUs: Long, codec: MediaCodecAdapter?, buffer: ByteBuffer?,
                bufferIndex: Int, bufferFlags: Int, sampleCount: Int, bufferPresentationTimeUs: Long,
                isDecodeOnlyBuffer: Boolean, isLastBuffer: Boolean, format: Format,
            ): Boolean {
                // A short successor can fill a Bluetooth output before the
                // coordinator sees its handoff. Keep the renderer open for the
                // next playlist append instead of letting it reach EOS early.
                if (!isDecodeOnlyBuffer && outputStreamOffsetUs > lastResetPositionUs &&
                    positionUs < outputStreamOffsetUs + 120_000L &&
                    bufferPresentationTimeUs - positionUs > 450_000L && sink.hasPendingData()
                ) return false
                // Media3 normally drops the entire packet containing the seek target.
                // Pass the straddling PCM packet to the sink for sample-accurate clipping.
                effects.input(format)
                sink.targetUs = lastResetPositionUs
                val straddles = isDecodeOnlyBuffer && format.customData is OpusBoundary &&
                    bufferPresentationTimeUs >= outputStreamOffsetUs &&
                    lastResetPositionUs - bufferPresentationTimeUs in 1..120_000L
                return super.processOutputBuffer(
                    positionUs, elapsedRealtimeUs, codec, buffer, bufferIndex, bufferFlags, sampleCount,
                    bufferPresentationTimeUs, isDecodeOnlyBuffer && !straddles, isLastBuffer, format,
                )
            }
        }
    }
}

@UnstableApi
private class TrimSink(delegate: AudioSink) : ForwardingAudioSink(delegate) {
    private var padded: AudioSink.AudioSinkConfig? = null
    private var period: MediaPeriodId? = null
    private var previousConfig: AudioSink.AudioSinkConfig? = null
    private var draining = false
    private var opus: OpusBoundary? = null
    private var frameBytes = 0
    private var decoded = 0L
    private var pendingLimit = -1
    private var streamOffsetUs = 0L
    private var pendingTimeUs = 0L
    private var afterReset = true
    var targetUs = 0L

    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
        streamOffsetUs = outputStreamOffsetUs
        super.setOutputStreamOffsetUs(outputStreamOffsetUs)
    }

    override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
        // A second PCM format notification for the same period can re-arm
        // encoder delay after the first AAC packet has already been trimmed.
        val prior = previousConfig
        val next = audioSinkConfig.format
        if (period != null && period == audioSinkConfig.mediaPeriodId && prior != null &&
            next.encoderDelay > 0 && next.sampleMimeType == MimeTypes.AUDIO_RAW &&
            prior.format.pcmEncoding == next.pcmEncoding && prior.format.sampleRate == next.sampleRate &&
            prior.format.channelCount == next.channelCount && prior.format.encoderDelay == next.encoderDelay &&
            prior.format.encoderPadding == next.encoderPadding &&
            prior.preferredBufferSizeOverride == audioSinkConfig.preferredBufferSizeOverride &&
            prior.outputChannelMapping == audioSinkConfig.outputChannelMapping
        ) return
        super.configure(audioSinkConfig)
        previousConfig = audioSinkConfig
        // A codec change can produce a buffer for the new period before Media3 delivers
        // its stream-offset callback and configures the same period a second time.
        if (period == null || period != audioSinkConfig.mediaPeriodId) decoded = 0
        period = audioSinkConfig.mediaPeriodId
        draining = false
        pendingLimit = -1
        val format = audioSinkConfig.format
        val pcm = format.sampleMimeType == MimeTypes.AUDIO_RAW
        padded = audioSinkConfig.takeIf { pcm && format.encoderPadding > 0 }
        opus = if (pcm && format.sampleRate == OpusUtil.SAMPLE_RATE && format.encoderPadding == 0) {
            format.customData as? OpusBoundary
        } else null
        frameBytes = if (pcm && format.sampleRate == OpusUtil.SAMPLE_RATE) {
            Util.getPcmFrameSize(format.pcmEncoding, format.channelCount)
        } else 0
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        val boundary = opus
        if (frameBytes <= 0 || boundary == null) {
            afterReset = false
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        val limit = buffer.limit()
        // Media3 retries a partial write with the same buffer. Count each packet exactly once.
        if (pendingLimit < 0) {
            val frames = buffer.remaining() / frameBytes
            var skip = 0
            pendingTimeUs = presentationTimeUs
            // Only a reset can start midway through a stream. A playlist successor
            // starts at zero even if its stream offset callback arrives a buffer late.
            if (afterReset && targetUs > streamOffsetUs && presentationTimeUs >= streamOffsetUs) {
                decoded = opusFrames(presentationTimeUs - streamOffsetUs)
                val target = opusFrames(targetUs - streamOffsetUs)
                skip = (target - decoded).coerceIn(0, frames.toLong()).toInt()
                if (skip > 0) pendingTimeUs = targetUs
            }
            val cut = boundary.padding(decoded, frames)
            if (skip + cut >= frames) {
                buffer.position(limit)
                return true
            }
            afterReset = false
            buffer.position(buffer.position() + skip * frameBytes)
            pendingLimit = limit - cut * frameBytes
            decoded += frames
        }
        buffer.limit(pendingLimit)
        val complete = try {
            super.handleBuffer(buffer, pendingTimeUs, encodedAccessUnitCount)
        } finally {
            buffer.limit(limit)
        }
        if (complete) {
            buffer.position(limit)
            pendingLimit = -1
        }
        return complete
    }

    override fun playToEndOfStream() {
        // In 1.11.1 TrimmingAudioProcessor releases held padding on an ordinary drain.
        // Reassert the same configuration once at terminal EOS so its existing gapless
        // path also drops the final item's declared padding. Never strip it a second time.
        val config = padded
        if (config != null && !draining) {
            draining = true
            try {
                super.configure(config)
            } catch (error: AudioSink.ConfigurationException) {
                throw AudioSink.WriteException(AudioTrack.ERROR_BAD_VALUE, config.format, false)
                    .apply { initCause(error) }
            }
        }
        super.playToEndOfStream()
    }

    private fun resetCounters() {
        previousConfig = null
        draining = false
        afterReset = true
        decoded = 0
        pendingLimit = -1
    }

    override fun flush() {
        resetCounters()
        super.flush()
    }

    override fun reset() {
        resetCounters()
        period = null
        padded = null
        opus = null
        super.reset()
    }
}
