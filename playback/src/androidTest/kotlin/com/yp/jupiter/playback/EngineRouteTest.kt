package com.yp.jupiter.playback

import android.os.Build
import android.os.Bundle
import androidx.media3.common.MediaLibraryInfo
import androidx.media3.common.util.UnstableApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.TransitionSettings
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Default run compares muted per-deck PCM to the source and a single-file mix control.
 * Pass -e jupiterOutput trace to retain muted route diagnostics on the device.
 * For audible lab output, prepare an independent synchronized capture first, then
 * select this test with -e jupiterOutput calibrated -e jupiterFadeSeconds 0..12.
 * Zero selects a playlist join. Optional -e jupiterGapless false disables gapless.
 *
 * The control plays first, followed by a one-second break and the two actual items.
 * The test APK keeps the synthetic reference and route traces under files/EngineRoute-*.
 * No system volume changes, route changes, recording permissions or microphone access.
 * Timestamp samples may be missing or stale. Only an external capture can validate the mix.
 */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class EngineRouteTest {
    @Test
    fun controlAndSplitPairMutedByDefault() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val calibrating = args.getString("jupiterOutput") == "calibrated"
        val tracing = calibrating || args.getString("jupiterOutput") == "trace"
        val seconds = args.getString("jupiterFadeSeconds", "1").toInt()
        require(seconds in 0..12)
        val gapless = args.getString("jupiterGapless", "true").toBooleanStrict()
        val settings = TransitionSettings(gapless, seconds > 0, seconds.coerceAtLeast(1))
        val lengthMs = maxOf(2_000, 2_000 * seconds + 1_000)
        val inst = InstrumentationRegistry.getInstrumentation()
        val output = if (tracing) {
            File(inst.targetContext.filesDir, "EngineRoute-${System.currentTimeMillis()}").also { dir ->
                check(dir.mkdir())
                inst.addResults(Bundle().apply { putString("jupiter_route_dir", dir.name) })
            }
        } else null
        EngineFixtures().use { files ->
            // Listening checks need a steady tone. Preserve correlation marks for lab captures.
            val steady = args.getString("jupiterSteady") == "true"
            require(!steady || seconds == 0)
            val a = files.tone(lengthMs, 450)
            val b = files.tone(lengthMs, if (seconds == 0) 450 else 1_050)
            if (!steady) {
                marked(a, 180)
                marked(b, 260)
            }
            val reference = mix(a, b, 48_000 * seconds)
            output?.resolve("control-48000-mono-s16le.pcm")?.writeBytes(reference)
            val control = files.wav(reference)
            val first = files.wav(a)
            val second = files.wav(b)
            val timeout = control.track.durationMs + 10_000
            val report = output?.resolve("timing.csv")
            report?.writeText(
                "# ${Build.MANUFACTURER} ${Build.MODEL}, API ${Build.VERSION.SDK_INT}, Media3 ${MediaLibraryInfo.VERSION}\n" +
                    "# gapless=$gapless,fadeSeconds=$seconds,sourceFrames=${lengthMs * 48},master=${if (calibrating) 0.15 else 0}\n" +
                    "phase,deck,output,nanoTime,bytesWritten,gain,routeType,underruns,trackFrame,trackNanoTime\n"
            )
            if (steady) report?.appendText("# steady=true\n")
            for (split in listOf(false, true)) {
                val phase = if (split) "split" else "control"
                val trace = StringBuilder()
                try {
                    EngineRun.run(calibrating = calibrating) {
                        try {
                            engine.load(if (split) first else control, 0, play = true)
                            if (split) engine.plan(second, settings)
                            await(phase, timeout) { ends == 1 }
                            assertEquals(if (split) 1 else 0, handoffs.size)
                            if (split) assertEquals(seconds > 0, handoffs.single().overlap)
                            if (!calibrating) {
                                val expected = if (split && seconds > 0) listOf(a, b) else listOf(reference)
                                assertEquals(expected.size, decks.size)
                                expected.forEachIndexed { deck, pcm ->
                                    assertArrayEquals(files.withStartupRamp(pcm), decks[deck].single().captured())
                                }
                            }
                        } finally {
                            if (tracing) collectTrace(phase, trace)
                        }
                    }
                } finally {
                    report?.appendText(trace.toString())
                }
                if (!split && calibrating) delay(1_000)
            }
        }
    }

    private fun EngineRun.collectTrace(phase: String, trace: StringBuilder) {
        trace.appendLine("# $phase, handoff=${handoffs.singleOrNull()}, issue=${engine.lastFadeIssue}")
        decks.forEachIndexed { deck, sinks ->
            sinks.forEachIndexed { index, sink ->
                val config = sink.config
                trace.appendLine(
                    "# $phase,$deck,$index,rate=${config.sampleRate},mask=${config.channelMask}," +
                        "encoding=${config.encoding},offload=${config.isOffload},buffer=${config.bufferSize}," +
                        "playNs=${sink.firstPlayNs},written=${sink.bytesWritten}"
                )
                sink.routeSamples().lineSequence().filter { it.isNotEmpty() }.forEach {
                    trace.appendLine("$phase,$deck,$index,$it")
                }
            }
        }
    }

    // Smooth, asymmetric timing marks for correlation against the single-file control.
    private fun marked(pcm: ByteArray, distanceMs: Int): ByteArray {
        val data = ByteBuffer.wrap(pcm).order(LITTLE_ENDIAN).asShortBuffer()
        val radius = 48 * 20
        for (center in listOf(48 * distanceMs, data.capacity() - 48 * distanceMs)) {
            for (offset in -radius..radius) {
                val envelope = 1 - 0.4 * (1 + cos(PI * offset / radius))
                val index = center + offset
                data.put(index, (data[index] * envelope).roundToInt().toShort())
            }
        }
        return pcm
    }

    private fun mix(a: ByteArray, b: ByteArray, frames: Int): ByteArray {
        val start = a.size - 2 * frames
        val result = ByteArray(start + b.size)
        a.copyInto(result)
        b.copyInto(result, start)
        val left = ByteBuffer.wrap(a).order(LITTLE_ENDIAN)
        val right = ByteBuffer.wrap(b).order(LITTLE_ENDIAN)
        val output = ByteBuffer.wrap(result).order(LITTLE_ENDIAN)
        repeat(frames) { frame ->
            val x = frame.toDouble() / frames
            val sample = left.getShort(start + 2 * frame) * (1 - x) + right.getShort(2 * frame) * x
            output.putShort(start + 2 * frame, sample.roundToInt().toShort())
        }
        return result
    }
}
