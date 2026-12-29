package com.yp.jupiter.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import com.yp.jupiter.core.SoundSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.flow.StateFlow

@UnstableApi
internal class SoundSink(delegate: AudioSink, private val settings: StateFlow<SoundSettings>) :
    ForwardingAudioSink(delegate) {
    private var source: Format? = null
    private var tags = GainTags()
    private var dsp: SoundProcessor? = null
    private var output = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
    private var pending = false
    private var bypass = false

    // Decoder output formats can discard the original container tags.
    fun input(format: Format) {
        if (format === source) return
        source = format
        val metadata = format.metadata
        tags = GainTags().apply {
            if (metadata != null) for (i in 0 until metadata.length()) {
                when (val tag = metadata[i]) {
                    is VorbisComment -> read(tag.key, tag.value)
                    is TextInformationFrame -> if (tag.id == "TXXX") read(tag.description, tag.values.firstOrNull())
                    is InternalFrame -> read(tag.description, tag.text)
                }
            }
        }
        dsp?.clear()
    }

    override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
        super.configure(audioSinkConfig)
        val f = audioSinkConfig.format
        dsp = if (f.sampleMimeType == MimeTypes.AUDIO_RAW && f.channelCount > 0 && f.sampleRate > 0 &&
            (f.pcmEncoding == C.ENCODING_PCM_16BIT || f.pcmEncoding == C.ENCODING_PCM_FLOAT)
        ) SoundProcessor(f.sampleRate, f.channelCount, f.pcmEncoding == C.ENCODING_PCM_FLOAT) else null
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (!pending) {
            val processor = dsp
            if (bypass || processor == null || !processor.active(settings.value, tags)) {
                bypass = !super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
                return !bypass
            }
            if (output.capacity() < buffer.remaining()) {
                output = ByteBuffer.allocateDirect(buffer.remaining()).order(ByteOrder.nativeOrder())
            }
            output.clear()
            processor.process(buffer, output)
            output.flip()
        }
        // A partially consumed buffer must be retried with identical data and filter history.
        val before = output.position()
        val done = super.handleBuffer(output, presentationTimeUs, encodedAccessUnitCount)
        buffer.position(buffer.position() + output.position() - before)
        pending = !done
        return done
    }

    override fun flush() {
        super.flush()
        pending = false
        bypass = false
        dsp?.clear()
    }

    override fun reset() {
        super.reset()
        pending = false
        bypass = false
        dsp = null
        source = null
    }
}
