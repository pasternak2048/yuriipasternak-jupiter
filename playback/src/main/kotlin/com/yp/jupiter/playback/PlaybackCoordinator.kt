package com.yp.jupiter.playback

import android.media.AudioManager
import com.yp.jupiter.core.*
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** One main-looper command stream, including completion of asynchronous Room operations. */
internal class PlaybackCoordinator(
    private val scope: CoroutineScope,
    private val engine: PlaybackEngine,
    private val catalog: Catalog,
    private val sources: SourceResolver,
    private val store: PlaybackStore,
    private val preferences: Preferences,
    private val acquireFocus: () -> Boolean,
    private val abandonFocus: () -> Unit,
    private val clock: () -> Long,
    private val queueDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val foreground: () -> Boolean = { true },
    private val backgroundProgress: () -> Boolean = { false },
    private val publish: (state: PlaybackState, progressOnly: Boolean) -> Unit,
) : PlaybackEngine.Listener {
    private val policy = QueuePolicy()
    private val inbox = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private var queue = QueueState()
    private var sequence = 0L
    private var track: Track? = null
    private var event: ListeningEvent? = null
    private var position = 0L
    private var lastSave = 0L
    private var listeningSince: Long? = null
    private var resumeOnGain = false
    private var transientLoss = false
    private var focusEpoch = 0L
    private var failure: PlaybackFailure? = null
    private var settings = TransitionSettings()
    private var preparation: Job? = null
    private var closed = false
    private var generation = 0L
    private var pendingPauses = 0
    private var sleepDeadlineMs: Long? = null
    private var focusGain = 1f
    private val resumeTicks = Channel<Unit>(Channel.CONFLATED)
    private var ticking = false

    fun refreshProgress() {
        if (ticking) resumeTicks.trySend(Unit)
    }

    fun start(commands: ReceiveChannel<PlaybackCommand>) {
        engine.listener = this
        enqueue {
            val saved = store.restore()
            queue = saved.queue
            sequence = saved.sequence
            event = saved.event
            track = queue.currentTrack?.let { catalog.track(it) }
            position = PlaybackState.restored(saved, track).positionMs
            show()
        }
        scope.launch {
            for (action in inbox) {
                try {
                    action()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: SecurityException) {
                    fail(PlaybackFailure.UNAVAILABLE)
                } catch (_: Exception) {
                    fail(PlaybackFailure.STORAGE)
                }
            }
        }
        scope.launch {
            for (command in commands) {
                when {
                    command == PlaybackCommand.Clear -> {
                        interrupt(transient = false)
                        enqueue { dispatch(command) }
                    }
                    command == PlaybackCommand.Toggle && engine.playWhenReady -> interrupt(transient = false)
                    else -> enqueue { dispatch(command) }
                }
            }
        }
        scope.launch {
            catalog.tracks.collect {
                enqueue {
                    val id = queue.currentTrack ?: return@enqueue
                    // A rescan or grant removal can invalidate an already-open descriptor.
                    // The buffered successor must also earn a new source check.
                    if (engine.current != null) {
                        preparation?.cancel()
                        engine.plan(null, settings)
                    }
                    val item = catalog.track(id)
                    track = item
                    val active = engine.current
                    if (active != null && active.entry == queue.current) {
                        if (resolve(active.entry, item)?.uri != active.uri) {
                            select(queue, engine.playWhenReady, resume = true)
                        } else prepareNext()
                    }
                    show()
                }
            }
        }
        scope.launch {
            preferences.settings.map { it.transitions }.distinctUntilChanged().collect { value ->
                enqueue { settings = value; prepareNext() }
            }
        }
        scope.launch {
            while (isActive) {
                if (!ticking) {
                    if (resumeTicks.receiveCatching().isClosed) break
                    continue
                }
                val now = clock()
                val remaining = sleepDeadlineMs?.takeIf { it > 0L }?.minus(now)
                val interval = when {
                    foreground() || (remaining != null && remaining <= FADE_OUT_MS) -> 250L
                    engine.remote || backgroundProgress() -> 1_000L
                    else -> CHECKPOINT_INTERVAL_MS
                }
                val untilSave = lastSave + CHECKPOINT_INTERVAL_MS - now
                val untilTimer = when {
                    remaining == null -> interval
                    remaining > FADE_OUT_MS -> remaining - FADE_OUT_MS
                    else -> remaining.coerceAtLeast(0L)
                }
                val wait = minOf(interval, untilTimer, untilSave.takeIf { it > 0L } ?: interval)
                // Engine callbacks still deliver transitions. Wake early for a
                // returning UI or widget instead of showing a stale playhead.
                if (interval == 250L) delay(wait)
                else withTimeoutOrNull(wait) { resumeTicks.receiveCatching() }
                if (closed) break
                if (!ticking) continue
                val sampledAt = clock()
                val deadline = sleepDeadlineMs
                if (deadline != null && deadline > 0L) {
                    if (sampledAt >= deadline) {
                        sleepDeadlineMs = null
                        interrupt(transient = false)
                        continue
                    }
                    if (deadline - sampledAt < FADE_OUT_MS && !engine.remote) applyGain(now = sampledAt)
                }
                val playing = engine.playing
                val entry = engine.current?.entry
                if (playing || engine.buffering) forActiveGeneration {
                    if (entry != queue.current) return@forActiveGeneration
                    sync(sampledAt, playing)
                    if (sampledAt - lastSave >= CHECKPOINT_INTERVAL_MS) save()
                    show(progressOnly = true)
                }
            }
        }
    }

    suspend fun replaceHistory(replace: suspend () -> Unit) {
        val done = CompletableDeferred<Result<Unit>>(scope.coroutineContext[Job])
        inbox.trySend {
            done.complete(runCatching {
                check(!engine.playWhenReady && !engine.playing && pendingPauses == 0)
                replace()
                // A later seek or resume must never write the pre-restore event back.
                event = null
                event = store.restore().event
            })
        }.getOrThrow()
        done.await().getOrThrow()
    }

    private fun enqueue(action: suspend () -> Unit) {
        if (!closed) inbox.trySend(action)
    }

    private fun show(progressOnly: Boolean = false) {
        val attached = engine.current?.entry == queue.current && queue.current != null
        val intent = attached && engine.playWhenReady
        val state = PlaybackState(queue, track, position, attached && engine.playing,
            attached && engine.buffering, failure, intent, remote = engine.remote,
            sleepDeadlineMs = sleepDeadlineMs)
        val wasTicking = ticking
        ticking = state.playing || state.buffering || intent || (sleepDeadlineMs ?: 0L) > 0
        if (ticking && !wasTicking) resumeTicks.trySend(Unit)
        publish(state, progressOnly)
    }

    // Scale the two local decks together, preserving both their mix and focus ducking.
    private fun applyGain(focus: Float = focusGain, now: Long = clock()) {
        focusGain = focus
        val deadline = sleepDeadlineMs
        val fade = if (deadline == null || deadline == 0L) 1f
            else ((deadline - now) / FADE_OUT_MS.toFloat()).coerceIn(0f, 1f)
        engine.setGain(focus * fade)
    }

    private fun setSleepTimer(minutes: Int?) {
        val wasEndOfTrack = sleepDeadlineMs == 0L
        sleepDeadlineMs = when {
            minutes == null -> null
            queue.current == null || minutes !in 0..1440 -> return
            minutes == 0 -> 0L
            else -> clock() + minutes * 60_000L
        }
        applyGain()
        if (wasEndOfTrack != (sleepDeadlineMs == 0L)) prepareNext()
        if (!foreground()) refreshProgress()
        show()
    }

    /** Only elapsed playing intervals count. Seeking and muted lookahead move no listening clock. */
    private fun sync(now: Long = clock(), active: Boolean = engine.playing) {
        val previous = listeningSince
        if (previous != null) {
            event = event?.advance((now - previous).coerceAtLeast(0), track?.durationMs ?: 0)
        }
        listeningSince = null
        if (engine.current?.entry != queue.current || queue.current == null) return
        position = engine.positionMs.coerceAtLeast(0)
        if (active) {
            if (event == null) {
                event = ListeningEvent(PlayId(UUID.randomUUID().toString()), track?.id ?: return,
                    System.currentTimeMillis(), durationMs = track?.durationMs ?: 0)
            }
            listeningSince = now
        }
    }

    private suspend fun save(
        next: QueueState = queue,
        at: Long = position,
        listening: ListeningEvent? = event,
        naturalEnd: Boolean = false,
        interruption: Boolean = false,
    ): Boolean {
        if (!store.save(Checkpoint(++sequence, next, at, listening, naturalEnd, interruption))) {
            fail(PlaybackFailure.STORAGE)
            return false
        }
        lastSave = clock()
        return true
    }

    private fun releaseFocus() {
        focusEpoch++
        transientLoss = false
        resumeOnGain = false
        abandonFocus()
    }

    private fun fail(error: PlaybackFailure) {
        resumeOnGain = false
        failure = error
        listeningSince = null
        preparation?.cancel()
        engine.pause()
        if (engine.current?.entry != queue.current) engine.stop()
        applyGain(1f)
        releaseFocus()
        show()
    }

    private suspend fun resolve(id: EntryId, item: Track?): EngineTrack? {
        if (item == null || !item.available) return null
        val uri = try {
            sources.localUri(item.id)
        } catch (_: SecurityException) {
            null
        }?.takeIf { it.startsWith("content://") } ?: return null
        return EngineTrack(id, item, uri)
    }

    private fun prepareNext() {
        preparation?.cancel()
        val snapshot = queue
        val id = policy.successor(snapshot)
        if (id == null || engine.current == null || sleepDeadlineMs == 0L) {
            engine.plan(null, settings)
            return
        }
        preparation = scope.launch {
            val next = try {
                val key = snapshot.entries.first { it.id == id }.track
                resolve(id, catalog.track(key))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                null
            }
            if (isActive && !closed && queue === snapshot && engine.current?.entry == snapshot.current) {
                engine.plan(next, settings)
            }
        }
    }

    private suspend fun select(next: QueueState, play: Boolean, resume: Boolean = false) {
        // Fence the old plan before a source lookup or checkpoint can suspend. A late
        // successor must never become audible after a skip, removal or clear.
        preparation?.cancel()
        sync(active = false)
        engine.pause()
        engine.plan(null, settings)
        if (event != null && !save()) return
        val current = next.current
        // Keep the requested occurrence even if its grant expired. Retry and skip must
        // always target the same occurrence the user sees in the error dialog.
        val selected = next.currentTrack?.let { catalog.track(it) }
        val target = current?.let { resolve(it, selected) }
        val start = if (resume) position else 0L
        val retained = if (resume) event else null
        if (!save(next, start, retained, interruption = resume)) return
        generation++
        if (current == null || (sleepDeadlineMs == 0L && !resume)) {
            sleepDeadlineMs = null
        }
        queue = next
        track = selected
        event = retained
        position = start
        resumeOnGain = false
        failure = null
        if (target == null) {
            engine.stop()
            applyGain(1f)
            releaseFocus()
            if (current != null) failure = PlaybackFailure.UNAVAILABLE
        } else {
            val requested = play && pendingPauses == 0 && !transientLoss
            val allowed = requested && acquireFocus()
            if (requested && !allowed) failure = PlaybackFailure.FOCUS
            engine.load(target, position, allowed)
            prepareNext()
        }
        show()
    }

    private suspend fun dispatch(command: PlaybackCommand) {
        if (command is PlaybackCommand.AppendAll && command.tracks.isEmpty()) return
        // Keep bulk ID generation serialized with other commands. Reconcile any handoff after suspension.
        val prepared = if (command is PlaybackCommand.Start || command is PlaybackCommand.AppendAll) {
            val snapshot = queue
            withContext(queueDispatcher) { policy.edit(snapshot, command) } ?: return conflict()
        } else null
        if (closed) return
        engine.reconcile()
        if (engine.current != null && engine.current?.entry != queue.current) {
            // A synchronous reconcile queued its handoff. Apply the request to that committed state.
            enqueue { if (engine.current?.entry == queue.current) dispatch(command) else conflict() }
            return
        }
        if (command is PlaybackCommand.SetSleepTimer) return setSleepTimer(command.minutes)
        if (failure != null) {
            failure = null
            show()
        }
        when (command) {
            PlaybackCommand.Toggle -> changePlaying(!engine.playWhenReady)
            PlaybackCommand.Next, PlaybackCommand.Previous -> {
                val id = policy.next(queue, command == PlaybackCommand.Previous) ?: return
                select(queue.copy(current = id), true)
            }
            is PlaybackCommand.Seek -> {
                if (queue.current != command.entry) return conflict()
                sync()
                position = command.positionMs.coerceIn(0, track?.durationMs?.takeIf { it > 0 } ?: Long.MAX_VALUE)
                engine.current?.let { engine.seek(position) }
                prepareNext()
                save(interruption = true)
                show()
            }
            else -> {
                val next = prepared ?: policy.edit(queue, command) ?: return conflict()
                if (command is PlaybackCommand.Start || command is PlaybackCommand.Select) {
                    select(next, true)
                } else if (next.current != queue.current || command == PlaybackCommand.Clear) {
                    val reachedEnd = command is PlaybackCommand.Remove && policy.next(queue) == null
                    select(next, engine.playWhenReady && !reachedEnd)
                } else {
                    if (policy.successor(queue) != policy.successor(next)) {
                        preparation?.cancel()
                        engine.plan(null, settings)
                        if (engine.current != null && engine.current?.entry != queue.current) {
                            enqueue { dispatch(command) }
                            return
                        }
                    }
                    sync()
                    if (!save(next)) return
                    if (command is PlaybackCommand.Remove) engine.removeTail(command.entry)
                    queue = next
                    prepareNext()
                    show()
                }
            }
        }
    }

    private fun conflict() {
        failure = PlaybackFailure.CONFLICT
        show()
    }

    fun setPlaying(play: Boolean) {
        if (play) enqueue { changePlaying(true) }
        else interrupt(transient = false)
    }

    // Focus, noisy-route and system pause callbacks arrive on the engine looper.
    // Silence both decks before waiting on any in-flight Room or provider call.
    private fun interrupt(transient: Boolean) {
        if (closed) return
        focusEpoch++
        transientLoss = transient
        // Multiple interruptions can overlap. A second loss sees an already paused deck.
        resumeOnGain = transient && (resumeOnGain || engine.playWhenReady)
        pendingPauses++
        val at = clock()
        engine.pause()
        enqueue {
            pendingPauses--
            sync(at, active = false)
            if (!transient) {
                applyGain(1f)
                releaseFocus()
            }
            show()
            save(interruption = true)
        }
    }

    private suspend fun changePlaying(play: Boolean) {
        if (play && (pendingPauses != 0 || transientLoss)) return
        resumeOnGain = false
        if (!play) {
            sync(active = false)
            engine.pause()
            applyGain(1f)
            releaseFocus()
            save(interruption = true)
        } else if (engine.current == null) {
            if (queue.current == null) {
                val first = queue.order.firstOrNull() ?: return
                select(queue.copy(current = first), true)
            } else select(queue, true, resume = true)
        } else {
            val active = engine.current ?: return
            val item = queue.currentTrack?.let { catalog.track(it) }
            if (resolve(active.entry, item)?.uri != active.uri) {
                select(queue, true, resume = true)
            } else if (pendingPauses == 0) {
                if (!acquireFocus()) return fail(PlaybackFailure.FOCUS)
                failure = null
                engine.play()
                prepareNext()
            }
        }
        show()
    }

    fun focusChanged(change: Int) {
        if (closed || engine.remote) return
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (!transientLoss) {
                    focusEpoch++
                    applyGain(0.2f)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> interrupt(transient = true)
            AudioManager.AUDIOFOCUS_GAIN -> {
                val epoch = focusEpoch
                enqueue {
                    if (epoch != focusEpoch || engine.remote) return@enqueue
                    transientLoss = false
                    applyGain(1f)
                    if (resumeOnGain) changePlaying(true)
                    show()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> interrupt(transient = false)
        }
    }

    override fun onChanged() {
        val at = clock()
        val playing = engine.playing
        val entry = engine.current?.entry
        enqueue {
            if (entry == queue.current && entry == engine.current?.entry) {
                val starting = event == null && playing
                sync(at, playing)
                if (starting) save()
                show()
            }
        }
    }

    override fun onHandoff(next: EngineTrack) {
        val at = clock()
        enqueue {
            if (engine.current?.entry != next.entry || policy.successor(queue) != next.entry) return@enqueue
            sync(at, false)
            if (!save(naturalEnd = true)) return@enqueue
            queue = queue.copy(current = next.entry)
            track = next.track
            event = null
            sync(at)
            if (save()) prepareNext()
            show()
        }
    }

    private fun forActiveGeneration(action: suspend () -> Unit) {
        val received = generation
        enqueue { if (received == generation) action() }
    }

    override fun onEnded() = forActiveGeneration {
        sync(active = false)
        if (!save(naturalEnd = true)) return@forActiveGeneration
        val next = if (sleepDeadlineMs == 0L) null else policy.successor(queue)
        if (next != null) {
            select(queue.copy(current = next), true)
        } else {
            engine.stop()
            sleepDeadlineMs = null
            applyGain(1f)
            releaseFocus()
            position = 0
            event = null
            save()
            show()
        }
    }

    override fun onFailure(reason: PlaybackFailure) = forActiveGeneration {
        sync(active = false)
        fail(reason)
        engine.stop()
        save(interruption = true)
    }

    fun close() {
        closed = true
        resumeTicks.close()
        preparation?.cancel()
        engine.listener = null
        engine.release()
        releaseFocus()
        inbox.close()
    }

    private companion object {
        const val FADE_OUT_MS = 10_000L
    }
}
