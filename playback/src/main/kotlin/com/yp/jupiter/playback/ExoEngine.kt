package com.yp.jupiter.playback

import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.PlaybackFailure
import com.yp.jupiter.core.TransitionSettings
import javax.inject.Inject

/** Main-looper adapter. A successor occupies either the playlist or the second deck, never both. */
@UnstableApi
internal class ExoEngine @Inject constructor(private val factory: DeckFactory) : PlaybackEngine {
    private class Slot(val source: EngineTrack, generation: Long) {
        // Even two plays of the same queue occurrence have different renderer identities.
        val item: MediaItem = MediaItem.Builder().setMediaId(generation.toString()).setUri(source.uri).build()
    }

    private enum class Stage { WAITING, PLAYLIST, CUED, SUBMITTED }
    private class Plan(val next: Slot, val settings: TransitionSettings, val requestedAtMs: Long) {
        var stage = Stage.WAITING
        var endMs = 0L
        var window: FadeWindow? = null
        var submittedAtMs = 0L
        var predictedOnsetNs = 0L
    }

    private class Tail(val entry: EntryId, val window: FadeWindow, var onsetNs: Long)

    // Local diagnostics for engine validation. No identifiers, URIs or logs.
    internal enum class FadeIssue { LATE_PLAN, NOT_READY, PREPARATION_FAILED }
    internal var lastFadeIssue: FadeIssue? = null
        private set
    internal val overlapPlaying get() = tail != null && active.isPlaying && other?.isPlaying == true

    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { reconcile() }
    private val events: Player.Listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (loaded == null || !events.containsAny(
                    Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_PLAYER_ERROR,
                    Player.EVENT_TIMELINE_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED
                )
            ) return
            // Always sample the live generation. An event may have been queued before a seek/edit.
            reconcile()
            if (player === active) listener?.onChanged()
        }
    }

    private var generation = 0L
    private val clocks = mutableMapOf<ExoPlayer, DeckClock>()
    var onRoute: ((android.media.AudioDeviceInfo) -> Unit)? = null
    var visualizationEnabled = true
        set(value) {
            field = value
            clocks.values.forEach { it.captureSpectrum = value }
        }
    fun spectrumInputs(): List<Pair<SpectrumInput, Float>> = clocks.mapNotNull { (deck, clock) ->
        if (released || !deck.isPlaying || deck.volume <= 0f) null
        else clock.spectrum?.let { it to deck.volume }
    }
    private var startsAtZero = false
    private var active: ExoPlayer = createDeck()
    private var other: ExoPlayer? = null
    private var loaded: Slot? = null
    private var pending: Plan? = null
    private var tail: Tail? = null
    private var master = 1f
    private var incomingGain = 0f
    private var failed = false
    private var released = false

    override var listener: PlaybackEngine.Listener? = null
    override val current get() = loaded?.source
    override var playWhenReady = false
        private set
    override val playing get() = playWhenReady && active.isPlaying
    override val buffering get() = loaded != null && (active.playbackState == Player.STATE_BUFFERING ||
        (playWhenReady && active.playbackState == Player.STATE_ENDED && pending != null))
    override val positionMs: Long
        get() = when {
            loaded == null -> 0
            active.matches(loaded) -> tail?.let { presentedPosition(it, System.nanoTime()) } ?: active.currentPosition
            else -> pending?.endMs ?: 0 // Native auto-advance, still awaiting the presentation clock.
        }

    private fun createDeck(): ExoPlayer {
        val clock = DeckClock { device ->
            if (!released && active.isPlaying) onRoute?.invoke(device)
        }.apply { captureSpectrum = visualizationEnabled }
        return factory.create(clock).also { clocks[it] = clock; it.addListener(events) }
    }
    private fun ExoPlayer.matches(slot: Slot?) = slot != null && currentMediaItem?.mediaId == slot.item.mediaId

    override fun load(item: EngineTrack, positionMs: Long, play: Boolean) {
        stop()
        val slot = Slot(item, ++generation)
        startsAtZero = positionMs == 0L
        loaded = slot
        active.volume = master
        active.setMediaItem(slot.item, positionMs.coerceAtLeast(0))
        active.prepare()
        if (play) this.play()
    }

    override fun plan(next: EngineTrack?, settings: TransitionSettings) {
        if (loaded == null || failed) return
        val prior = pending
        if (prior != null && prior.next.source == next && prior.settings == settings) return
        // Resolution of the successor is asynchronous. If it completed after the marker,
        // the coordinator must plan again from the new current occurrence.
        if (prior != null && promoteIfStarted(prior)) return
        val position = positionMs
        cancelPlan()
        if (next != null) pending = Plan(Slot(next, ++generation), settings, position)
        reconcile()
    }

    override fun play() {
        val item = current ?: return
        if (failed) return load(item, positionMs, true)
        if (active.playbackState == Player.STATE_ENDED && pending == null) active.seekTo(0)
        playWhenReady = true
        active.play()
        if (tail != null || pending?.stage == Stage.SUBMITTED) other?.play()
        reconcile()
    }

    override fun pause() {
        playWhenReady = false
        tail?.onsetNs = 0L
        pending?.predictedOnsetNs = 0L
        handler.removeCallbacks(tick)
        active.pause()
        other?.pause()
    }

    override fun seek(positionMs: Long) {
        if (loaded == null) return
        val prior = pending
        if (prior != null && promoteIfStarted(prior)) return
        cancelPlan()
        retireTail()
        startsAtZero = false
        active.seekTo(positionMs.coerceAtLeast(0))
        if (prior != null) plan(prior.next.source, prior.settings)
    }

    override fun setGain(gain: Float) {
        master = gain.coerceIn(0f, 1f)
        applyGains()
    }

    override fun removeTail(entry: EntryId) {
        if (tail?.entry != entry) return
        retireTail()
        reconcile()
    }

    private fun applyGains() {
        val share = when {
            tail != null -> incomingGain
            pending?.stage == Stage.SUBMITTED -> 1f - incomingGain
            else -> 1f
        }
        active.volume = master * share
        other?.volume = master * (1f - share)
    }

    private fun cancelPlan() {
        val plan = pending ?: return
        pending = null
        when (plan.stage) {
            Stage.PLAYLIST -> {
                if (active.matches(plan.next)) active.seekTo(0, plan.endMs)
                active.removeMediaItem(1)
            }
            Stage.CUED, Stage.SUBMITTED -> other?.resetDeck()
            Stage.WAITING -> Unit
        }
        applyGains()
    }

    private fun retireTail() {
        if (tail == null) return
        tail = null
        other?.resetDeck()
        applyGains()
    }

    private fun arm(plan: Plan) {
        val end = active.duration.takeIf { it > 0 } ?: checkNotNull(current).track.durationMs
        // An unresolved timeline is common during initial preparation. Let the decoder report
        // the duration before making a permanent decision to use a single playlist.
        if (plan.settings.crossfade && end <= 0 && active.playbackState == Player.STATE_BUFFERING) return
        plan.endMs = end.coerceAtLeast(0)
        val incoming = other?.takeIf { it.matches(plan.next) }?.duration?.takeIf { it > 0 }
            ?: plan.next.source.track.durationMs
        val window = FadeWindow.resolve(plan.settings, end, incoming)
        if (window == null || plan.requestedAtMs > window.startMs) {
            if (window != null) lastFadeIssue = FadeIssue.LATE_PLAN
            if (plan.stage == Stage.CUED) other?.resetDeck()
            plan.stage = Stage.PLAYLIST
            active.addMediaItem(plan.next.item)
            return
        }
        plan.window = window
        if (tail != null || plan.stage == Stage.CUED) return
        // Keep the successor resolved, but don't hold a second decoder and
        // AudioTrack for the entire song. Allow 15 s before the earliest fade,
        // even if the incoming file turns out to be longer than its tags say.
        if (active.playbackState != Player.STATE_ENDED) {
            val waitMs = end - plan.settings.seconds * 1_000L - active.currentPosition - 15_000L
            if (waitMs > 0 && (active.duration > 0 || active.playbackState == Player.STATE_BUFFERING)) {
                // Pause, seek, queue edits and timeline changes all reconcile again.
                if (active.isPlaying) schedule(waitMs)
                return
            }
        }
        val deck = other ?: createDeck().also { other = it }
        plan.stage = Stage.CUED
        deck.pause()
        deck.volume = 0f
        deck.setMediaItem(plan.next.item)
        deck.prepare()
    }

    override fun reconcile() {
        handler.removeCallbacks(tick)
        if (loaded == null || failed) return
        val plan = pending
        val error = active.playerError
        if (error != null) {
            if (active.matches(plan?.next)) return finish()
            failed = true
            pause()
            cancelPlan()
            retireTail()
            listener?.onFailure(error.reason())
            return
        }
        if (!playWhenReady) return
        tail?.let { updateTail(it) }
        if (plan == null) {
            if (active.playbackState == Player.STATE_ENDED) finish()
            else if (tail != null) schedule()
            return
        }
        if (plan.stage == Stage.WAITING || plan.stage == Stage.CUED) arm(plan)
        when (plan.stage) {
            Stage.WAITING -> if (tail != null) schedule() // The tail still owns the second decoder.
            Stage.PLAYLIST -> {
                if (active.matches(plan.next)) {
                    awaitProgress(plan, active)
                } else if (active.playbackState == Player.STATE_ENDED) {
                    active.seekToDefaultPosition(1) // A late edit appended a successor at EOS.
                } else if (tail != null) schedule()
            }
            Stage.CUED, Stage.SUBMITTED -> updateFade(plan)
        }
    }

    private fun updateFade(plan: Plan) {
        val next = checkNotNull(other)
        if (!next.matches(plan.next)) return
        if (next.playerError != null || (plan.stage == Stage.CUED && next.playbackState == Player.STATE_ENDED)) {
            lastFadeIssue = FadeIssue.PREPARATION_FAILED
            cancelPlan()
            // Keep A audible. The service can retry B as the current item when A ends.
            if (active.playbackState == Player.STATE_ENDED) finish()
            return
        }
        val window = checkNotNull(plan.window)
        if (plan.stage == Stage.CUED) {
            val ended = active.playbackState == Player.STATE_ENDED
            if (!active.isPlaying && !ended) return
            val now = System.nanoTime()
            val anchor = clocks[active]?.anchor(now)?.takeIf { startsAtZero }
            // Match the current route's measured startup latency. Wall-clock starts
            // alone are unreliable on cold, paused, stalled or re-routed outputs.
            val onset = anchor?.let { it.frameZeroNs + window.startMs * 1_000_000L }
            val delay = if (anchor != null && onset != null) {
                val lead = anchor.leadNs(clocks[next]?.prefillNs(now) ?: 0L)
                (onset - now - lead) / 1_000_000L
            } else window.startMs - active.currentPosition
            // Refresh the route clock before the final second. Keep the original
            // onset calculation and 8 ms gain cadence throughout the overlap.
            if (!ended && delay > 0) return schedule(
                if (delay > 2_000) minOf(delay - 1_000, 5_000) else minOf(delay, 1_000)
            )
            if (next.playbackState != Player.STATE_READY) {
                lastFadeIssue = FadeIssue.NOT_READY
                return // Wait for a state change, never run a muted deck to simulate readiness.
            }
            plan.stage = Stage.SUBMITTED
            plan.predictedOnsetNs = onset ?: 0L
            plan.submittedAtMs = next.currentPosition
            incomingGain = window.incomingGain(active.currentPosition, 0)
            applyGains()
            next.play()
        }
        awaitProgress(plan, next)
    }

    // Reduced-confidence presentation estimate. Media3's advancing media clock is observable
    // on either path. The item callback alone can fire before the first sample is presented.
    private fun promoteIfStarted(plan: Plan): Boolean {
        if (!playWhenReady) return false
        val deck = when (plan.stage) {
            Stage.PLAYLIST -> active
            Stage.SUBMITTED -> other ?: return false
            else -> return false
        }
        if (!deck.matches(plan.next) || deck.playerError != null ||
            (!deck.isPlaying && deck.playbackState != Player.STATE_ENDED) ||
            deck.currentPosition <= plan.submittedAtMs
        ) return false
        if (plan.stage == Stage.SUBMITTED && plan.predictedOnsetNs != 0L) {
            val now = System.nanoTime()
            if (now < plan.predictedOnsetNs && clocks[deck]?.anchor(now) == null) return false
        }
        handoff(plan)
        return true
    }

    private fun awaitProgress(plan: Plan, deck: ExoPlayer) {
        if (promoteIfStarted(plan)) return
        if (deck.playbackState != Player.STATE_ENDED) {
            if (deck.isPlaying) schedule()
            return
        }
        // No advancing position, for example an empty successor. Avoid polling it forever.
        if (plan.stage == Stage.SUBMITTED) {
            lastFadeIssue = FadeIssue.PREPARATION_FAILED
            cancelPlan()
            if (active.playbackState != Player.STATE_ENDED) return
        }
        finish()
    }

    private fun handoff(plan: Plan) {
        val previous = checkNotNull(loaded)
        pending = null
        loaded = plan.next
        if (plan.stage == Stage.PLAYLIST) {
            startsAtZero = false
            active.removeMediaItem(0)
        } else {
            startsAtZero = true
            val outgoing = active
            active = checkNotNull(other)
            other = outgoing
            tail = Tail(previous.source.entry, checkNotNull(plan.window), plan.predictedOnsetNs)
            updateTail(checkNotNull(tail))
        }
        schedule()
        listener?.onHandoff(plan.next.source)
    }

    // Media3 can report advancing media time before the first frame reaches the route.
    // Use the scheduled onset only while waiting for an advancing physical timestamp.
    private fun presentedPosition(fading: Tail, now: Long): Long {
        if (!active.isPlaying || fading.onsetNs == 0L) return active.currentPosition
        clocks[active]?.anchor(now)?.let { return it.positionMs(now) }
        val elapsed = now - fading.onsetNs
        return if (elapsed in 0L..500_000_000L) elapsed / 1_000_000L else active.currentPosition
    }

    private fun updateTail(fading: Tail) {
        val outgoing = checkNotNull(other)
        val now = System.nanoTime()
        if (!active.isPlaying) fading.onsetNs = 0
        val elapsed = presentedPosition(fading, now)
        if (outgoing.playerError != null || outgoing.playbackState == Player.STATE_ENDED ||
            elapsed >= fading.window.overlapMs
        ) {
            retireTail()
            return
        }
        val playing = active.isPlaying
        if (outgoing.playWhenReady != playing) outgoing.playWhenReady = playing
        if (!playing) return
        val outgoingMs = if (fading.onsetNs != 0L) clocks[outgoing]?.anchor(now)?.positionMs(now) else null
        incomingGain = fading.window.incomingGain(outgoingMs ?: outgoing.currentPosition, elapsed, incomingGain)
        applyGains()
    }

    private fun schedule(delayMs: Long = 8L) {
        handler.postDelayed(tick, delayMs)
    }

    private fun finish() {
        pause()
        cancelPlan()
        retireTail()
        listener?.onEnded()
    }

    private fun ExoPlayer.resetDeck() {
        pause()
        stop()
        clearMediaItems()
    }

    override fun stop() {
        handler.removeCallbacks(tick)
        playWhenReady = false
        failed = false
        loaded = null
        pending = null
        tail = null
        lastFadeIssue = null
        active.resetDeck()
        other?.resetDeck()
    }

    override fun release() {
        if (released) return
        released = true
        listener = null
        stop()
        active.release()
        other?.release()
    }

    private fun PlaybackException.reason() = when (errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> PlaybackFailure.UNAVAILABLE
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> PlaybackFailure.UNSUPPORTED
        else -> PlaybackFailure.ENGINE
    }
}
