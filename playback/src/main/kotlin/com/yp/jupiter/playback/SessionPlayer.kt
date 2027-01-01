package com.yp.jupiter.playback

import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.PlaybackState
import com.yp.jupiter.core.Track

/** A single public timeline. URI, queue membership and play history remain private. */
@UnstableApi
internal class SessionPlayer(
    private val send: (PlaybackCommand) -> Unit,
    private val setPlaying: (Boolean) -> Unit,
) : SimpleBasePlayer(Looper.getMainLooper()) {
    private var snapshot = PlaybackState()
    private var anchorTime = 0L
    private var anchorPosition = 0L
    private var currentIndex = -1
    private var artwork: ByteArray? = null

    fun publishArtwork(track: Track, bytes: ByteArray?) {
        if (track != snapshot.track) return
        artwork = bytes
        invalidateState()
    }

    fun publish(state: PlaybackState, progressOnly: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        val previous = snapshot
        if (previous.queue !== state.queue) currentIndex = state.queue.order.indexOf(state.queue.current)
        if (snapshot.track != state.track) artwork = null
        snapshot = state
        // Media3 advances a playing position itself. Keep the latest snapshot for controller reads,
        // but always publish explicit seeks, handoffs, pauses, failures and clock corrections.
        if (progressOnly && state.playing && state.playWhenReady && !state.buffering &&
            previous.queue === state.queue && previous.copy(positionMs = state.positionMs) == state &&
            kotlin.math.abs(state.positionMs - anchorPosition - (now - anchorTime)) < 150L) return
        anchorTime = now
        anchorPosition = state.positionMs
        invalidateState()
    }

    override fun getState(): State {
        val current = snapshot.track
        val commands = Player.Commands.Builder().addAll(
            COMMAND_GET_CURRENT_MEDIA_ITEM, COMMAND_GET_METADATA, COMMAND_GET_TIMELINE,
            COMMAND_GET_AUDIO_ATTRIBUTES, COMMAND_RELEASE, COMMAND_PLAY_PAUSE,
            COMMAND_PREPARE, COMMAND_STOP,
        )
        val state = State.Builder().setRepeatMode(
            when {
                snapshot.queue.repeatOne -> Player.REPEAT_MODE_ONE
                snapshot.queue.repeat -> Player.REPEAT_MODE_ALL
                else -> Player.REPEAT_MODE_OFF
            }
        )
        if (current != null) {
            val index = currentIndex
            val previous = index > 0 || snapshot.queue.repeat
            val next = index < snapshot.queue.order.lastIndex || snapshot.queue.repeat
            if (previous) commands.addAll(COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            if (next) {
                commands.addAll(COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            }
            commands.add(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            val metadata = MediaMetadata.Builder()
                .setTitle(current.title).setArtist(current.artist).setAlbumTitle(current.album)
                .apply { artwork?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) } }
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()
            val id = snapshot.queue.current?.value ?: current.id.value.toString()
            val item = MediaItem.Builder().setMediaId(id).setMediaMetadata(metadata).build()
            val timeline = MediaItemData.Builder(id).setMediaItem(item).setIsSeekable(true)
                .setDurationUs(if (current.durationMs > 0) current.durationMs * 1000 else C.TIME_UNSET).build()
            // BasePlayer derives skip targets from timeline windows. Expose no neighbouring metadata.
            val windows = buildList {
                if (previous) add(MediaItemData.Builder("previous").build())
                add(timeline)
                if (next) add(MediaItemData.Builder("next").build())
            }
            state.setPlaylist(windows).setCurrentMediaItemIndex(if (previous) 1 else 0)
                .setContentPositionMs(snapshot.positionMs)
                .setPlaybackState(if (snapshot.buffering) STATE_BUFFERING else STATE_READY)
                .setPlayWhenReady(snapshot.playWhenReady, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        }
        return state.setAvailableCommands(commands.build()).build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean) =
        Futures.immediateVoidFuture().also { setPlaying(playWhenReady) }
    override fun handlePrepare() = Futures.immediateVoidFuture()
    override fun handleStop() = Futures.immediateVoidFuture().also { setPlaying(false) }
    override fun handleRelease() = Futures.immediateVoidFuture()
    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int) =
        Futures.immediateVoidFuture().also {
            when (seekCommand) {
                COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> send(PlaybackCommand.Next)
                COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> send(PlaybackCommand.Previous)
                else -> snapshot.queue.current?.let { entry ->
                    send(PlaybackCommand.Seek(entry, positionMs.coerceAtLeast(0)))
                }
            }
        }
}
