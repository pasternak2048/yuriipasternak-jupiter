package com.yp.jupiter.playback

import android.content.Context
import androidx.core.net.toUri
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManager
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.PlaybackFailure
import com.yp.jupiter.core.TransitionSettings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.filterNotNull

internal fun outputEngine(context: Context, local: PlaybackEngine, catalog: Catalog, scope: CoroutineScope, focus: AudioFocus): PlaybackEngine =
    CastEngine(context, local, catalog, scope, focus)

// Jupiter owns queue order, repeat, history and checkpoints. The TV renders one occurrence at a time.
private class CastEngine(
    private val context: Context,
    private val local: PlaybackEngine,
    private val catalog: Catalog,
    private val scope: CoroutineScope,
    private val focus: AudioFocus,
) : PlaybackEngine, SessionManagerListener<CastSession> {
    private var manager: SessionManager? = null
    private var session: CastSession? = null
    private var client: RemoteMediaClient? = null
    private var server: CastMediaServer? = null
    private var connection: Job? = null
    private var loading: Job? = null
    private var item: EngineTrack? = null
    private var url: String? = null
    private var requested = false
    private var waiting = false
    private var started = false
    private var position = 0L
    private var generation = 0L
    private var watchdog: Job? = null
    private var retried = false
    private var planned: EngineTrack? = null
    private var transitions: TransitionSettings? = null

    override var listener: PlaybackEngine.Listener?
        get() = local.listener
        set(value) { local.listener = value }
    override val remote get() = client != null
    override val current get() = if (remote) item else local.current
    override val playing get() = if (remote) started else local.playing
    override val buffering get() = if (remote) waiting else local.buffering
    override val playWhenReady get() = if (remote) requested else local.playWhenReady
    override val positionMs: Long get() {
        val active = client ?: return local.positionMs
        if (started && session?.isConnected == true && active.mediaInfo?.contentId == url) position = active.approximateStreamPosition.coerceAtLeast(0)
        return position
    }

    private val callback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            val active = client ?: return
            val status = active.mediaStatus ?: return
            val expected = url ?: return
            if (status.mediaInfo?.contentId != expected) return
            when (status.playerState) {
                MediaStatus.PLAYER_STATE_PLAYING -> {
                    started = true
                    waiting = false
                    requested = true
                }
                MediaStatus.PLAYER_STATE_PAUSED -> {
                    position = status.streamPosition
                    started = false
                    waiting = false
                    requested = false
                }
                MediaStatus.PLAYER_STATE_BUFFERING, MediaStatus.PLAYER_STATE_LOADING -> {
                    if (started) position = status.streamPosition.coerceAtLeast(0)
                    started = false
                    waiting = true
                }
                MediaStatus.PLAYER_STATE_IDLE -> {
                    if (status.idleReason == MediaStatus.IDLE_REASON_NONE) return
                    url = null
                    started = false
                    waiting = false
                    requested = false
                    when (status.idleReason) {
                        MediaStatus.IDLE_REASON_FINISHED -> {
                            position = item?.track?.durationMs ?: position
                            listener?.onEnded()
                        }
                        MediaStatus.IDLE_REASON_ERROR -> listener?.onFailure(PlaybackFailure.UNSUPPORTED)
                        else -> listener?.onChanged()
                    }
                    return
                }
            }
            watchBuffering()
            listener?.onChanged()
        }
    }

    // Repeated BUFFERING messages must not keep extending the timeout.
    private fun watchBuffering() {
        if (!waiting || !requested) {
            watchdog?.cancel()
            watchdog = null
            return
        }
        if (watchdog != null) return
        val token = generation
        watchdog = scope.launch {
            delay(12_000)
            if (generation != token || !waiting || !requested) return@launch
            val song = item ?: return@launch
            watchdog = null
            if (retried) {
                listener?.onFailure(PlaybackFailure.ENGINE)
            } else {
                retried = true
                sendTrack(song, position, true)
            }
        }
    }

    init {
        scope.launch {
            CastOutput.context.filterNotNull().collect { sdk ->
                val sessions = sdk.sessionManager
                manager = sessions
                sessions.addSessionManagerListener(this@CastEngine, CastSession::class.java)
                sessions.currentCastSession?.takeIf { it.isConnected }?.let(::connect)
            }
        }
    }

    private fun connect(target: CastSession) {
        if (session === target) return
        disconnect()
        session = target
        val receiver = target.castDevice?.inetAddress
        val player = target.remoteMediaClient
        if (receiver == null || player == null) return unavailable()
        connection = scope.launch {
            var pending: CastMediaServer? = null
            try {
                withContext(Dispatchers.IO) { pending = CastMediaServer(context, receiver) }
                if (session !== target) return@launch
                local.reconcile()
                val song = local.current
                val offset = local.positionMs
                val play = local.playWhenReady
                local.stop()
                local.setGain(1f)
                focus.abandon()
                server = pending
                pending = null
                client = player
                player.registerCallback(callback)
                if (song != null) load(song, offset, play)
                listener?.onChanged()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                unavailable()
            } finally {
                pending?.close()
            }
        }
    }

    private fun unavailable() {
        manager?.endCurrentSession(false)
        disconnect()
        listener?.onFailure(PlaybackFailure.ENGINE)
    }

    private fun disconnect(restore: Boolean = true) {
        connection?.cancel()
        session = null
        val active = client ?: return
        val song = item
        val offset = positionMs
        active.unregisterCallback(callback)
        invalidate()
        server?.close()
        server = null
        client = null
        if (restore) {
            if (song != null) {
                local.load(song, offset, false)
                transitions?.let { local.plan(planned, it) }
            }
            listener?.onChanged()
        }
    }

    private fun invalidate() {
        generation++
        watchdog?.cancel()
        watchdog = null
        loading?.cancel()
        server?.revoke()
        item = null
        url = null
        requested = false
        started = false
        waiting = false
    }

    override fun load(item: EngineTrack, positionMs: Long, play: Boolean) {
        retried = false
        sendTrack(item, positionMs, play)
    }

    private fun sendTrack(item: EngineTrack, positionMs: Long, play: Boolean) {
        val active = client ?: return local.load(item, positionMs, play)
        invalidate()
        val token = generation
        this.item = item
        position = positionMs
        requested = play
        waiting = true
        watchBuffering()
        loading = scope.launch {
            try {
                val song = item.track
                val art = try { withTimeoutOrNull(1200) { catalog.artwork(song.id, 512) } }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { null }
                ensureActive()
                val host = checkNotNull(server)
                val mime = when (song.mimeType) {
                    "audio/x-flac" -> "audio/flac"
                    "audio/x-m4a" -> "audio/mp4"
                    else -> song.mimeType.ifBlank { "audio/mpeg" }
                }
                val address = host.publish(item.uri, mime, art)
                val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
                    putString(MediaMetadata.KEY_TITLE, song.title)
                    putString(MediaMetadata.KEY_ARTIST, song.artist)
                    putString(MediaMetadata.KEY_ALBUM_TITLE, song.album)
                    host.artworkUrl()?.let { addImage(WebImage(it.toUri())) }
                }
                val info = MediaInfo.Builder(address).setContentType(mime)
                    .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED).setMetadata(metadata)
                    .apply { if (song.durationMs > 0) setStreamDuration(song.durationMs) }.build()
                url = address
                val request = MediaLoadRequestData.Builder().setMediaInfo(info)
                    .setCurrentTime(position).setAutoplay(requested).build()
                active.load(request).setResultCallback { result ->
                    if (generation != token || url != address) return@setResultCallback
                    if (!result.status.isSuccess) listener?.onFailure(PlaybackFailure.ENGINE)
                    else callback.onStatusUpdated()
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (generation == token) listener?.onFailure(PlaybackFailure.ENGINE)
            }
        }
    }

    override fun play() {
        val active = client ?: return local.play()
        requested = true
        watchBuffering()
        if (url != null) active.play()
        else if (!waiting) item?.let { load(it, position, true) }
    }

    override fun pause() {
        val active = client ?: return local.pause()
        position = positionMs
        requested = false
        watchBuffering()
        if (url != null) active.pause()
    }

    override fun seek(positionMs: Long) {
        val active = client ?: return local.seek(positionMs)
        position = positionMs
        if (url != null) active.seek(MediaSeekOptions.Builder().setPosition(position).build())
    }

    override fun plan(next: EngineTrack?, settings: TransitionSettings) {
        planned = next
        transitions = settings
        if (!remote) local.plan(next, settings)
    }
    override fun setGain(gain: Float) { if (!remote) local.setGain(gain) }
    override fun removeTail(entry: EntryId) { if (!remote) local.removeTail(entry) }
    override fun reconcile() { if (!remote) local.reconcile() }
    override fun stop() {
        val active = client ?: return local.stop()
        val owned = url != null && active.mediaInfo?.contentId == url
        invalidate()
        if (owned) active.stop()
    }
    override fun release() {
        manager?.removeSessionManagerListener(this, CastSession::class.java)
        stop()
        disconnect(restore = false)
        local.release()
    }

    override fun onSessionStarted(session: CastSession, id: String) = connect(session)
    override fun onSessionResumed(session: CastSession, suspended: Boolean) = connect(session)
    override fun onSessionEnding(session: CastSession) { if (this.session === session) disconnect() }
    override fun onSessionEnded(session: CastSession, reason: Int) = onSessionEnding(session)
    override fun onSessionSuspended(session: CastSession, reason: Int) = onSessionEnding(session)
    override fun onSessionStartFailed(session: CastSession, reason: Int) = onSessionEnding(session)
    override fun onSessionResumeFailed(session: CastSession, reason: Int) = onSessionEnding(session)
    override fun onSessionStarting(session: CastSession) = Unit
    override fun onSessionResuming(session: CastSession, id: String) = Unit
}
