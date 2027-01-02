package com.yp.jupiter.playback

import android.media.AudioManager
import com.yp.jupiter.core.*
import com.yp.jupiter.core.PlaybackCommand.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackCoordinatorTest {
    private class Engine : PlaybackEngine {
        override var listener: PlaybackEngine.Listener? = null
        override var current: EngineTrack? = null
        var next: EngineTrack? = null
        override var playing = false
        override var buffering = false
        override var playWhenReady = false
        override var positionMs = 0L
        var gainValue = 1f
        var loaded = 0
        var transition = TransitionSettings()
        override fun load(item: EngineTrack, positionMs: Long, play: Boolean) {
            loaded++
            current = item
            this.positionMs = positionMs
            if (play) play() else pause()
        }
        override fun play() {
            playWhenReady = true
            playing = true
            listener?.onChanged()
        }
        override fun pause() {
            playWhenReady = false
            playing = false
            listener?.onChanged()
        }
        override fun plan(next: EngineTrack?, settings: TransitionSettings) {
            this.next = next
            transition = settings
        }
        override fun seek(positionMs: Long) { this.positionMs = positionMs }
        override fun setGain(gain: Float) { gainValue = gain }
        override fun reconcile() = Unit
        override fun removeTail(entry: EntryId) = Unit
        override fun stop() {
            current = null
            next = null
            pause()
        }
        override fun release() = stop()
        fun advance() {
            val target = checkNotNull(next)
            current = target
            next = null
            positionMs = 23
            listener?.onHandoff(target)
        }
    }

    private class Store(var saved: Checkpoint = Checkpoint()) : PlaybackStore {
        val events = mutableMapOf<PlayId, ListeningEvent>()
        val finished = mutableSetOf<PlayId>()
        var onNextSave: (suspend () -> Unit)? = null
        override val statistics = flowOf(emptyList<TrackStats>())
        override val history = flowOf(emptyList<com.yp.jupiter.core.ListeningBucket>())
        override suspend fun restore() = saved
        override suspend fun save(checkpoint: Checkpoint): Boolean {
            check(checkpoint.sequence > saved.sequence)
            val action = onNextSave
            onNextSave = null
            action?.invoke()
            saved = checkpoint
            checkpoint.event?.let {
                events[it.id] = it
                if (checkpoint.naturalEnd) finished.add(it.id)
            }
            return true
        }
    }

    private class Fixture(val test: TestScope, val store: Store = Store()) : Catalog, SourceResolver, Preferences {
        val deck = Engine()
        val a = TrackId(1)
        val b = TrackId(2)
        val commands = Channel<PlaybackCommand>(Channel.UNLIMITED)
        var state = PlaybackState()
        var foreground = true
        var backgroundProgress = false
        var ticks = 0
        var focus = true
        override val settings = MutableStateFlow(UserSettings())
        override suspend fun saveSettings(settings: UserSettings) { this.settings.value = settings }
        override val tracks = MutableStateFlow(emptyList<Track>())
        override suspend fun track(id: TrackId) = Track(id, "t", "a", "", "", "", 20_000, 0, 0)
        override suspend fun artwork(id: TrackId, maxPixels: Int) = null
        var revoked: TrackId? = null
        override suspend fun localUri(id: TrackId): String {
            if (revoked == id) throw SecurityException()
            return "content://test/${id.value}"
        }
        val coordinator = PlaybackCoordinator(test.backgroundScope, deck, this, this, store,
            this, { focus }, {}, { test.currentTime }, StandardTestDispatcher(test.testScheduler), { foreground }, { backgroundProgress }
        ) { value, progress ->
            state = value
            if (progress) ticks++
        }
        init {
            coordinator.start(commands)
            test.runCurrent()
        }
        fun send(command: PlaybackCommand) {
            commands.trySend(command).getOrThrow()
            test.runCurrent()
        }
        fun waitFor(ms: Long) {
            test.advanceTimeBy(ms)
            test.runCurrent()
        }
    }

    @Test fun withoutProgressConsumersWaitsForCheckpointAndWakesForUi() = runTest {
        val f = Fixture(this)
        f.foreground = false
        f.send(Start(listOf(f.a)))
        f.waitFor(5_000)
        assertEquals(1, f.ticks)
        assertEquals(5_000L, f.store.saved.event?.listenedMs)
        f.foreground = true
        f.coordinator.refreshProgress()
        f.waitFor(250)
        assertEquals(3, f.ticks)
    }

    @Test fun progressSleepsWhileIdleAndPreservesBackgroundCheckpoints() = runTest {
        val f = Fixture(this)
        f.foreground = false
        f.backgroundProgress = true
        f.send(Start(listOf(f.a)))
        f.waitFor(5_000)
        assertEquals(5, f.ticks)
        assertEquals(5_000L, f.store.saved.event?.listenedMs)
        f.send(Toggle)
        f.waitFor(10_000)
        assertEquals(5, f.ticks)
        f.foreground = true
        f.send(Toggle)
        f.waitFor(1_000)
        assertEquals(9, f.ticks)
    }

    @Test fun restoreWhilePausedDropsThePreviousListeningEvent() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a)))
        f.waitFor(1000)
        f.send(Toggle)
        assertTrue(f.store.saved.event != null)
        f.coordinator.replaceHistory {
            f.store.saved = f.store.saved.copy(event = null)
            f.store.events.clear()
        }
        f.send(Seek(f.state.queue.current!!, 4000))
        assertTrue(f.store.events.isEmpty())
        assertEquals(4000L, f.store.saved.positionMs)
    }

    @Test fun repeatOneRearmsLocalHandoffsAndReloadsOnRemoteEnd() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b)))
        val initial = f.state.queue.current
        f.send(ToggleRepeat)
        f.send(ToggleRepeat)
        assertTrue(f.store.saved.queue.repeatOne)
        assertEquals(initial, f.deck.next?.entry)
        f.deck.advance()
        runCurrent()
        assertEquals(initial, f.state.queue.current)
        assertEquals(initial, f.deck.next?.entry)
        assertEquals(2, f.store.events.size)
        f.send(Next)
        assertEquals(f.b, f.state.track?.id)
        val loads = f.deck.loaded
        f.deck.positionMs = 20_000
        f.deck.listener!!.onEnded()
        runCurrent()
        assertEquals(loads + 1, f.deck.loaded)
        assertEquals(f.b, f.state.track?.id)
        assertEquals(0L, f.deck.positionMs)
        f.send(ToggleRepeat)
        assertNull(f.deck.next)
    }

    @Test fun backgroundTimerUsesCheckpointsUntilFadeAndKeepsDeadline() = runTest {
        val f = Fixture(this)
        f.foreground = false
        f.send(Start(listOf(f.a)))
        f.waitFor(750)
        f.send(SetSleepTimer(1))
        val start = f.ticks
        f.waitFor(50_000)
        assertTrue(f.ticks - start <= 11)
        f.waitFor(5_000)
        assertEquals(.5f, f.deck.gainValue, .001f)
        f.waitFor(5_000)
        assertFalse(f.state.playWhenReady)
        assertNull(f.state.sleepDeadlineMs)
    }

    @Test fun sleepDeadlineUsesElapsedTimePreservesDuckingAndSavesPausedPosition() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b)))
        f.send(SetSleepTimer(1))
        assertEquals(60_000L, f.state.sleepDeadlineMs)
        f.waitFor(55_000)
        assertEquals(.5f, f.deck.gainValue, .001f)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertEquals(.1f, f.deck.gainValue, .001f)
        f.deck.positionMs = 9_000
        f.waitFor(5_000)
        assertFalse(f.state.playWhenReady)
        assertNull(f.state.sleepDeadlineMs)
        assertEquals(9_000L, f.store.saved.positionMs)
        assertEquals(1f, f.deck.gainValue, .001f)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_GAIN)
        runCurrent()
        assertFalse(f.deck.playing)
    }

    @Test fun cancellingSleepRestoresGainAndClearingQueueDisarmsTimer() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a)))
        f.send(SetSleepTimer(1))
        f.waitFor(59_000)
        f.send(SetSleepTimer(null))
        assertEquals(1f, f.deck.gainValue, .001f)
        f.waitFor(2_000)
        assertTrue(f.deck.playing)
        f.send(SetSleepTimer(5))
        f.send(Clear)
        assertNull(f.state.sleepDeadlineMs)
    }

    @Test fun endOfTrackSleepDisarmsPrefetchAndOverridesRepeat() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b)))
        f.send(ToggleRepeat)
        f.send(SetSleepTimer(0))
        assertNull(f.deck.next)
        f.send(SetSleepTimer(null))
        assertEquals(f.b, f.deck.next?.track?.id)
        f.send(SetSleepTimer(0))
        f.send(ToggleRepeat)
        assertNull(f.deck.next)
        f.deck.listener!!.onEnded()
        runCurrent()
        assertFalse(f.state.playWhenReady)
        assertNull(f.state.sleepDeadlineMs)
        assertEquals(f.a, f.store.saved.queue.currentTrack)
        assertEquals(0L, f.store.saved.positionMs)
        assertEquals(1, f.deck.loaded)
    }

    @Test fun bulkAppendSavesOnceAndPlansNextWithoutRestarting() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a)))
        val before = f.store.saved
        f.deck.positionMs = 3400
        f.send(AppendAll(List(8000) { f.b }))
        f.send(AppendAll(emptyList()))
        assertEquals(before.sequence + 1, f.store.saved.sequence)
        assertEquals(before.queue.current, f.state.queue.current)
        assertEquals(8001, f.store.saved.queue.order.size)
        assertEquals(f.state.queue.order[1], f.deck.next?.entry)
        assertEquals(1, f.deck.loaded)
        assertEquals(3400L, f.deck.positionMs)
        assertTrue(f.deck.playing)
    }

    @Test fun undoReplansNextWithoutRestartingCurrentPlayback() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b, f.a)))
        val initial = f.state.queue
        val entry = initial.entries[1]
        f.send(Remove(entry.id, initial.revision))
        f.deck.positionMs = 3400
        f.send(RestoreRemoved(entry, 1, f.state.queue.revision))
        assertEquals(initial.order, f.store.saved.queue.order)
        assertEquals(entry.id, f.deck.next?.entry)
        assertEquals(1, f.deck.loaded)
        assertEquals(3400L, f.deck.positionMs)
        assertTrue(f.deck.playing)
    }

    @Test fun undoLastRemovalRestoresPaused() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a)))
        val entry = f.state.queue.entries.single()
        f.send(Remove(entry.id, f.state.queue.revision))
        assertNull(f.state.queue.current)
        f.send(RestoreRemoved(entry, 0, f.state.queue.revision))
        assertEquals(entry.id, f.store.saved.queue.current)
        assertFalse(f.state.playing)
        assertFalse(f.deck.playWhenReady)
    }

    @Test fun savesEveryFiveSecondsAndRestoresWithoutStartingTheEngine() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b)))
        f.send(ToggleRepeat)
        f.send(ToggleShuffle)
        f.deck.positionMs = 5_000
        f.waitFor(5_000)
        assertEquals(5000, f.store.saved.positionMs)
        assertEquals(5000, f.store.saved.event!!.listenedMs)
        f.coordinator.close()
        val restored = Fixture(this, f.store)
        assertEquals(0, restored.deck.loaded)
        assertFalse(restored.state.playing)
        assertEquals(f.state.queue, restored.state.queue)
        restored.send(Toggle)
        assertEquals(5000, restored.deck.positionMs)
        assertEquals(1, f.store.events.size)
    }

    @Test fun bufferingDoesNotQualifyAndDuplicateStartsGetSeparateListeningTime() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.a)))
        f.waitFor(4_000)
        f.deck.playing = false
        f.deck.buffering = true
        f.deck.listener!!.onChanged()
        f.waitFor(30_000)
        f.deck.buffering = false
        f.deck.play()
        f.waitFor(6_000)
        f.deck.advance()
        runCurrent()
        f.waitFor(1_500)
        f.send(Toggle)
        val events = f.store.events.values.sortedByDescending { it.listenedMs }
        assertEquals(listOf(10_000L, 1_500L), events.map { it.listenedMs })
        assertEquals(listOf(true, false), events.map { it.qualified })
    }

    @Test fun seekAndPauseDoNotCountTowardQualification() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a)))
        f.waitFor(4500)
        f.send(Seek(f.state.queue.current!!, 18_000))
        assertTrue(f.store.saved.interruption)
        f.send(Toggle)
        assertTrue(f.store.saved.interruption)
        f.waitFor(60000)
        assertFalse(f.store.saved.event!!.qualified)
        assertEquals(4500, f.store.saved.event!!.listenedMs)
        f.send(Toggle)
        f.waitFor(5500)
        f.send(Toggle)
        assertEquals(10000, f.store.saved.event!!.listenedMs)
        assertTrue(f.store.saved.event!!.qualified)
        assertEquals(1, f.store.events.size)
    }

    @Test fun naturalEndsDistinguishHandoffsFromManualSkips() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b, f.a)))
        f.send(Next)
        assertTrue(f.store.finished.isEmpty())
        val handoff = f.store.saved.event!!.id
        f.deck.advance()
        runCurrent()
        assertEquals(setOf(handoff), f.store.finished)
        val last = f.store.saved.event!!.id
        f.deck.listener!!.onEnded()
        runCurrent()
        assertEquals(setOf(handoff, last), f.store.finished)
    }

    @Test fun handoffSwitchesTheOccurrenceOnceAndRejectsStaleSeek() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.a, f.b)))
        val first = f.state.queue.current!!
        f.waitFor(2600)
        f.deck.advance()
        runCurrent()
        assertNotEquals(first, f.state.queue.current)
        assertEquals(f.b, f.deck.next?.track?.id)
        f.send(Seek(first, 13000))
        assertEquals(PlaybackFailure.CONFLICT, f.state.failure)
        assertEquals(23L, f.deck.positionMs)
        f.waitFor(500)
        f.send(Clear)
        assertNull(f.store.saved.queue.current)
        assertEquals(3100L, f.store.events.values.sumOf { it.listenedMs })
        assertEquals(2, f.store.events.size)
    }

    @Test fun focusLossAndUserPauseOverridePendingResume() = runTest {
        val f = Fixture(this)
        f.focus = false
        f.send(Start(listOf(f.a)))
        assertEquals(PlaybackFailure.FOCUS, f.state.failure)
        assertTrue(f.store.events.isEmpty())
        f.focus = true
        f.send(Toggle)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        runCurrent()
        assertFalse(f.deck.playing)
        f.coordinator.setPlaying(false)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_GAIN)
        runCurrent()
        assertFalse(f.deck.playing)
    }

    @Test fun queueEditsOnlyReplanTheAffectedPair() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b)))
        val original = f.deck.next
        f.send(Enqueue(f.a, false))
        assertEquals(original, f.deck.next)
        f.send(Enqueue(f.a, true))
        assertNotEquals(original, f.deck.next)
        f.send(Remove(f.deck.next!!.entry, f.state.queue.revision))
        assertEquals(original, f.deck.next)
        assertEquals(1, f.deck.loaded)
    }

    @Test fun removedSuccessorCannotTakeOverWhileRoomIsSaving() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b, f.a)))
        val current = f.state.queue.current
        val removed = f.deck.next!!.entry
        f.store.onNextSave = {
            kotlinx.coroutines.yield()
            if (f.deck.next != null) f.deck.advance()
        }
        f.send(Remove(removed, f.state.queue.revision))
        assertEquals(current, f.deck.current?.entry)
        assertEquals(current, f.store.saved.queue.current)
        assertEquals(f.state.queue.order.last(), f.deck.next?.entry)
        f.send(Toggle)
        assertFalse(f.state.playing)
        assertNull(f.state.failure)
        f.send(Clear)
        assertTrue(f.state.queue.order.isEmpty())
    }

    @Test fun failedSelectionKeepsTheRequestedOccurrenceForRetryOrSkip() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a)))
        f.waitFor(800)
        f.revoked = f.b
        f.send(Start(listOf(f.b, f.a)))
        val failed = f.state.queue.current!!
        assertEquals(f.b, f.state.track?.id)
        assertEquals(f.b, f.store.saved.queue.currentTrack)
        assertEquals(PlaybackFailure.UNAVAILABLE, f.state.failure)
        assertFalse(f.deck.playing)
        assertNull(f.store.saved.event)
        assertEquals(800, f.store.events.values.single().listenedMs)
        f.send(Select(failed))
        assertEquals(PlaybackFailure.UNAVAILABLE, f.state.failure)
        f.send(Next)
        assertEquals(f.a, f.deck.current?.track?.id)
        f.revoked = null
        f.send(Select(failed))
        assertEquals(failed, f.deck.current?.entry)
        assertNull(f.state.failure)
        assertTrue(f.state.playing)
    }

    @Test fun focusLossSilencesImmediatelyAndPreventsPendingSelectionFromStarting() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b)))
        f.store.onNextSave = {
            f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS)
            assertFalse(f.deck.playing)
            kotlinx.coroutines.yield()
        }
        f.send(ToggleRepeat)
        assertFalse(f.state.playing)
        f.send(Toggle)
        f.store.onNextSave = { f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS) }
        f.send(Next)
        assertEquals(f.b, f.state.track?.id)
        assertFalse(f.state.playWhenReady)
        assertEquals(1, f.store.events.size)
    }

    @Test fun clearImmediatelySilencesEvenWhileACheckpointIsBlocked() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b)))
        val resume = kotlinx.coroutines.CompletableDeferred<Unit>()
        f.store.onNextSave = { resume.await() }
        f.send(ToggleRepeat)
        f.waitFor(300)
        f.send(Clear)
        assertFalse(f.deck.playing)
        f.waitFor(12_000)
        resume.complete(Unit)
        runCurrent()
        assertTrue(f.store.saved.queue.order.isEmpty())
        assertEquals(300, f.store.events.values.single().listenedMs)
        assertFalse(f.store.events.values.single().qualified)
    }

    @Test fun removedGrantDisarmsPreloadAndPreventsBufferedResume() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b)))
        f.revoked = f.b
        f.tracks.value = listOf(f.track(f.a))
        runCurrent()
        assertNull(f.deck.next)
        f.send(Toggle)
        f.revoked = f.a
        f.send(Toggle)
        assertFalse(f.state.playing)
        assertEquals(PlaybackFailure.UNAVAILABLE, f.state.failure)
        assertNull(f.deck.current)
    }

    @Test fun removingLastCurrentKeepsPriorQueueAccessibleAndPaused() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b), 1))
        f.send(Remove(f.state.queue.current!!, f.state.queue.revision))
        assertEquals(f.a, f.state.track?.id)
        assertEquals(f.a, f.store.saved.queue.currentTrack)
        assertFalse(f.state.playWhenReady)
    }

    @Test fun failedOutgoingWriteDetachesNewDeckAndStillAcceptsClear() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a, f.b)))
        f.store.onNextSave = { throw java.io.IOException("write") }
        f.deck.advance()
        runCurrent()
        assertEquals(PlaybackFailure.STORAGE, f.state.failure)
        assertNull(f.deck.current)
        f.send(Clear)
        assertTrue(f.store.saved.queue.order.isEmpty())
    }

    @Test fun repeatedCallLossAndPlayDuringCallWaitForActualGain() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a)))
        f.deck.positionMs = 2300
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        runCurrent()
        f.coordinator.setPlaying(true)
        runCurrent()
        assertFalse(f.deck.playWhenReady)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_GAIN)
        runCurrent()
        assertTrue(f.deck.playing)
        assertEquals(2300L, f.deck.positionMs)
        assertEquals(1f, f.deck.gainValue)
    }

    @Test fun newInterruptionSupersedesQueuedGain() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a)))
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_GAIN)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        runCurrent()
        assertFalse(f.deck.playWhenReady)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_GAIN)
        runCurrent()
        assertTrue(f.deck.playing)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_GAIN)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        runCurrent()
        assertEquals(.2f, f.deck.gainValue)
        assertTrue(f.deck.playing)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_GAIN)
        runCurrent()
        assertEquals(1f, f.deck.gainValue)
    }

    @Test fun routeLossCancelsTransientResumeAndPreservesPosition() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a)))
        f.waitFor(2_000)
        f.deck.positionMs = 2_000
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        f.waitFor(1_000)
        // AudioFocus maps ACTION_AUDIO_BECOMING_NOISY to permanent loss.
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_GAIN)
        f.waitFor(10_000)
        assertFalse(f.deck.playWhenReady)
        assertEquals(2_000L, f.store.saved.positionMs)
        assertEquals(2_000L, f.store.saved.event!!.listenedMs)
    }

    @Test fun permanentLossWhileDuckedDoesNotLeakGainIntoNextPlay() = runTest {
        val f = Fixture(this)
        f.send(Start(listOf(f.a)))
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        runCurrent()
        assertEquals(0.2f, f.deck.gainValue)
        f.coordinator.focusChanged(AudioManager.AUDIOFOCUS_LOSS)
        runCurrent()
        f.send(Toggle)
        assertEquals(1f, f.deck.gainValue)
        assertTrue(f.deck.playing)
    }
}
