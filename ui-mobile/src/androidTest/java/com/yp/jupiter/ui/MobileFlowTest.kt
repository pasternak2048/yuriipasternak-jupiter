package com.yp.jupiter.ui

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.*
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MobileFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val fixture = MobileFixture()
    private val first = Track(TrackId(1), "Avalon", "Atlas", "North", "Ambient", "Music", 120_000, 2, 0)
    private val second = first.copy(id = TrackId(2), title = "Вітер", artist = "Atlas", addedAtMs = 1)
    private val music = listOf(first, second)

    @After fun clearFixture() { fixture.model.viewModelScope.cancel() }

    // ActivityScenario waits for Android idle, which can block while a gesture awaits a Compose frame.
    private fun label(@StringRes id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)
    private fun returnToSettingsIfNeeded() {
        if (compose.onAllNodesWithText(label(R.string.appearance)).fetchSemanticsNodes().isEmpty()) back()
    }

    private fun text(@StringRes id: Int) = compose.onNodeWithText(label(id))
    private fun action(@StringRes id: Int, vararg args: Any) =
        compose.onNodeWithContentDescription(label(id, *args))
    private fun tab(@StringRes id: Int) = compose.onNode(hasText(label(id)) and isSelectable())
    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    private fun awaitText(value: String) {
        compose.waitUntil(timeoutMillis = 6_000) {
            compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun start(tracks: List<Track> = music) {
        // Use a fake retained document tree. Instrumentation needs no device media grant.
        fixture.folders.value = listOf(ScanRoot(ScanRootId("folder"), "Music", true))
        fixture.tracks.value = tracks
        compose.setContent { JupiterRoot(fixture.model) }
        if (tracks.isNotEmpty()) awaitText(label(R.string.recently_added))
    }

    @Test fun homeKeepsOnePlayerWhenScrollingToRankedTracks() {
        val songs = (1..8).map { first.copy(id = TrackId(it.toLong()), title = "Track $it", album = "") }
        start(songs)
        compose.runOnIdle {
            fixture.statistics.value = songs.mapIndexed { i, track ->
                TrackStats(track.id, 100L - i, 10L - i, 9L - i, 60000L)
            }
            fixture.model.play(songs)
        }
        awaitText(label(R.string.recently_played))
        val feed = compose.onNode(hasScrollToIndexAction() and
            !hasAnyAncestor(hasScrollToIndexAction()))
        feed.performScrollToNode(hasContentDescription(label(R.string.track_actions, "Track 5")))
        action(R.string.track_actions, "Track 5").assertIsDisplayed()
        action(R.string.open_player).assertIsDisplayed().performClick()
        text(R.string.playing).assertIsDisplayed()
        back()
        action(R.string.track_actions, "Track 5").assertIsDisplayed()
        action(R.string.open_player).assertIsDisplayed()
    }

    @Test fun homeOpensAlbumAndKeepsQueueWhenResuming() {
        start()
        compose.onNodeWithText(first.album).performClick()
        awaitText(second.title)
        back()
        text(R.string.shuffle_all).performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Start(music.map { it.id }, 0, shuffled = true), fixture.commands.single())
            fixture.playbackState.value = fixture.playbackState.value.copy(positionMs = 45000L)
        }
        action(R.string.pause).assertIsDisplayed().performClick()
        action(R.string.play).assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(45000L, fixture.playbackState.value.positionMs)
            assertEquals(1, fixture.commands.count { it is PlaybackCommand.Start })
        }
    }

    @Test
    fun readmeScreenshots() {
        val export = InstrumentationRegistry.getArguments().getString("screenshots") == "true"
        val names = listOf("Afterglow", "Slow Orbit", "Amber Skies", "Meridian", "Echo Bay", "Still Waters", "Northern Lights", "In Transit", "Glass Harbour", "First Light")
        val artists = listOf("Vela North", "Lumen Field", "Arden Vale", "Iris Lake", "Night Atlas")
        val songs = names.mapIndexed { i, title ->
            first.copy(id = TrackId(i + 1L), title = title, album = "", artist = artists[i % artists.size], durationMs = 244000)
        }
        // Orbit samples exported by PlanetArtworkTest on the Pixel.
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val orbit = List(2) { assets.open("orbit$it.png").use { stream -> stream.readBytes() } }
        fixture.covers = songs.associate { track ->
            val id = track.id.value.toInt()
            track.id to when (id) {
                1 -> orbit[0]
                4, 10 -> orbit[1]
                else -> sampleCover(id)
            }
        }
        fixture.favorites.value = listOf(first.id)
        start(songs)
        compose.runOnIdle {
            fixture.statistics.value = songs.take(7).mapIndexed { index, song ->
                TrackStats(song.id, 100L - index, 9L - index, 8L - index, 180000L)
            }
            fixture.model.play(songs)
            if (export) fixture.model.playback.send(PlaybackCommand.ToggleRepeat)
            fixture.playbackState.value = fixture.playbackState.value.copy(positionMs = 83000)
        }
        fun capture(name: String) {
            if (!export) return
            Thread.sleep(750)
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            val dir = InstrumentationRegistry.getInstrumentation().targetContext.filesDir
            java.io.File(dir, "$name.png").outputStream().use {
                check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        capture("home")
        if (export) compose.mainClock.autoAdvance = false
        try {
            action(R.string.open_player).performClick()
            if (export) {
                compose.mainClock.advanceTimeBy(200)
                Thread.sleep(400)
                compose.mainClock.advanceTimeBy(64)
                Thread.sleep(300) // Let the artwork palette finish before capturing the accent.
                compose.mainClock.advanceTimeBy(48)
            }
            capture("player")
            if (export) {
                fixture.settings.value = fixture.settings.value.copy(visualizationEnabled = false)
                compose.mainClock.advanceTimeBy(300)
                capture("disabled")
                fixture.settings.value = fixture.settings.value.copy(visualizationEnabled = true)
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        action(R.string.queue).performClick()
        capture("queue")
        back()
        back()
        action(R.string.settings).performClick()
        capture("settings")
        if (export) {
            text(R.string.playback_settings).performClick()
            capture("playback")
            returnToSettingsIfNeeded()
            text(R.string.scan_library).performScrollTo().performClick()
            capture("scan")
            back()
        }
        text(R.string.appearance).performScrollTo().performClick()
        text(R.string.light).performScrollTo().performClick()
        capture("appearance")
        back()
        back()
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performClick()
        capture("library")
        if (export) {
            tab(R.string.tab_search).performClick()
            capture("search")
            tab(R.string.tab_collection).performClick()
            capture("collection")
            text(R.string.favorites).performClick()
            capture("favorites")
        }
    }

    @Test
    fun nestedFoldersQueueOnlySiblingsInFilenameOrder() {
        start(listOf(first.copy(folder = "Music/Live", fileName = "02.mp3"),
            second.copy(folder = "Music/Live", fileName = "01.mp3"),
            first.copy(id = TrackId(3), folder = "Music/Live/Extra", title = "Other")))
        tab(R.string.tab_library).performClick()
        text(R.string.folders).performScrollTo().performClick()
        for (name in listOf("Music", "Live", "Extra")) {
            awaitText(name)
            compose.onNodeWithText(name).performClick()
        }
        awaitText("Other")
        back()
        awaitText(first.title)
        compose.onNodeWithText(first.title).performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Start(listOf(second.id, first.id), 1), fixture.commands.single())
        }
    }

    @Test fun horizontalGesturesKeepFolderAndScrollPosition() {
        val songs = (1..45).map { i ->
            first.copy(id = TrackId(i.toLong()), title = "Song $i", folder = "Music/Live",
                fileName = "%02d.mp3".format(i))
        }
        start(songs)
        tab(R.string.tab_library).performClick()
        text(R.string.folders).performScrollTo().performClick()
        for (name in listOf("Music", "Live")) {
            awaitText(name)
            compose.onNodeWithText(name).performClick()
        }
        awaitText("Song 1")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(22)
        compose.onNodeWithText("Song 22").performClick()
        val mini = action(R.string.open_player)
        mini.performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(PlaybackCommand.Next, fixture.commands.last()) }
        mini.performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(PlaybackCommand.Previous, fixture.commands.last()) }
        mini.performClick()
        action(R.string.album_art).performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(PlaybackCommand.Next, fixture.commands.last()) }
        action(R.string.album_art).performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(PlaybackCommand.Previous, fixture.commands.last()) }
        back()
        awaitText("Song 23")
        tab(R.string.tab_collection).performClick()
        tab(R.string.tab_library).performClick()
        awaitText("Song 23")
        compose.onNodeWithText("Song 23").assertIsDisplayed()
        back()
        awaitText("Live")
    }

    @Test fun queueDragMovesOnceOnRelease() {
        start()
        compose.runOnIdle { fixture.model.play(music, 0) }
        action(R.string.open_player).performClick()
        action(R.string.queue).performClick()
        val original = compose.runOnIdle { fixture.playbackState.value.queue }
        val handle = action(R.string.move_up, second.title)
        compose.mainClock.autoAdvance = false
        handle.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(800)
        handle.performTouchInput {
            advanceEventTime(800)
            repeat(7) { moveBy(center.copy(x = 0f, y = -10.dp.toPx())) }
            up()
        }
        compose.mainClock.autoAdvance = true
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Move(original.order.last(), 0, original.revision), fixture.commands.last())
            assertEquals(1, fixture.commands.count { it is PlaybackCommand.Move })
        }
    }

    @Test fun narrowLightPlayerQueueIsVisibleWithoutScrolling() {
        fixture.settings.value = UserSettings(lightTheme = true)
        fixture.tracks.value = music
        fixture.folders.value = listOf(ScanRoot(ScanRootId("folder"), "Music", true))
        compose.setContent { Box(Modifier.size(320.dp, 568.dp)) { JupiterRoot(fixture.model) } }
        awaitText(label(R.string.recently_added))
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performClick()
        compose.onNodeWithText(first.title).performClick()
        action(R.string.open_player).performClick()
        action(R.string.queue).assertIsDisplayed().performClick()
        text(R.string.clear).assertIsDisplayed()
    }

    @Test
    fun explicitScanCancelsReattachesRetriesAndReturnsToLibrary() {
        start(emptyList())
        text(R.string.open_scan).performClick()
        awaitText("Music")
        compose.runOnIdle { assertEquals(0, fixture.starts) }
        text(R.string.scan_library).performClick()
        compose.runOnIdle {
            assertEquals(1, fixture.starts)
            fixture.state.value = ScanState.Running(7, 10)
        }
        awaitText("70%")
        back()
        text(R.string.open_scan).performClick()
        awaitText("70%")
        text(R.string.cancel).performClick()
        text(R.string.scan_library).performClick()
        compose.runOnIdle { fixture.state.value = ScanState.Failed }
        text(R.string.scan_failed).assertIsDisplayed()
        text(R.string.scan_library).performClick()
        compose.runOnIdle {
            assertEquals(3, fixture.starts)
            fixture.tracks.value = music
            fixture.state.value = ScanState.Complete(2, 0)
        }
        text(R.string.scan_done).assertIsDisplayed()
        text(R.string.go_to_library).performClick()
        tab(R.string.tab_library).assertIsSelected()
        awaitText(first.artist)
    }

    @Test(timeout = 30_000)
    fun browsePlayPauseSwipeSeekAndFavoriteUseOnePlayer() {
        start()
        tab(R.string.tab_library).performClick()
        awaitText(first.artist)
        compose.onNodeWithText(first.artist).performClick()
        awaitText(second.title)
        compose.onNodeWithText(second.title).performClick()
        compose.runOnIdle { assertEquals(PlaybackCommand.Start(music.map { it.id }, 1), fixture.commands.single()) }
        action(R.string.pause).performClick()
        tab(R.string.tab_library).assertExists()
        action(R.string.open_player).performTouchInput {
            swipe(center, center.copy(y = center.y - height * 2f))
        }
        text(R.string.playing).assertIsDisplayed()
        action(R.string.seek).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        compose.runOnIdle { assertEquals(60_000L, fixture.playbackState.value.positionMs) }
        action(R.string.favorite).performClick()
        action(R.string.favorite).assertIsSelected()
        action(R.string.shuffle).performScrollTo().performClick()
        action(R.string.repeat).performClick()
        compose.runOnIdle {
            assertTrue(fixture.playbackState.value.queue.shuffle)
            assertTrue(fixture.playbackState.value.queue.repeat)
        }
        // Collapse is enabled at touch-down only when the player is scrolled to the top.
        action(R.string.back).assertIsDisplayed()
        action(R.string.album_art).assertIsDisplayed().performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 110.dp.toPx())
        }
        action(R.string.album_art).assertDoesNotExist()
        tab(R.string.tab_library).assertIsSelected()
        action(R.string.open_player).assertIsDisplayed()
        tab(R.string.tab_collection).performClick()
        text(R.string.favorites).performClick()
        awaitText(second.title)
        compose.runOnIdle { assertEquals(listOf(second.id), fixture.favorites.value) }
    }

    @Test
    fun openingQueueFindsCurrentOccurrenceAfterManualScroll() {
        val tracks = (1L..60L).map { first.copy(id = TrackId(it), title = "Song $it") }
        start(tracks)
        compose.runOnIdle { fixture.model.play(tracks, 39) }
        action(R.string.open_player).performClick()
        action(R.string.queue).performClick()
        fun assertCentered() {
            compose.onNodeWithText("Song 39").assertIsDisplayed()
            compose.onNodeWithText("Song 41").assertIsDisplayed()
            val middle = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode().boundsInRoot.center.y
            val current = compose.onNodeWithText("Song 40").fetchSemanticsNode().boundsInRoot
            assertTrue(middle in current.top..current.bottom)
        }
        assertCentered()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithText("Song 1").assertIsDisplayed()
        back()
        action(R.string.queue).performClick()
        assertCentered()
    }

    @Test
    fun duplicateQueueEditsIdentifyOccurrenceAndRevisionAndClearHidesMini() {
        start()
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performClick()
        compose.onNodeWithText(first.title).performClick()
        action(R.string.track_actions, first.title).performClick()
        text(R.string.append).performClick()
        action(R.string.open_player).performClick()
        action(R.string.queue).assertIsDisplayed().performClick()
        val original = compose.runOnIdle { fixture.playbackState.value.queue }
        assertEquals(3, original.order.size)
        compose.onAllNodesWithContentDescription(label(R.string.move_up, first.title))[1].performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Move(original.order.last(), 1, original.revision), fixture.commands.last())
        }
        compose.onAllNodesWithText(first.title)[1].performClick()
        compose.runOnIdle { assertEquals(PlaybackCommand.Select(original.order.last()), fixture.commands.last()) }
        compose.onAllNodesWithContentDescription(label(R.string.remove_from_queue, first.title))[0].performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Remove(original.order.first(), original.revision + 1), fixture.commands.last())
        }
        text(R.string.clear).performClick()
        text(R.string.empty_queue).assertIsDisplayed()
        back()
        action(R.string.open_player).assertDoesNotExist()
    }

    @Test
    fun playlistCreationSearchInfoAndMembershipSeedASingleShuffledCommand() {
        start()
        tab(R.string.tab_collection).performClick()
        action(R.string.new_playlist).performClick()
        text(R.string.create).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("  Дорога  ")
        text(R.string.create).performSemanticsAction(SemanticsActions.OnClick)
        awaitText("Дорога")
        tab(R.string.tab_search).performSemanticsAction(SemanticsActions.OnClick).assertIsSelected()
        action(R.string.search_hint).assertExists()
        awaitText(first.title)
        action(R.string.search_hint).performTextInput("іТеР")
        compose.waitUntil(timeoutMillis = 6_000) {
            compose.onAllNodesWithText(first.title).fetchSemanticsNodes().isEmpty()
        }
        awaitText(second.title)
        action(R.string.track_actions, second.title).performClick()
        text(R.string.track_info).performClick()
        compose.onNode(hasText(second.album) and hasAnyAncestor(isDialog())).assertExists()
        text(R.string.close).performClick()
        action(R.string.track_actions, second.title).performClick()
        text(R.string.add_to_playlist).performClick()
        compose.onNodeWithText("Дорога").performClick()
        action(R.string.clear).performClick()
        awaitText(first.title)
        tab(R.string.tab_collection).performSemanticsAction(SemanticsActions.OnClick).assertIsSelected()
        compose.onNodeWithText("Дорога").performClick()
        text(R.string.shuffle).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Start(listOf(second.id), shuffled = true), fixture.commands.single())
        }
    }

    @Test
    fun widePlayerPlacesTransportBesideCover() {
        fixture.tracks.value = music
        fixture.folders.value = listOf(ScanRoot(ScanRootId("folder"), "Music", true))
        fixture.model.play(music)
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f)
            ) {
                Box(Modifier.size(740.dp, 360.dp)) { PlayerScreen(fixture.model, {}) }
            }
        }
        val cover = action(R.string.album_art).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val transport = action(R.string.pause).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(transport.left > cover.right)
    }

    @Test
    fun unmatchedSearchCanBeCleared() {
        start()
        tab(R.string.tab_search).performClick()
        action(R.string.search_hint).performTextInput("no-such-recording")
        awaitText(label(R.string.search_empty))
        text(R.string.clear_search).performScrollTo().performClick()
        awaitText(first.title)
    }

    @Test
    fun aboutShowsAuthorAndReturnsToSettings() {
        start()
        action(R.string.settings).performClick()
        text(R.string.about).performScrollTo().performClick()
        compose.onNodeWithText("Yurii Pasternak").performScrollTo().assertIsDisplayed()
        text(R.string.about_github).performScrollTo().assertIsDisplayed()
        back()
        text(R.string.about).assertIsDisplayed()
    }

    @Test
    fun visualizationSwitchSurvivesReopeningSettings() {
        start()
        action(R.string.settings).performClick()
        text(R.string.visualization).performScrollTo().performClick()
        compose.runOnIdle {
            assertFalse(fixture.settings.value.visualizationEnabled)
        }
        back()
        action(R.string.settings).performClick()
        text(R.string.visualization).performScrollTo().assertIsOff().performClick()
        compose.runOnIdle { assertEquals(UserSettings(), fixture.settings.value) }
    }

    @Test
    fun themeAccentAndRealCrossfadePreferencesRemainIndependent() {
        start()
        action(R.string.settings).performClick()
        text(R.string.playback_settings).performClick()
        action(R.string.duration).performSemanticsAction(SemanticsActions.SetProgress) { it(12f) }
        text(R.string.gapless).performScrollTo().performClick()
        text(R.string.crossfade).performScrollTo().performClick()
        action(R.string.duration).assertDoesNotExist()
        returnToSettingsIfNeeded()
        text(R.string.appearance).performScrollTo().performClick()
        text(R.string.light).performScrollTo().performClick()
        compose.onNodeWithContentDescription("#4285FF").performScrollTo().performClick()
        compose.runOnIdle {
            val current = fixture.settings.value
            assertEquals(TransitionSettings(gapless = false, crossfade = false, seconds = 12), current.transitions)
            assertTrue(current.lightTheme)
            assertEquals(0xFF4285FF.toInt(), current.accent)
        }
    }

    @Test
    fun playbackFailureOffersExplicitSkipAndRetryForTheFailedOccurrence() {
        start()
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performClick()
        compose.onNodeWithText(first.title).performClick()
        val failed = compose.runOnIdle {
            fixture.playbackState.value.copy(playing = false, failure = PlaybackFailure.UNAVAILABLE)
                .also { fixture.playbackState.value = it }
        }
        text(R.string.retry).performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Select(failed.queue.current!!), fixture.commands.last())
            fixture.playbackState.value = failed
        }
        text(R.string.skip).performClick()
        compose.runOnIdle { assertEquals(PlaybackCommand.Next, fixture.commands.last()) }
    }
}
