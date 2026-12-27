package com.yp.jupiter.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

// Opt in with -e performance true. Use the real display clock and report timings, not a CI threshold.
@SdkSuppress(minSdkVersion = 31)
class LibraryPerformanceTest {
    @Test fun scrollRoundTrips() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("performance") == "true")
        val fixture = MobileFixture()
        val songs = (1L..8000L).map {
            Track(TrackId(it), "Song $it", "Artist", "Album", "Genre", "Music", 200000, it, 0)
        }
        val covers = List(8) { i ->
            val image = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
            image.eraseColor(0xff123456.toInt() + i * 0x150501)
            ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
        fixture.covers = songs.associate { it.id to covers[it.id.value.toInt() % covers.size] }
        val thread = HandlerThread("LibraryFrames").apply { start() }
        val measuring = AtomicBoolean()
        val frames = mutableListOf<Long>()
        var missed = 0
        var dropped = 0
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, skipped ->
            if (measuring.get()) {
                val duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
                if (duration > metrics.getMetric(FrameMetrics.DEADLINE)) missed++
                frames.add(duration)
                dropped += skipped
            }
        }
        val done = CountDownLatch(1)
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
                    activity.setContent {
                        val list = rememberLazyListState()
                        val distance = with(LocalDensity.current) { 3600.dp.toPx() }
                        JupiterTheme { LibraryTracks(fixture.model, songs, null, false, FolderTools(emptySet()) {}, list = list) }
                        LaunchedEffect(list) {
                            suspend fun roundTrip(ms: Int) {
                                val animation = tween<Float>(ms, easing = LinearEasing)
                                list.animateScrollBy(distance, animation)
                                list.animateScrollBy(-distance, animation)
                            }
                            delay(600)
                            roundTrip(1100)
                            delay(300)
                            fixture.artworkReads.set(0)
                            measuring.set(true)
                            repeat(3) { roundTrip(1600) }
                            measuring.set(false)
                            done.countDown()
                        }
                    }
                }
                assertTrue(done.await(40, TimeUnit.SECONDS))
                scenario.onActivity { it.window.removeOnFrameMetricsAvailableListener(listener) }
            }
        } finally {
            fixture.model.viewModelScope.cancel()
            thread.quitSafely()
            thread.join(3000)
        }
        assertTrue(frames.size > 100)
        frames.sort()
        fun ms(p: Int) = frames[frames.size * p / 100] / 1000000.0
        Log.i("JupiterPerf", "frames=${frames.size} missed=$missed dropped=$dropped " +
            "p50=${ms(50)} p95=${ms(95)} p99=${ms(99)} reads=${fixture.artworkReads.get()}")
    }
}
