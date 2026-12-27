package com.yp.jupiter.playback

import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.PlaybackFailure
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TransitionSettings

internal data class EngineTrack(val entry: EntryId, val track: Track, val uri: String)

/** Main-looper renderer. The service orders commands and resolves local sources. */
internal interface PlaybackEngine {
    interface Listener {
        fun onChanged()
        fun onHandoff(next: EngineTrack)
        fun onEnded()
        fun onFailure(reason: PlaybackFailure)
    }

    val remote: Boolean get() = false
    var listener: Listener?
    val current: EngineTrack?
    val positionMs: Long
    val playing: Boolean
    val buffering: Boolean
    val playWhenReady: Boolean
    fun load(item: EngineTrack, positionMs: Long, play: Boolean)
    fun plan(next: EngineTrack?, settings: TransitionSettings)
    fun play()
    fun pause()
    fun seek(positionMs: Long)
    fun setGain(gain: Float)
    fun removeTail(entry: EntryId)
    fun reconcile()
    fun stop()
    fun release()
}
