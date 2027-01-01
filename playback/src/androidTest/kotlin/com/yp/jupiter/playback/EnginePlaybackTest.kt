package com.yp.jupiter.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.PlaybackFailure
import com.yp.jupiter.core.QueueEntry
import com.yp.jupiter.core.QueuePolicy
import com.yp.jupiter.core.QueueState
import com.yp.jupiter.core.TransitionSettings
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class EnginePlaybackTest {
    private val files = EngineFixtures()
    @Test fun soundEffectsReachDecodedPcm() = runBlocking {
        val track = files.taggedFlac()
        val original = files.referencePcm(0)
        fun energy(data: ByteArray): Long {
            val pcm = java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            return (4800 until original.size step 2).sumOf { abs(pcm.getShort(it).toLong()) }
        }
        for (eq in listOf(false, true)) EngineRun.run {
            effects.value = com.yp.jupiter.core.SoundSettings(
                replayGain = com.yp.jupiter.core.ReplayGainMode.TRACK,
                equalizer = eq, bands = listOf(0, 6, 6, 0, 0),
            )
            engine.load(track, 0, play = true)
            await("tagged FLAC end") { ends == 1 }
            val pcm = decks.single().single().captured()
            assertEquals(original.size, pcm.size)
            val ratio = energy(pcm).toDouble() / energy(original)
            if (eq) assertTrue("EQ ratio $ratio", ratio > .6) else assertEquals(.5, ratio, .002)
        }
    }

    private val gapless = TransitionSettings(crossfade = false)
    private val fade = TransitionSettings(seconds = 1)

    @Test fun longTrackDefersSecondDecoderUntilLeadInAndStillFades() = runBlocking {
        val a = files.wav(files.tone(19_000, 440))
        val b = files.wav(files.tone(3_000, 660))
        EngineRun.run {
            engine.load(a, 0, play = true)
            engine.plan(b, fade)
            await("steady playback") { engine.positionMs >= 500 }
            assertEquals(1, decks.size)
            await("preloaded successor") { decks.size == 2 && decks[1].isNotEmpty() }
            assertTrue(decks[1].all { it.firstPlayNs == 0L })
            await("scheduled overlap", 20_000) { engine.overlapPlaying }
            assertEquals(b.entry, engine.current?.entry)
        }
    }

    @After fun cleanUp() = files.close()

    @Test fun stereoHandoffKeepsOutputFed() = runBlocking {
        // A warm Bluetooth route can request a much larger minimum AudioTrack buffer.
        val warm = files.wav(files.tone(4000, 440))
        val pcm = files.tone(5000, 440, rate = 44100, channels = 2)
        val first = files.wav(pcm, rate = 44100, channels = 2)
        val second = files.wav(pcm, rate = 44100, channels = 2)
        EngineRun.run {
            engine.load(warm, 0, play = true)
            await("warm output") { engine.positionMs > 500 }
            engine.load(first, 0, play = true)
            engine.plan(second, gapless)
            await("stereo join", 14000) { handoffs.size == 1 }
            engine.plan(first, gapless)
            await("next join", 14000) { handoffs.size == 2 }
            await("stereo end", 12000) { ends == 1 }
            val output = decks.flatten().last()
            assertArrayEquals(files.withStartupRamp(pcm + pcm + pcm, 2, 44100), output.captured())
            assertEquals(0, output.observedUnderruns)
        }
    }

    @Test fun spectrumFollowsDecodedToneAndDoesNotChangeOutput() = runBlocking {
        val bluetooth = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("requireBluetooth") == "true"
        val pcm = files.tone(if (bluetooth) 6500 else 2400, 440, channels = 2)
        val item = files.wav(pcm, channels = 2)
        EngineRun.run {
            engine.setGain(1f) // EngineOutput still mutes the physical track.
            engine.load(item, 0, play = true)
            await("active bands") { mixBands(engine.spectrumInputs()).any { it > .2f } }
            if (bluetooth) {
                val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
                await("Bluetooth route") { engine.spectrumInputs().firstOrNull()?.first?.bluetoothDevice() != null }
                val (key, name) = checkNotNull(engine.spectrumInputs().first().first.bluetoothDevice())
                val client = PlaybackClient(context)
                client.route.value = com.yp.jupiter.core.BluetoothSync(key, name, 0)
                client.previewBluetoothOffset(key, 137)
                assertEquals(137, client.spectrumRoute()?.offsetMs)
                assertEquals(0, client.readOffset(key))
                client.previewBluetoothOffset(key, null)
                assertEquals(0, client.spectrumRoute()?.offsetMs)
                client.setBluetoothOffset(key, 137)
                val fresh = PlaybackClient(context)
                assertEquals(137, fresh.readOffset(key))
                assertEquals(0, fresh.readOffset("other"))
                val samples = mutableListOf<Double>()
                repeat(32) {
                    delay(75)
                    decks.single().single().presentationLagMs()?.let { samples.add(it) }
                    mixBands(engine.spectrumInputs(), client.route.value)
                }
                if (samples.isNotEmpty()) {
                    android.util.Log.i("JupiterSyncTest", "Median head lead (ms): ${samples.sorted()[samples.size / 2]}")
                }
                await("delayed spectrum") { mixBands(engine.spectrumInputs(), client.route.value).any { it > .2f } }
                client.setBluetoothOffset(key, 0)
                assertEquals(0, fresh.readOffset(key))
            }
            engine.pause()
            assertTrue(engine.spectrumInputs().isEmpty())
            engine.play()
            await("resumed bands") { mixBands(engine.spectrumInputs()).any { it > .2f } }
            await("end") { ends == 1 }
            assertArrayEquals(files.withStartupRamp(pcm, channels = 2), decks.single().single().captured())
        }
    }

    @Test
    fun oneOutputAcceptsExactWavFramesIncludingAuthoredSilence() = runBlocking {
        val first = files.tone(800, 440, channels = 2)
        val second = files.tone(800, 440, channels = 2, offsetFrames = 38_400)
        // Leave the nonzero join intact. Insert an intentional 100 ms rest later in B.
        second.fill(0, 4 * 4_800, 4 * 9_600)
        val a = files.wav(first, channels = 2)
        val b = files.wav(second, channels = 2)
        EngineRun.run {
            engine.load(a, 0, play = true)
            engine.plan(b, gapless)
            await("WAV end") { ends == 1 }
            assertEquals(b.entry, handoffs.single().entry)
            assertTrue(handoffs.single().positionMs > 0)
            assertFalse(handoffs.single().overlap)
            val output = decks.single().single()
            assertFalse(output.config.isOffload)
            assertFalse(output.config.isTunneling)
            assertEquals(C.ENCODING_PCM_16BIT, output.config.encoding)
            assertEquals(48_000, output.config.sampleRate)
            assertArrayEquals(files.withStartupRamp(first + second, channels = 2), output.captured())
        }
    }

    @Test
    fun sustainedGaplessQueuePreservesEveryFrameAcrossSixtyJoins() = runBlocking {
        val tones = listOf(files.tone(1_000, 440), files.tone(1_000, 660))
        val sources = tones.map { files.wav(it) }
        val queue = List(61) { sources[it % 2].copy(entry = EntryId("join-$it")) }
        val expected = ByteArray(queue.size * tones.first().size)
        queue.indices.forEach { tones[it % 2].copyInto(expected, it * tones.first().size) }
        EngineRun.run {
            engine.load(queue.first(), 0, play = true)
            for (index in 1..queue.lastIndex) {
                engine.plan(queue[index], gapless)
                await("join $index") { handoffs.size == index }
            }
            await("queue end") { ends == 1 }
            assertEquals(queue.drop(1).map { it.entry }, handoffs.map { it.entry })
            assertTrue(handoffs.none { it.overlap })
            val output = decks.single().single()
            assertArrayEquals(files.withStartupRamp(expected), output.captured())
            assertEquals(0, output.observedUnderruns)
        }
    }

    @Test
    fun nativePlaylistDistinguishesRepeatAndDuplicateOccurrences() = runBlocking {
        val a = files.encoded(0, "wav")
        val duplicate = a.copy(entry = EntryId("another occurrence"))
        EngineRun.run {
            engine.load(a, 0, play = false)
            engine.plan(a, gapless)
            delay(100)
            assertFalse(engine.playing)
            assertEquals(0L, engine.positionMs)
            engine.play()
            await("single-item repeat") { handoffs.size == 1 }
            engine.plan(duplicate, gapless)
            await("duplicate end") { ends == 1 }
            assertEquals(listOf(a.entry, duplicate.entry), handoffs.map { it.entry })
            assertTrue(handoffs.all { !it.overlap && it.positionMs > 0 })
            val pcm = files.referencePcm(0)
            val output = decks.single().single()
            assertArrayEquals(files.withStartupRamp(pcm + pcm + pcm), output.captured())
            assertEquals(0, output.observedUnderruns)
        }
    }

    @Test
    fun realDecksOverlapOncePauseTogetherAndReceiveComplementaryCommands() = runBlocking {
        val a = files.wav(files.tone(2_500, 440))
        val intro = files.tone(2_500, 880)
        val b = files.wav(intro)
        EngineRun.run {
            engine.load(a, 0, play = true)
            engine.plan(b, fade)
            await("playing A") { engine.positionMs >= 200 }
            assertEquals(2, decks.size)
            assertTrue(decks[1].all { it.firstPlayNs == 0L })
            assertTrue(handoffs.isEmpty())
            await("both decks playing") { engine.overlapPlaying }
            val outgoing = decks[0].single()
            val incoming = decks[1].single()
            assertTrue(incoming.firstPlayNs > outgoing.firstPlayNs)
            assertTrue(handoffs.single().overlap)
            assertEquals(b.entry, engine.current?.entry)
            // Both real output wrappers now exist and always forward zero to AudioTrack.
            engine.setGain(1f)
            await("partial gains") {
                engine.positionMs >= 300 && (incoming.commands().lastOrNull() ?: 0f) in 0.1f..0.8f
            }
            engine.pause()
            delay(80)
            val frozen = engine.positionMs
            val beforeDuck = incoming.commands().last()
            delay(150)
            assertFalse(engine.overlapPlaying)
            assertEquals(frozen, engine.positionMs)
            assertEquals(beforeDuck, incoming.commands().last(), 0f)
            assertEquals(1f, outgoing.commands().last() + beforeDuck, 0.001f)
            engine.setGain(0.2f)
            await("both ducked") {
                abs(outgoing.commands().last() + incoming.commands().last() - 0.2f) < 0.001f
            }
            assertEquals(0.2f * beforeDuck, incoming.commands().last(), 0.001f)
            val inStart = incoming.commands().size
            val outStart = outgoing.commands().size
            engine.setGain(1f)
            engine.play()
            await("tail retirement") { engine.positionMs > 1_100 }
            assertFalse(engine.overlapPlaying)
            val rising = incoming.commands().drop(inStart)
            val falling = outgoing.commands().drop(outStart)
            assertTrue(rising.size > 3 && rising.zipWithNext().all { (x, y) -> x <= y })
            assertTrue(falling.size > 3 && falling.zipWithNext().all { (x, y) -> x >= y })
            assertEquals(1f, rising.last(), 0f)
            await("B ended") { ends == 1 }
            assertEquals(1, handoffs.size)
            assertNull(engine.lastFadeIssue)
            assertArrayEquals(files.withStartupRamp(intro), incoming.captured())
        }
    }

    @Test
    fun editedSuccessorSwitchesPathsAndSeekingCollapsesToNewCurrent() = runBlocking {
        val a = files.wav(files.tone(2_800, 400))
        val b = files.wav(files.tone(2_400, 600))
        val c = files.wav(files.tone(2_400, 800))
        val byEntry = listOf(a, b, c).associateBy { it.entry }
        val queue = QueueState(byEntry.values.map { QueueEntry(it.entry, it.track.id) })
        val policy = QueuePolicy()
        val moved = checkNotNull(policy.edit(queue, PlaybackCommand.Move(c.entry, 1, queue.revision)))
        EngineRun.run {
            engine.load(a, 0, play = true)
            engine.plan(byEntry.getValue(checkNotNull(policy.next(queue))), fade)
            await("B cued") { decks.size == 2 && engine.positionMs > 200 }
            engine.plan(b, gapless)
            engine.plan(byEntry.getValue(checkNotNull(policy.next(moved))), gapless)
            engine.seek(600)
            engine.plan(c, fade.copy(gapless = false))
            engine.plan(c, fade.copy(gapless = false))
            await("C promoted") { engine.overlapPlaying }
            assertEquals(c.entry, engine.current?.entry)
            assertEquals(listOf(c.entry), handoffs.map { it.entry })
            engine.seek(1_600)
            assertFalse(engine.overlapPlaying)
            assertTrue(engine.positionMs >= 1_600)
            await("C ended") { ends == 1 }
            assertEquals(1, handoffs.size)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun seekAfterFadeDeadlineUsesPlaylistAndStopCancelsCallbacks() = runBlocking {
        val a = files.wav(files.tone(3_000, 440))
        val b = files.wav(files.tone(2_500, 880))
        EngineRun.run {
            engine.load(a, 0, play = true)
            engine.plan(b, fade)
            await("A started") { engine.positionMs > 120 }
            engine.seek(2_400)
            await("late sequential handoff") { handoffs.isNotEmpty() }
            assertEquals(ExoEngine.FadeIssue.LATE_PLAN, engine.lastFadeIssue)
            assertFalse(handoffs.single().overlap)
            assertTrue(decks[1].all { it.firstPlayNs == 0L })
            engine.plan(a, fade)
            engine.stop()
            delay(200)
            assertNull(engine.current)
            assertFalse(engine.playing)
            assertEquals(0, ends)
            assertEquals(1, handoffs.size)
        }
    }

    @Test
    fun removingOutgoingEntryDiscardsOnlyItsTail() = runBlocking {
        val a = files.wav(files.tone(2_200, 330))
        val b = files.wav(files.tone(2_200, 550))
        EngineRun.run {
            engine.load(a, 0, play = true)
            engine.plan(b, fade)
            await("overlap") { engine.overlapPlaying }
            engine.removeTail(b.entry)
            assertTrue(engine.overlapPlaying)
            engine.removeTail(a.entry)
            assertFalse(engine.overlapPlaying)
            assertEquals(b.entry, engine.current?.entry)
            await("B still playing") { engine.positionMs > 300 && engine.playing }
            assertEquals(listOf(b.entry), handoffs.map { it.entry })
            assertEquals(0, ends)
        }
    }

    @Test
    fun emptySuccessorWithStalePositiveDurationCannotBlockCompletion() = runBlocking {
        val a = files.wav(files.tone(1_200, 330))
        val empty = files.wav(ByteArray(0))
        val stale = empty.copy(track = empty.track.copy(durationMs = 2_000))
        EngineRun.run {
            engine.load(a, 0, play = true)
            engine.plan(stale, fade)
            await("empty successor") { ends == 1 }
            assertFalse(engine.playWhenReady)
            assertFalse(engine.buffering)
            assertTrue(handoffs.isEmpty())
        }
    }

    @Test
    fun failedPreloadLeavesOutgoingPlayingAndMissingCurrentCanBeReplaced() = runBlocking {
        val bad = files.malformed()
        val missing = files.missing()
        val a = files.wav(files.tone(3_000, 330))
        EngineRun.run {
            engine.load(a, 0, play = true)
            engine.plan(bad, fade)
            await("failed preload") {
                engine.lastFadeIssue == ExoEngine.FadeIssue.PREPARATION_FAILED && engine.playing
            }
            assertEquals(a.entry, engine.current?.entry)
            assertTrue(failures.isEmpty())
            assertTrue(handoffs.isEmpty())
            engine.load(missing, 0, play = true)
            await("missing source") { failures.isNotEmpty() }
            assertEquals(PlaybackFailure.UNAVAILABLE, failures.single())
            assertFalse(engine.playing)
            failures.clear()
            engine.load(a, 600, play = false)
            assertFalse(engine.playWhenReady)
            engine.play()
            await("explicit retry") { engine.playing && engine.positionMs > 700 }
            assertEquals(a.entry, engine.current?.entry)
            assertTrue(handoffs.isEmpty())
        }
    }
}
