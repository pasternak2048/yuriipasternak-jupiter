package com.yp.jupiter.playback

import android.content.Context
import com.yp.jupiter.core.SoundSettings
import kotlinx.coroutines.flow.StateFlow
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioTrackAudioOutput
import androidx.media3.exoplayer.audio.ForwardingAudioOutputProvider
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** All decks delegate focus to the single playback coordinator. */
@UnstableApi
internal class DeckFactory(
    private val context: Context,
    private val instrument: (() -> (AudioTrackAudioOutput, AudioOutputProvider.OutputConfig) -> AudioOutput)?,
) {
    // Instrumentation can observe the same output configuration as production on each deck.
    internal var sound: StateFlow<SoundSettings> = kotlinx.coroutines.flow.MutableStateFlow(SoundSettings())
    @Inject constructor(@ApplicationContext context: Context, client: PlaybackClient) : this(context, null) {
        sound = client.sound
    }

    fun create(clock: DeckClock): ExoPlayer {
        val selector = DefaultTrackSelector(context)
        selector.setParameters(
            selector.buildUponParameters()
                .setTunnelingEnabled(false)
                .setAudioOffloadPreferences(
                    AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                        .build()
                )
                .build()
        )
        // With the default 500 ms PCM buffer a short B can already be drained when the
        // coordinator learns A has handed off. Leave room to append C before the sink stops.
        // Media3 still enforces the platform minimum on routes with larger buffers.
        val output = AudioTrackAudioOutputProvider.Builder(context)
            .setAudioTrackBufferSizeProvider(
                DefaultAudioTrackBufferSizeProvider.Builder().setTargetPcmBufferDurationUs(200_000).build()
            )
            .build()
        val monitor = instrument?.invoke()
        val observed = object : ForwardingAudioOutputProvider(output) {
            override fun getAudioOutput(config: AudioOutputProvider.OutputConfig): AudioOutput {
                val sink = super.getAudioOutput(config) as AudioTrackAudioOutput
                return clock.observe(monitor?.invoke(sink, config) ?: sink, sink.audioTrack)
            }
        }
        return ExoPlayer.Builder(context)
            .setRenderersFactory(TrimRenderers(context, sound))
            .setMediaSourceFactory(DefaultMediaSourceFactory(context, TrimExtractors()))
            .setAudioOutputProvider(observed)
            .setLooper(Looper.getMainLooper())
            .setTrackSelector(selector)
            .setUsePlatformDiagnostics(false)
            .setAudioAttributes(AudioAttributes.DEFAULT, false)
            .setSkipSilenceEnabled(false)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
    }
}
