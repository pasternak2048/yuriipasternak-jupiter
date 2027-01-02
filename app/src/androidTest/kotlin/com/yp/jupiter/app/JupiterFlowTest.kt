package com.yp.jupiter.app

import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.graphics.asAndroidBitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.DocumentsContract
import android.view.WindowManager
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.Lifecycle
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.ScanState
import com.yp.jupiter.ui.R as UiR
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.TimeUnit

class JupiterFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun offlineManifestAndNoPlaybackOnLaunch() {
        val context = compose.activity
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val permissions = info.requestedPermissions.orEmpty().toSet()
        assertFalse("android.permission.INTERNET" in permissions)
        assertFalse("android.permission.ACCESS_NETWORK_STATE" in permissions)
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        assertFalse(context.playback.state.value.playing)
    }

    @Test fun restoreThroughPausedService() {
        val app = compose.activity
        assumeTrue(app.packageName.endsWith(".instrumented"))
        val token = SessionToken(app, ComponentName(app, "com.yp.jupiter.playback.JupiterService"))
        val controller = compose.runOnUiThread { MediaController.Builder(app, token).buildAsync() }
            .get(10, TimeUnit.SECONDS)
        try {
            runBlocking {
                withTimeout(15000) {
                    val original = app.preferences.settings.first()
                    val stream = java.io.ByteArrayOutputStream()
                    val extras = com.yp.jupiter.core.BackupExtras(app.playback.sound.value, "", false, emptySet(), emptyMap())
                    app.backup.export(stream, extras)
                    val plan = app.backup.preview(stream.toByteArray().inputStream())
                    app.preferences.saveSettings(original.copy(lightTheme = !original.lightTheme))
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        app.playback.replaceHistory { app.backup.restore(plan) }
                    }
                    assertEquals(original, app.preferences.settings.first())
                    assertFalse(app.playback.state.value.playing)
                }
            }
        } finally {
            compose.runOnUiThread { controller.release() }
        }
    }

    @Test fun aboutDisplaysInstalledVersion() {
        val app = compose.activity
        assumeTrue(app.packageName.endsWith(".instrumented"))
        val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName
        compose.onNodeWithContentDescription(app.getString(com.yp.jupiter.ui.R.string.settings)).performClick()
        compose.onNodeWithText(app.getString(com.yp.jupiter.ui.R.string.about)).performScrollTo().performClick()
        val edition = app.getString(com.yp.jupiter.ui.R.string.about_edition)
        val versionLabel = app.getString(com.yp.jupiter.ui.R.string.about_version, version)
        compose.onNodeWithText("$edition · $versionLabel")
            .performScrollTo().assertIsDisplayed()
        if (InstrumentationRegistry.getArguments().getString("screenshots") == "true") {
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            java.io.File(app.filesDir, "about.png").outputStream().use {
                check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        }
    }

    @Test fun switchLanguageInSettings() {
        org.junit.Assume.assumeTrue(compose.activity.packageName.endsWith(".instrumented"))
        compose.onNodeWithContentDescription(compose.activity.getString(com.yp.jupiter.ui.R.string.settings)).performClick()
        compose.onNodeWithText(compose.activity.getString(com.yp.jupiter.ui.R.string.language)).performScrollTo().performClick()
        fun choose(option: String, title: String) {
            compose.onNodeWithText(option).performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        }
        choose("English", "Language")
        choose("Українська", "Мова")
        choose("Системна", run {
            if (android.content.res.Resources.getSystem().configuration.locales[0].language == "uk") "Мова" else "Language"
        })
    }

    private fun tap(label: String) {
        compose.waitUntil(12_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(label).performClick()
    }

    private fun grantFixture(app: MainActivity, large: Boolean) {
        val fixtureTree = DocumentsContract.buildTreeDocumentUri("com.yp.jupiter.tests.audio", "root")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val grant = CompletableDeferred<Unit>()
        app.sendOrderedBroadcast(
            Intent().setComponent(ComponentName(instrumentation.context.packageName, FixtureProvider.Grant::class.java.name))
                .putExtra("large", large),
            null, object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) { grant.complete(Unit) }
            }, null, 0, null, null,
        )
        runBlocking {
            withTimeout(10_000) {
                grant.await()
                assertTrue("Test folder grant failed", app.indexer.addFolder(fixtureTree.toString()))
                assertTrue(app.indexer.folders.first().single().available)
                assertEquals(ScanState.Idle, app.indexer.state.value)
            }
        }
    }

    @Test fun largeWidgetKeepsControlsAtMinimumHeight() {
        compose.runOnUiThread {
            val app = compose.activity
            val config = android.content.res.Configuration(app.resources.configuration).apply { fontScale = 1.5f }
            val context = app.createConfigurationContext(config)
            val root = android.view.LayoutInflater.from(context).inflate(R.layout.widget_large, null)
            val density = context.resources.displayMetrics.density
            fun exact(dp: Int) = android.view.View.MeasureSpec.makeMeasureSpec(
                (dp * density).toInt(), android.view.View.MeasureSpec.EXACTLY)
            for (view in listOf(R.id.widget_controls, R.id.widget_timeline, R.id.widget_progress, R.id.widget_favorite)) {
                root.findViewById<android.view.View>(view).visibility = android.view.View.VISIBLE
            }
            root.findViewById<android.widget.TextView>(R.id.widget_artist).text = "A long artist name"
            root.findViewById<android.widget.TextView>(R.id.widget_elapsed).text = "1:00:00"
            root.measure(exact(280), exact(128))
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
            val button = root.findViewById<android.view.View>(R.id.widget_toggle)
            val bounds = android.graphics.Rect()
            button.getDrawingRect(bounds)
            (root as android.view.ViewGroup).offsetDescendantRectToMyCoords(button, bounds)
            assertTrue("Playback controls clipped: $bounds in ${root.height}",
                bounds.bottom <= root.height && bounds.height() >= (48 * density).toInt())
        }
    }

    @Test fun audioQualityAndWidgetControls() {
        val app = compose.activity
        assumeTrue(app.packageName == "com.yp.jupiter.instrumented")
        InstrumentationRegistry.getArguments().getString("expectedOrientation")?.let {
            assertEquals(it.toInt(), app.resources.configuration.orientation)
        }
        grantFixture(app, false)
        val songs = runBlocking {
            app.indexer.scan()
            withTimeout(15_000) { app.indexer.state.first { it !is ScanState.Running } }
            app.catalog.tracks.first().filter { it.available }.sortedBy { it.title }
        }
        assertEquals(listOf("Alpha", "Beta"), songs.map { it.title })
        val quality = runBlocking { app.catalog.audioQuality(songs.first().id) }
        assertEquals("PCM", quality?.format)
        assertEquals(8000, quality?.sampleRate)
        assertEquals(1, quality?.channels)
        compose.waitUntil(5000) { compose.onAllNodesWithText(app.getString(UiR.string.recently_added)).fetchSemanticsNodes().isNotEmpty() }
        tap(app.getString(UiR.string.tab_library))
        tap(app.getString(UiR.string.tracks))
        compose.onNodeWithContentDescription(app.getString(UiR.string.track_actions, "Alpha")).performClick()
        compose.onNodeWithText(app.getString(UiR.string.track_info)).performScrollTo().performClick()
        val rate = app.getString(UiR.string.audio_hz, 8000)
        compose.waitUntil(5000) { compose.onAllNodesWithText(rate).fetchSemanticsNodes().isNotEmpty() }
        val export = InstrumentationRegistry.getArguments().getString("screenshots") == "true"
        fun save(name: String, bitmap: android.graphics.Bitmap) {
            java.io.File(app.filesDir, "$name.png").outputStream().use {
                check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        if (export) save("track-info", compose.onNode(isDialog()).captureToImage().asAndroidBitmap())
        listOf("PCM", rate, app.getString(UiR.string.audio_mono)).forEach {
            compose.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        tap(app.getString(UiR.string.close))
        val manager = android.appwidget.AppWidgetManager.getInstance(app)
        val widgets = (app.application as JupiterApplication).widgets.get()
        val cover = if (export) runBlocking { app.catalog.artwork(songs.first().id, 192) }
            ?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) } else null
        fun show(size: WidgetSize): android.appwidget.AppWidgetHostView = compose.runOnUiThread {
            val type = when (size) {
                WidgetSize.Compact -> CompactWidget::class.java
                WidgetSize.Wide -> WideWidget::class.java
                WidgetSize.Large -> LargeWidget::class.java
            }
            val wide = size != WidgetSize.Compact
            val width = if (wide) 388 else 230
            val height = if (size == WidgetSize.Large) 180 else 88
            val info = manager.installedProviders.first { it.provider == ComponentName(app, type) }
            val host = android.appwidget.AppWidgetHostView(app)
            host.setAppWidget(123, info)
            val state = app.playback.state.value
            val track = if (export) state.track?.copy(title = "Afterglow", artist = "Vela North") else state.track
            val views = widgets.views(track, cover, state.playWhenReady, size, false, 6000L, width)
            val dp = app.resources.displayMetrics.density
            fun exact(size: Int) = android.view.View.MeasureSpec.makeMeasureSpec((size * dp).toInt(), android.view.View.MeasureSpec.EXACTLY)
            host.measure(exact(width), exact(height))
            host.layout(0, 0, host.measuredWidth, host.measuredHeight)
            host.updateAppWidget(views)
            host.measure(exact(width), exact(height))
            host.layout(0, 0, host.measuredWidth, host.measuredHeight)
            assertEquals(track?.title ?: "Jupiter", host.findViewById<android.widget.TextView>(R.id.widget_title).text.toString())
            assertEquals(wide, host.findViewById<android.view.View>(R.id.widget_next) != null)
            if (wide) {
                val progress = host.findViewById<android.widget.ProgressBar>(R.id.widget_progress)
                assertTrue(progress.progress in 1..999)
                assertEquals(android.view.View.VISIBLE, host.findViewById<android.view.View>(R.id.widget_favorite).visibility)
            }
            if (size == WidgetSize.Large) assertEquals("0:06", host.findViewById<android.widget.TextView>(R.id.widget_elapsed).text.toString())
            if (export && state.playing && state.track == songs.first()) {
                val bitmap = android.graphics.Bitmap.createBitmap(host.width, host.height, android.graphics.Bitmap.Config.ARGB_8888)
                host.draw(android.graphics.Canvas(bitmap))
                save("widget-" + size.name.lowercase(), bitmap)
            }
            host
        }
        fun click(size: WidgetSize, id: Int) {
            val host = show(size)
            compose.runOnUiThread { assertTrue(host.findViewById<android.view.View>(id).performClick()) }
        }
        fun waitFor(title: String, playing: Boolean) {
            compose.waitUntil(8000) { app.playback.state.value.let { it.track?.title == title && it.playing == playing } }
        }
        compose.runOnUiThread { app.playback.send(PlaybackCommand.Start(songs.map { it.id })) }
        try {
            waitFor("Alpha", true)
            click(WidgetSize.Compact, R.id.widget_toggle)
            waitFor("Alpha", false)
            click(WidgetSize.Compact, R.id.widget_toggle)
            waitFor("Alpha", true)
            click(WidgetSize.Large, R.id.widget_favorite)
            runBlocking { withTimeout(5000) { app.collections.favorites.first { songs.first().id in it } } }
            click(WidgetSize.Wide, R.id.widget_favorite)
            runBlocking { withTimeout(5000) { app.collections.favorites.first { songs.first().id !in it } } }
            click(WidgetSize.Wide, R.id.widget_next)
            waitFor("Beta", true)
            click(WidgetSize.Large, R.id.widget_previous)
            waitFor("Alpha", true)
        } finally {
            compose.runOnUiThread { app.playback.send(PlaybackCommand.Clear) }
        }
    }

    @Test fun silentPlaybackFocusAndRoute() {
        val app = compose.activity
        assumeTrue(app.packageName == "com.yp.jupiter.instrumented")
        val ins = InstrumentationRegistry.getInstrumentation()
        val bluetooth = InstrumentationRegistry.getArguments().getString("testHeadset")
        val manager = app.getSystemService(AudioManager::class.java)
        val client = app.playback
        val state = client.state
        fun send(command: PlaybackCommand) = ins.runOnMainSync { client.send(command) }
        compose.runOnUiThread { app.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        if (runBlocking { app.indexer.folders.first().isEmpty() }) grantFixture(app, false)
        runBlocking {
            app.indexer.scan()
            withTimeout(15000) { app.indexer.state.first { it is ScanState.Complete } }
            val silent = app.catalog.tracks.first().single { it.title == "Alpha" && it.fileName == "Alpha.wav" }
            suspend fun playing() = withTimeout(8000) { state.first { it.playing && it.positionMs > 100 } }
            suspend fun paused() = withTimeout(5000) { state.first { !it.playing && !it.playWhenReady } }
            suspend fun headset() {
                if (bluetooth != null) withTimeout(10000) {
                    client.bluetoothSync.first { it?.name?.contains(bluetooth, true) == true }
                }
            }
            suspend fun compete(gain: Int, usage: Int, during: suspend () -> Unit) {
                val request = AudioFocusRequest.Builder(gain).setAudioAttributes(
                    AudioAttributes.Builder().setUsage(usage).build()
                ).setOnAudioFocusChangeListener {}.build()
                try {
                    assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, manager.requestAudioFocus(request))
                    during()
                } finally {
                    manager.abandonAudioFocusRequest(request)
                }
            }
            try {
                send(PlaybackCommand.Start(listOf(silent.id)))
                playing()
                if (!state.value.queue.repeat) send(PlaybackCommand.ToggleRepeat)
                headset()
                compete(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, AudioAttributes.USAGE_NOTIFICATION) {
                    val start = state.value.positionMs
                    delay(1000)
                    assertTrue(state.value.playing && state.value.positionMs > start)
                }
                compete(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT, AudioAttributes.USAGE_VOICE_COMMUNICATION) {
                    paused()
                    delay(600)
                    val at = state.value.positionMs
                    delay(600)
                    assertEquals(at, state.value.positionMs)
                }
                playing()
                compete(AudioManager.AUDIOFOCUS_GAIN, AudioAttributes.USAGE_MEDIA) { paused() }
                delay(800)
                assertFalse(state.value.playWhenReady)
                send(PlaybackCommand.Toggle)
                playing()
                if (bluetooth != null) {
                    headset()
                    android.util.Log.i("JupiterFocus", "Disconnect headset")
                    withTimeout(120000) { state.first { !it.playWhenReady && !it.playing } }
                    delay(600)
                    val at = state.value.positionMs
                    // The noisy broadcast can precede actual device removal by several seconds.
                    fun connected() = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                        it.productName.toString().contains(bluetooth, true)
                    }
                    withTimeout(30000) { while (connected()) delay(300) }
                    android.util.Log.i("JupiterFocus", "Paused. Reconnect headset")
                    withTimeout(120000) { while (!connected()) delay(300) }
                    delay(3000)
                    assertFalse(state.value.playWhenReady)
                    assertEquals(at, state.value.positionMs)
                    android.util.Log.i("JupiterFocus", "Paused after reconnect. Press headset play")
                    withTimeout(90000) { state.first { it.playing } }
                    headset()
                }
            } finally {
                send(PlaybackCommand.Clear)
                withTimeout(5000) { state.first { it.track == null } }
            }
        }
    }

    @Test fun manualFolderScanToRoomToPlayerAndPausedCheckpoint() {
        val app = compose.activity
        assumeTrue(app.packageName == "com.yp.jupiter.instrumented")
        val stage = InstrumentationRegistry.getArguments().getString("jupiterRestart")
        val large = InstrumentationRegistry.getArguments().getString("jupiterLibrary") == "8001"
        val count = if (large) 8001 else 2
        if (large) compose.runOnUiThread {
            // Keep only the instrumentation window awake during the long metadata scan.
            app.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        if (stage == "restore") {
            val saved = runBlocking { app.store.restore() }
            assertTrue(saved.queue.shuffle && saved.queue.repeat)
            assertEquals(count, saved.queue.order.size)
            assertTrue(saved.positionMs >= 500)
            compose.waitUntil(8_000) { app.playback.state.value.track?.title == "Beta" }
            val restored = app.playback.state.value
            assertFalse(restored.playing || restored.playWhenReady)
            assertEquals(saved.queue, restored.queue)
            assertEquals(saved.positionMs, restored.positionMs)
            assertEquals(ScanState.Idle, app.indexer.state.value)
            assertEquals(2, runBlocking { app.store.statistics.first() }.sumOf { it.starts })
            return
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        grantFixture(app, large)
        if (runBlocking { app.catalog.tracks.first().isEmpty() }) tap(app.getString(com.yp.jupiter.ui.R.string.open_scan))
        else {
            compose.onNodeWithContentDescription(app.getString(com.yp.jupiter.ui.R.string.settings)).performClick()
            compose.onNodeWithText(app.getString(com.yp.jupiter.ui.R.string.music_library)).performScrollTo().performClick()
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Test music").fetchSemanticsNodes().isNotEmpty() }
        tap(app.getString(com.yp.jupiter.ui.R.string.scan_library))
        runBlocking {
            val result = withTimeout(if (large) 420_000 else 10_000L) {
                app.indexer.state.first { it !is ScanState.Running && it != ScanState.Idle }
            }
            assertEquals(ScanState.Complete(count, 0), result)
            val tracks = app.catalog.tracks.first().filter { it.available }
            assertEquals(count, tracks.size)
            assertEquals(listOf("Alpha", "Beta"), tracks.take(2).map { it.title })
        }
        tap(app.getString(com.yp.jupiter.ui.R.string.go_to_library))
        tap(app.getString(com.yp.jupiter.ui.R.string.tracks))
        tap("Alpha")
        val client = app.playback
        compose.waitUntil(12_000) { client.state.value.let { it.playing && it.positionMs >= 500 } }
        assertEquals("Alpha", client.state.value.track?.title)
        assertEquals(count, client.state.value.queue.order.size)
        compose.onNodeWithContentDescription(app.getString(com.yp.jupiter.ui.R.string.pause)).performClick()
        compose.waitUntil(5_000) { !client.state.value.playing }
        val saved = runBlocking {
            withTimeout(5_000) {
                while (app.store.restore().positionMs < 500) delay(20)
                app.store.restore()
            }
        }
        assertEquals(client.state.value.queue, saved.queue)
        assertTrue(saved.positionMs >= 500)
        assertTrue(requireNotNull(saved.event).listenedMs > 0)
        assertFalse(saved.event!!.qualified)
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertFalse(compose.activity.playback.state.value.playing)
        assertEquals(saved.queue, compose.activity.playback.state.value.queue)
        val foreground = compose.activity
        val token = SessionToken(foreground,
            ComponentName(foreground, "com.yp.jupiter.playback.JupiterService"))
        val connection = compose.runOnUiThread { MediaController.Builder(foreground, token).buildAsync() }
        val controller = connection.get(10, TimeUnit.SECONDS)
        val lockMode = InstrumentationRegistry.getArguments().getString("jupiterLock")
        val timerTest = lockMode == "timer"
        val lockTest = timerTest || lockMode == "sleep"
        val keyguard = foreground.getSystemService(android.app.KeyguardManager::class.java)
        try {
            val expectedArt = MusicArtwork().render(requireNotNull(client.state.value.track), 512)
            compose.waitUntil(5_000) {
                compose.runOnUiThread { expectedArt.contentEquals(controller.mediaMetadata.artworkData) }
            }
            compose.runOnUiThread {
                assertEquals("Alpha", controller.mediaMetadata.title.toString())
                assertTrue(controller.hasNextMediaItem())
                controller.seekToNextMediaItem()
            }
            compose.waitUntil(12_000) { client.state.value.let { it.playing && it.track?.title == "Beta" } }
            if (timerTest) compose.runOnUiThread {
                client.send(PlaybackCommand.ToggleRepeat)
                client.send(PlaybackCommand.SetSleepTimer(1))
            }
            compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            runBlocking {
                if (lockTest) {
                    // Opt-in physical test. Never dismiss the keyguard or change lock settings.
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(
                        instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_SLEEP")
                    ).use { it.readBytes() }
                    withTimeout(15_000) {
                        while (!keyguard.isKeyguardLocked) delay(100)
                    }
                    assertTrue(client.state.value.playing)
                }
                if (timerTest) {
                    verifyScreenOffTimers(foreground)
                    return@runBlocking
                }
                // With no foreground client or widget, each of the two progress
                // assertions may wait a full checkpoint interval.
                withTimeout(2 * com.yp.jupiter.core.CHECKPOINT_INTERVAL_MS + 4_000L) {
                    val initial = client.state.value.positionMs
                    client.state.first { it.playing && it.positionMs >= initial + 500 }
                    instrumentation.runOnMainSync { controller.pause() }
                    val acknowledged = client.state.first { !it.playing && !it.playWhenReady }
                    // The final engine position can follow the controller acknowledgement.
                    kotlinx.coroutines.delay(350)
                    val paused = client.state.value
                    assertTrue(!paused.playing && !paused.playWhenReady)
                    assertTrue(kotlin.math.abs(paused.positionMs - acknowledged.positionMs) <= 250)
                    kotlinx.coroutines.delay(600)
                    assertEquals(paused.positionMs, client.state.value.positionMs)
                    instrumentation.runOnMainSync {
                        assertEquals("Beta", controller.mediaMetadata.title.toString())
                        controller.play()
                    }
                    client.state.first { it.playing && it.track?.title == "Beta" && it.positionMs >= paused.positionMs + 500 }
                    if (lockTest) {
                        instrumentation.runOnMainSync { controller.seekToPreviousMediaItem() }
                        client.state.first { it.playing && it.track?.title == "Alpha" }
                        assertTrue(keyguard.isKeyguardLocked)
                    }
                    instrumentation.runOnMainSync { controller.pause() }
                    client.state.first { !it.playing && !it.playWhenReady }
                    if (lockTest) assertTrue(keyguard.isKeyguardLocked)
                }
            }
        } finally {
            instrumentation.runOnMainSync { controller.release() }
            if (!lockTest) compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        }
        if (lockTest) return
        if (stage == "save") {
            compose.runOnIdle {
                client.send(PlaybackCommand.ToggleRepeat)
                client.send(PlaybackCommand.ToggleShuffle)
            }
            compose.waitUntil(5_000) { client.state.value.queue.let { it.shuffle && it.repeat } }
            return
        }
        compose.runOnIdle { client.send(PlaybackCommand.Clear) }
        compose.waitUntil(5_000) { client.state.value.queue.order.isEmpty() }
    }

    // Opt in with -e jupiterLock timer on an isolated install. Only silent fixture WAVs are used.
    private suspend fun verifyScreenOffTimers(app: MainActivity) {
        val client = app.playback
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val power = app.getSystemService(android.os.PowerManager::class.java)
        val lock = app.getSystemService(android.app.KeyguardManager::class.java)
        fun checkLocked() {
            assertFalse("Screen woke during timer test", power.isInteractive)
            assertTrue(lock.isKeyguardLocked)
        }
        fun send(command: PlaybackCommand) = instrumentation.runOnMainSync { client.send(command) }
        val state = client.state
        checkLocked()
        val armed = withTimeout(5000) { state.first { it.playing && it.sleepDeadlineMs != null } }
        val deadline = requireNotNull(armed.sleepDeadlineMs)
        assertTrue(armed.queue.repeat)
        withTimeout(65_000) {
            for (title in listOf("Alpha", "Beta")) {
                state.first { it.playing && it.track?.title == title && it.sleepDeadlineMs == deadline }
                checkLocked()
            }
            val paused = state.first { !it.playing && !it.playWhenReady && it.sleepDeadlineMs == null }
            val errorMs = android.os.SystemClock.elapsedRealtime() - deadline
            assertTrue("Timer offset $errorMs ms", errorMs in 0..1500)
            assertTrue(paused.positionMs > 0)
            // As with controller pause, the renderer may publish its final position
            // after acknowledging pause. Bound that change, then require stability.
            delay(600)
            checkLocked()
            val settled = state.value
            assertFalse(settled.playing || settled.playWhenReady)
            assertTrue(kotlin.math.abs(settled.positionMs - paused.positionMs) <= 250)
            delay(1000)
            assertEquals(settled.positionMs, state.value.positionMs)
            val saved = app.store.restore()
            assertEquals(paused.queue.current, saved.queue.current)
            assertTrue(kotlin.math.abs(settled.positionMs - saved.positionMs) <= 250)
            android.util.Log.i("JupiterTimerTest", "offsetMs=$errorMs settledMs=${settled.positionMs} savedMs=${saved.positionMs}")
            instrumentation.addResults(android.os.Bundle().apply {
                putLong("timer_offset_ms", errorMs)
                putLong("saved_position_ms", saved.positionMs)
            })
        }
        withTimeout(40_000) {
            send(PlaybackCommand.ToggleRepeat)
            send(PlaybackCommand.Toggle)
            val resumed = state.first { it.playing && it.queue.repeatOne }
            send(PlaybackCommand.SetSleepTimer(0))
            state.first { it.sleepDeadlineMs == 0L }
            send(PlaybackCommand.SetSleepTimer(null))
            state.first { it.playing && it.sleepDeadlineMs == null }
            send(PlaybackCommand.SetSleepTimer(0))
            state.first { it.playing && it.sleepDeadlineMs == 0L }
            state.first { it.playing && it.positionMs >= requireNotNull(resumed.track).durationMs - 1500 }
            val stopped = state.first { !it.playWhenReady && !it.playing && it.sleepDeadlineMs == null }
            assertEquals(resumed.queue.current, stopped.queue.current)
            assertTrue(stopped.queue.repeatOne)
            assertNull(stopped.failure)
            delay(1000)
            assertFalse(state.value.playing)
            checkLocked()
        }
    }
}
