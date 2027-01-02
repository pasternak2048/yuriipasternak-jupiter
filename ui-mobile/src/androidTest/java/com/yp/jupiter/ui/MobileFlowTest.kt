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
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.*
import com.yp.jupiter.ui.designsystem.theme.JupiterTheme
import com.yp.jupiter.ui.feature.about.HiddenSky
import com.yp.jupiter.ui.feature.collection.CollectionScreen
import com.yp.jupiter.ui.feature.collection.PlaylistNameDialog
import com.yp.jupiter.ui.feature.collection.SmartMix
import com.yp.jupiter.ui.feature.player.PlayerScreen
import com.yp.jupiter.ui.feature.search.SearchHistory
import com.yp.jupiter.ui.feature.track.TrackInfo
import com.yp.jupiter.ui.navigation.JupiterRoot
import com.yp.jupiter.ui.shared.timeLabel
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

    @After fun clearFixture() { fixture.clear() }

    // ActivityScenario waits for Android idle, which can block while a gesture awaits a Compose frame.
    private fun label(@StringRes id: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)
    private fun returnToSettingsIfNeeded() {
        if (compose.onAllNodesWithText(label(R.string.appearance)).fetchSemanticsNodes().isEmpty()) back()
    }

    private fun text(@StringRes id: Int) = compose.onNodeWithText(label(id))
    private fun action(@StringRes id: Int, vararg args: Any) =
        compose.onNodeWithContentDescription(label(id, *args))
    // The landscape overview also shows the active value as a link summary.
    private fun control(@StringRes id: Int) = compose.onNode(hasText(label(id)) and
        !SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role,
            androidx.compose.ui.semantics.Role.Button))
    private fun tab(@StringRes id: Int) = compose.onNode(hasText(label(id)) and isSelectable())
    private fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    private fun awaitText(value: String) {
        compose.waitUntil(timeoutMillis = 6_000) {
            compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun trackTagEditor() {
        start()
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performClick()
        awaitText(first.title)
        action(R.string.track_actions, first.title).performScrollTo().performClick()
        text(R.string.tags_edit).performScrollTo().performClick()
        text(R.string.tags_save).assertIsNotEnabled()
        text(R.string.tags_remove).performScrollTo().performClick()
        action(R.string.tags_removed).performScrollTo().assertIsDisplayed()
        fun enter(id: Int, value: String) {
            compose.onNodeWithTag("tags_" + id).performScrollTo().performTextReplacement(value)
        }
        enter(R.string.maintenance_title, "Зорі")
        enter(R.string.artist, "Atlas II")
        enter(R.string.album, "South")
        enter(R.string.album_artist, "Atlas")
        enter(R.string.genre, "Jazz")
        enter(R.string.maintenance_year, "23")
        compose.onNodeWithTag("tags_" + R.string.maintenance_year).performClick()
        text(R.string.tags_save).assertIsDisplayed().assertIsNotEnabled()
        text(R.string.cancel).assertIsDisplayed()
        enter(R.string.maintenance_year, "2023")
        enter(R.string.track_number, "10")
        enter(R.string.disc_number, "2")
        text(R.string.tags_save).assertIsDisplayed().performClick()
        compose.waitUntil(5000) { fixture.savedEdit.value != null }
        val edit = requireNotNull(fixture.savedEdit.value)
        assertEquals(first.copy(title = "Зорі", artist = "Atlas II", album = "South", albumArtist = "Atlas",
            genre = "Jazz", year = 2023, trackNumber = 10, discNumber = 2), edit.track)
        assertArrayEquals(byteArrayOf(), edit.artwork)
    }

    @Test fun trackInfoRowsKeepEvenSpacing() {
        val song = first.copy(mimeType = "audio/flac", albumArtist = "Atlas", fileName = "Avalon.flac", year = 2025)
        compose.setContent { JupiterTheme { TrackInfo(fixture.model, song) {} } }
        val labels = listOf(R.string.type, R.string.album, R.string.album_artist, R.string.genre,
            R.string.folder, R.string.maintenance_file, R.string.maintenance_year, R.string.duration)
        val positions = labels.map { text(it).fetchSemanticsNode().positionInRoot }
        assertEquals(1, positions.map { it.x }.distinct().size)
        val steps = positions.zipWithNext { a, b -> b.y - a.y }
        assertTrue("Uneven rows: $steps", steps.min() > 0 && steps.max() - steps.min() <= 1f)
        text(R.string.duration).performScrollTo().assertIsDisplayed()
        text(R.string.close).assertIsDisplayed()
    }

    @Test fun backupAndRestore() {
        start()
        action(R.string.settings).performClick()
        text(R.string.backup_title).performScrollTo().performClick()
        text(R.string.backup_create).performScrollTo().assertIsDisplayed()
        text(R.string.backup_choose).performScrollTo().assertIsDisplayed()
        val activity = compose.activity
        val file = java.io.File.createTempFile("backup", ".json", activity.cacheDir)
        val uri = android.net.Uri.fromFile(file)
        val backups = fixture.model.preferences.backups
        try {
            compose.runOnIdle { backups.exportBackup(activity, uri) }
            awaitText(label(R.string.backup_saved))
            fun preview() {
                compose.runOnIdle { backups.previewBackup(activity, uri) }
                awaitText(label(R.string.backup_preview))
                text(R.string.backup_skipped).performScrollTo().assertIsDisplayed()
            }
            preview()
            text(R.string.cancel).performClick()
            compose.runOnIdle { assertEquals(0, fixture.restores) }
            preview()
            text(R.string.backup_replace).assertIsDisplayed().performClick()
            awaitText(label(R.string.backup_restored))
            compose.runOnIdle { assertEquals(1, fixture.restores) }
        } finally {
            file.delete()
        }
    }

    @Test fun maintenanceReview() {
        fixture.duplicateCandidates.value = listOf(listOf(first.id, second.id))
        start(listOf(first.copy(year = 2020, trackNumber = 1, fileName = "a.mp3"),
            second.copy(titleMissing = true, fileName = "b.mp3")))
        action(R.string.settings).performClick()
        text(R.string.maintenance).performScrollTo().performClick()
        awaitText("Music/a.mp3")
        compose.onNodeWithText("Music/b.mp3").performScrollTo().performClick()
        text(R.string.track_info).assertIsDisplayed()
        text(R.string.close).performClick()
        text(R.string.maintenance_tags).performClick()
        compose.onNodeWithText("Music/a.mp3").assertDoesNotExist()
        compose.onNodeWithText(label(R.string.maintenance_title), substring = true).performScrollTo().assertIsDisplayed()
        text(R.string.maintenance_duplicates).performClick()
        fixture.duplicateCandidates.value = emptyList()
        awaitText(label(R.string.maintenance_unique))
        back()
        text(R.string.maintenance).performScrollTo().assertIsDisplayed()
        assertTrue(fixture.commands.isEmpty())
    }

    @Test fun advancedTrackSorting() {
        fixture.statistics.value = listOf(TrackStats(second.id, 10, 4, 2, 120_000))
        start(listOf(first.copy(year = 2022), second.copy(year = 1990, durationMs = 240_000)))
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performClick()
        awaitText(second.title)
        fun sort(option: Int, direction: Int, expected: Track) {
            action(R.string.library_sort).performClick()
            text(direction).performScrollTo().performClick()
            text(option).performScrollTo().performClick()
            text(R.string.apply).performClick()
            compose.waitUntil(5000) {
                val nodes = compose.onAllNodes(hasText(first.title) or hasText(second.title)).fetchSemanticsNodes()
                nodes.size == 2 && nodes.minBy { it.boundsInRoot.top }.config
                    .getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }
                    .any { it.text == expected.title }
            }
        }
        sort(R.string.sort_added, R.string.sort_ascending, second)
        sort(R.string.sort_added, R.string.sort_descending, first)
        sort(R.string.duration, R.string.sort_descending, second)
        sort(R.string.duration, R.string.sort_ascending, first)
        sort(R.string.sort_plays, R.string.sort_descending, second)
        sort(R.string.sort_plays, R.string.sort_ascending, first)
        sort(R.string.maintenance_year, R.string.sort_ascending, second)
        sort(R.string.maintenance_year, R.string.sort_descending, first)
        sort(R.string.sort_name, R.string.sort_ascending, first)
    }

    @Test fun statisticsPeriods() {
        fixture.statistics.value = listOf(TrackStats(first.id, System.currentTimeMillis(), 4, 3, 120_000))
        start()
        action(R.string.listening_statistics).performClick()
        awaitText(label(R.string.stat_activity))
        for (id in listOf(R.string.stat_today, R.string.stat_week, R.string.stat_month,
            R.string.stat_year, R.string.stat_all_time)) {
            text(id).performScrollTo().performClick().assertIsSelected()
        }
        text(R.string.stat_unique).performScrollTo().assertIsDisplayed()
        text(R.string.stat_clock).performScrollTo().performClick().assertIsSelected()
        text(R.string.stat_records).performScrollTo().assertIsDisplayed()
        text(R.string.stat_rankings).performClick().assertIsSelected()
        text(R.string.stat_distribution).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText(first.genre) and hasClickAction()).performScrollTo().performClick()
        awaitText(second.title)
        tab(R.string.tab_library).assertIsSelected()
    }

    @Test fun rankingShortcuts() {
        fixture.statistics.value = listOf(TrackStats(first.id, 1L, 5, 3, 180_000))
        start()
        action(R.string.listening_statistics).performClick()
        awaitText(label(R.string.stat_rankings))
        text(R.string.stat_rankings).performClick()
        awaitText(label(R.string.stat_tracks))
        compose.onNodeWithText(first.album).performScrollTo().performClick()
        awaitText(second.title)
        tab(R.string.tab_library).assertIsSelected()
        tab(R.string.tab_for_you).performClick()
        awaitText(label(R.string.stat_artists))
        compose.onNode(hasText(first.artist) and !hasText(first.album) and !hasText(first.title))
            .performScrollTo().performClick()
        awaitText(second.title)
        tab(R.string.tab_library).assertIsSelected()
        tab(R.string.tab_for_you).performClick()
        awaitText(label(R.string.stat_tracks))
        compose.onNode(hasText(first.title) and hasClickAction()).performScrollTo().performClick()
        compose.waitUntil(5000) { fixture.playbackState.value.queue.currentTrack == first.id }
    }

    @Test fun ukrainianSmartCardsKeepOneLine() {
        val config = android.content.res.Configuration(compose.activity.resources.configuration)
        config.setLocale(java.util.Locale.forLanguageTag("uk"))
        val activity = compose.activity
        val localized = activity.createConfigurationContext(config)
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.activity.compose.LocalActivityResultRegistryOwner provides activity,
                androidx.compose.ui.platform.LocalContext provides localized,
                androidx.compose.ui.platform.LocalConfiguration provides config,
            ) {
                JupiterTheme {
                    Box(Modifier.size(320.dp, 520.dp)) { CollectionScreen(fixture.model) { _, _ -> } }
                }
            }
        }
        val heights = SmartMix.entries.map { mix ->
            val label = localized.getString(mix.title)
            val node = compose.onNodeWithText(label, useUnmergedTree = true)
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse(label, layouts.single().isLineEllipsized(0))
            compose.onNodeWithText(label).fetchSemanticsNode().size.height
        }
        assertEquals(1, heights.distinct().size)
    }

    @Test fun listeningAndSmartPlaylists() {
        fixture.statistics.value = listOf(TrackStats(first.id, 1L, 5, 3, 180_000))
        start()
        action(R.string.listening_statistics).performClick()
        awaitText(label(R.string.stat_rankings))
        text(R.string.stat_rankings).performClick()
        awaitText(label(R.string.stat_tracks))
        text(R.string.stat_artists).performScrollTo().assertIsDisplayed()
        text(R.string.stat_albums).performScrollTo().assertIsDisplayed()
        back()
        tab(R.string.tab_collection).performClick()
        for (title in SmartMix.entries.map { it.title }) {
            text(title).performScrollTo().performClick()
            awaitText(label(R.string.play))
            val unplayed = title == R.string.smart_unplayed
            awaitText(if (unplayed) second.title else first.title)
            if (unplayed) {
                compose.onNodeWithText(first.title).assertDoesNotExist()
                text(R.string.play).performScrollTo().performClick()
                compose.waitUntil(5000) { fixture.playbackState.value.queue.currentTrack == second.id }
            } else back()
        }
    }

    private fun start(tracks: List<Track> = music) {
        val orientation = InstrumentationRegistry.getArguments().getString("expectedOrientation")
        if (orientation != null) assertEquals(orientation.toInt(), compose.activity.resources.configuration.orientation)
        // Use a fake retained document tree. Instrumentation needs no device media grant.
        fixture.folders.value = listOf(ScanRoot(ScanRootId("folder"), "Music", true))
        fixture.tracks.value = tracks
        compose.setContent { JupiterRoot(fixture.model) }
        if (tracks.isNotEmpty()) awaitText(label(R.string.recently_added))
    }

    @Test fun largeTextPlaylistDialogKeepsActionsReachable() {
        val existing = Playlist(PlaylistId(19), "Long playlist name", emptyList())
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, 1.5f)
            ) {
                JupiterTheme { PlaylistNameDialog(fixture.model, listOf(existing), existing) {} }
            }
        }
        text(R.string.cancel).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed().performTextReplacement("Updated")
        compose.onNode(hasText(label(R.string.rename)) and hasClickAction()).assertIsDisplayed().assertIsEnabled()
    }

    @Test fun librarySettingsUndoKeepsFolder() {
        start()
        action(R.string.settings).performClick()
        text(R.string.music_library).performScrollTo().performClick()
        action(R.string.remove_folder, "Music").performScrollTo().performClick()
        text(R.string.queue_undo).performScrollTo().performClick()
        action(R.string.remove_folder, "Music").performScrollTo().assertIsEnabled()
        compose.runOnIdle {
            assertEquals(null, fixture.model.scan.pendingRemoval.value)
            assertEquals(1, fixture.folders.value.size)
        }
    }

    @Test fun soundControlsUpdateIndependentlyAndResetEqualizer() {
        start()
        action(R.string.settings).performClick()
        text(R.string.sound).performScrollTo().performClick()
        action(R.string.gain_info).performScrollTo().performClick()
        text(R.string.gain_details).performScrollTo().assertIsDisplayed()
        text(R.string.close).performClick()
        control(R.string.sound_off).assertIsSelected()
        text(R.string.equalizer).assertIsOff()
        text(R.string.gain_track).performScrollTo().performClick()
        text(R.string.gain_track).assertIsSelected()
        text(R.string.album).performScrollTo().performClick()
        text(R.string.prevent_clipping).performScrollTo().assertIsOn().performClick()
        text(R.string.equalizer).performScrollTo().performClick()
        tab(R.string.eq_bass).performScrollTo().performClick()
        tab(R.string.eq_bass).assertIsSelected()
        action(R.string.eq_frequency, 14000).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(-12f) }
        text(R.string.eq_custom).assertExists()
        val sound = fixture.model.playback.sound
        compose.runOnIdle { assertEquals(listOf(5, 3, 0, 0, -12), sound.value.bands) }
        text(R.string.eq_reset).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(SoundSettings(replayGain = ReplayGainMode.ALBUM, preventClipping = false,
                equalizer = true), sound.value)
            assertEquals(UserSettings(), fixture.settings.value)
        }
    }

    @Test fun adaptiveSearchHistory() {
        val history = SearchHistory(InstrumentationRegistry.getInstrumentation().targetContext)
        history.clear()
        history.record("Blue")
        history.record("Gold")
        try {
            start()
            tab(R.string.tab_search).performClick()
            awaitText(first.title)
            action(R.string.search_hint).performClick()
            awaitText(label(R.string.recent_searches))
            compose.onNodeWithText(first.title).assertDoesNotExist()
            val a = compose.onNodeWithText("Gold").fetchSemanticsNode().boundsInRoot
            val b = compose.onNodeWithText("Blue").fetchSemanticsNode().boundsInRoot
            if (compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
                assertTrue(b.left > a.left && a.top == b.top)
            } else assertTrue(b.top > a.top && a.left == b.left)
            back()
            awaitText(first.title)
            text(R.string.recent_searches).assertDoesNotExist()
        } finally {
            history.clear()
        }
    }

    @Test fun groupedSearchUsesPlainTextAndReturnsToResults() {
        start()
        tab(R.string.tab_search).performClick()
        action(R.string.search_hint).performTextInput("NoRtH")
        action(R.string.search_hint).performImeAction()
        awaitText(first.album)
        val album = compose.onNodeWithText(first.album)
        val labelText = album.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text]
        assertTrue(labelText.any { it.text == first.album && it.spanStyles.isEmpty() })
        album.performClick()
        awaitText(second.title)
        back()
        awaitText(first.album)
        action(R.string.clear).performClick()
        awaitText(label(R.string.recent_searches))
        compose.onNodeWithText("NoRtH").performClick()
        awaitText(first.album)
        action(R.string.clear).performClick()
        action(R.string.search_hint).performClick()
        action(R.string.search_remove, "NoRtH").performClick()
        compose.onNodeWithText("NoRtH").assertDoesNotExist()
    }

    @Test fun searchGroupLinksAndLocalHistory() {
        start(listOf(first.copy(folder = "Music/Live"), second.copy(folder = "Music/Live")))
        tab(R.string.tab_search).performClick()
        for ((input, group) in listOf("Atlas" to R.string.artists, "Live" to R.string.folders,
            "Ambient" to R.string.genres)) {
            action(R.string.search_hint).performTextInput(input.lowercase())
            action(R.string.search_hint).performImeAction()
            awaitText(label(group))
            val row = compose.onNode(hasText(input) and !hasText(first.title) and !hasText(second.title)
                and hasClickAction() and !hasSetTextAction())
            row.performScrollTo().performClick()
            awaitText(second.title)
            tab(R.string.tab_library).assertIsSelected()
            back()
            awaitText(label(group))
            action(R.string.clear).performClick()
        }
        val history = SearchHistory(InstrumentationRegistry.getInstrumentation().targetContext)
        assertEquals(listOf("ambient", "live", "atlas"), history.entries.take(3))
        awaitText(label(R.string.recent_searches))
        text(R.string.search_clear_all).performClick()
    }

    @Test fun groupedSearchExpandsAndQueuesAllTrackMatches() {
        val songs = List(6) { first.copy(id = TrackId(it + 1L), title = "Atlas $it") }
        start(songs)
        tab(R.string.tab_search).performClick()
        action(R.string.search_hint).performTextInput("atlas")
        awaitText(label(R.string.search_all, 6))
        compose.onNodeWithText(label(R.string.search_all, 6)).performClick()
        text(R.string.search_less).performClick()
        compose.onNodeWithText(songs.first().title).performClick()
        compose.runOnIdle { assertEquals(PlaybackCommand.Start(songs.map { it.id }, 0), fixture.commands.single()) }
        action(R.string.clear).performClick()
        awaitText(label(R.string.recent_searches))
        text(R.string.search_clear_all).performClick()
        text(R.string.recent_searches).assertDoesNotExist()
    }

    @Test fun playerLyricsFollowAndSeek() {
        start()
        compose.runOnIdle { fixture.model.play(music) }
        action(R.string.open_player).performClick()
        action(R.string.track_actions, first.title).performScrollTo().performClick()
        text(R.string.lyrics).performScrollTo().performClick()
        compose.onNodeWithText("Opening cue").assertIsSelected()
        compose.onNodeWithText("Next cue").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Seek(fixture.playbackState.value.queue.current!!, 2000L), fixture.commands.last())
            fixture.playbackState.value = fixture.playbackState.value.copy(positionMs = 2200L)
        }
        compose.onNodeWithText("Next cue").assertIsSelected().assertIsDisplayed()
        compose.onNodeWithTag("lyrics_list").performTouchInput { swipeUp() }
        compose.runOnIdle { fixture.playbackState.value = fixture.playbackState.value.copy(positionMs = 4500L) }
        text(R.string.lyrics_current).performClick()
        compose.onNodeWithText("Line 2").assertIsSelected().assertIsDisplayed()
        action(R.string.lyrics_delay).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.sync_ms, 50)).performScrollTo().performClick()
        text(R.string.apply).performClick()
        compose.runOnIdle { assertEquals(50, fixture.lyricsDelay) }
        compose.onNodeWithText("Line 2").performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Seek(fixture.playbackState.value.queue.current!!, 4050L), fixture.commands.last())
        }
        action(R.string.lyrics_delay).performClick()
        text(R.string.sync_reset).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(0, fixture.lyricsDelay) }
        back()
        action(R.string.queue).assertIsDisplayed()
    }

    @Test fun playerSoundShortcutAndQueueSave() {
        start()
        compose.runOnIdle { fixture.model.play(music) }
        action(R.string.open_player).performClick()
        action(R.string.track_actions, first.title).performScrollTo().performClick()
        text(R.string.sound).performScrollTo().performClick()
        text(R.string.replay_gain).performScrollTo().assertIsDisplayed()
        back()
        action(R.string.queue).performClick()
        action(R.string.queue_options).performClick()
        text(R.string.save_queue).performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("From queue")
        text(R.string.create).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(music.map { it.id }, fixture.playlists.value.single { it.name == "From queue" }.tracks) }
    }

    @Test fun playerRepeatTimerAndBrowse() {
        start()
        compose.runOnIdle { fixture.model.play(music) }
        action(R.string.open_player).performClick()
        action(R.string.repeat).performScrollTo().performClick()
        action(R.string.repeat_all).performClick()
        action(R.string.repeat_one).assertIsSelected().performClick()
        action(R.string.repeat).assertIsNotSelected()
        fun actions() = action(R.string.track_actions, first.title).performScrollTo().performClick()
        actions()
        text(R.string.sleep_timer).performScrollTo().performClick()
        compose.onNodeWithText(label(R.string.timer_minutes, 15)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(PlaybackCommand.SetSleepTimer(15), fixture.commands.last()) }
        compose.runOnIdle { fixture.playbackState.value = fixture.playbackState.value.copy(sleepDeadlineMs = 0L) }
        action(R.string.timer_left, label(R.string.timer_end)).assertIsDisplayed().performClick()
        text(R.string.cancel).assertIsDisplayed().performClick()
        actions()
        compose.onNode(hasText(label(R.string.timer_left, label(R.string.timer_end))) and hasClickAction()).performScrollTo().performClick()
        text(R.string.timer_stop).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.SetSleepTimer(null), fixture.commands.last())
            fixture.playbackState.value = fixture.playbackState.value.copy(sleepDeadlineMs = null)
        }
        actions()
        text(R.string.go_album).performScrollTo().performClick()
        awaitText(second.title)
        tab(R.string.tab_library).assertIsSelected()
        action(R.string.open_player).performClick()
        compose.onNodeWithText(first.artist).performScrollTo().performClick()
        awaitText(second.title)
        tab(R.string.tab_library).assertIsSelected()
    }

    @Test fun folderFavoriteAndPlaylistScope() {
        val nested = second.copy(folder = "Music/Live")
        start(listOf(first, nested))
        tab(R.string.tab_library).performClick()
        text(R.string.folders).performScrollTo().performClick()
        awaitText("Music")
        fun menu() = action(R.string.folder_actions, "Music").performClick()
        menu()
        text(R.string.folder_add).performClick()
        menu()
        text(R.string.folder_remove).performClick()
        menu()
        text(R.string.folder_create).performClick()
        text(R.string.folder_nested).performScrollTo().performClick()
        text(R.string.create).assertIsDisplayed().performClick()
        compose.waitUntil(5000) { fixture.playlists.value.isNotEmpty() }
        assertEquals(listOf(first.id, nested.id), fixture.playlists.value.single().tracks)
        menu()
        text(R.string.folder_create).performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Direct")
        text(R.string.create).assertIsDisplayed().performClick()
        compose.waitUntil(5000) { fixture.playlists.value.size == 2 }
        assertEquals(listOf(first.id), fixture.playlists.value.last().tracks)
    }

    @Test fun playlistFileRoundTrip() {
        val songs = listOf(first.copy(fileName = "First.mp3"), second.copy(fileName = "Вітер.flac"))
        start(songs)
        tab(R.string.tab_collection).performClick()
        action(R.string.playlist_import).assertIsDisplayed()
        val resolver = compose.activity.contentResolver
        val files = fixture.model.collection.playlistFiles
        val playlist = Playlist(PlaylistId(12), "Тест", listOf(second.id, first.id))
        for (ext in listOf("m3u", "m3u8")) {
            val uri = requireNotNull(resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                android.content.ContentValues().apply {
                    put("_display_name", "Jupiter-" + java.util.UUID.randomUUID() + "." + ext)
                    put("mime_type", "application/octet-stream")
                    put("is_pending", 1)
                }))
            try {
                compose.runOnIdle { files.write(resolver, uri, playlist) }
                compose.waitUntil(5000) { !files.busy.value }
                compose.runOnIdle { files.read(resolver, uri) }
                compose.waitUntil(5000) { files.preview.value != null }
                assertEquals(playlist.tracks, files.preview.value!!.tracks)
                compose.onNodeWithText(compose.activity.getString(R.string.playlist_matches, 2, 0))
                    .performScrollTo().assertIsDisplayed()
                if (ext == "m3u") text(R.string.cancel).performClick() else text(R.string.create).performClick()
            } finally {
                resolver.delete(uri, null, null)
            }
        }
        compose.waitUntil(5000) { fixture.playlists.value.any { it.name == playlist.name && it.tracks == playlist.tracks } }
        compose.onNodeWithText(playlist.name).performScrollTo().performClick()
        action(R.string.playlist_actions).performClick()
        text(R.string.playlist_export).performScrollTo().performClick()
        compose.onNodeWithText("M3U8").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("M3U").performScrollTo().assertIsDisplayed()
    }

    @Test fun playlistBulkAddDragDuplicateAndRemove() {
        fixture.playlists.value = listOf(Playlist(PlaylistId(11), "Road", listOf(first.id)))
        start()
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performClick()
        awaitText(first.title)
        compose.onNodeWithText(first.title).performTouchInput { longClick() }
        compose.onNodeWithText(second.title).performClick()
        action(R.string.add_to_playlist).performClick()
        compose.onNodeWithText("Road").performClick()
        compose.waitUntil(6000) { fixture.playlists.value.single().tracks == music.map { it.id } }
        tab(R.string.tab_collection).performClick()
        compose.onNodeWithText("Road").performClick()
        awaitText(first.title)
        action(R.string.playlist_grip, first.title).performScrollTo().performTouchInput {
            down(center)
            repeat(8) { moveBy(center.copy(x = 0f, y = 10.dp.toPx())) }
            up()
        }
        val order = listOf(second.id, first.id)
        compose.waitUntil(6000) { fixture.playlists.value.single().tracks == order }
        action(R.string.playlist_actions).performClick()
        text(R.string.duplicate_playlist).performClick()
        text(R.string.create).performClick()
        compose.waitUntil(6000) { fixture.playlists.value.size == 2 }
        compose.onNodeWithText(second.title).performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText(first.title).performScrollTo().performClick()
        text(R.string.remove_from_playlist).assertIsDisplayed().performClick()
        compose.waitUntil(6000) { fixture.playlists.value.first().tracks.isEmpty() }
        assertEquals(order, fixture.playlists.value.last().tracks)
    }

    @Test fun collectionSearchAndAddTracks() {
        val list = Playlist(PlaylistId(11), "Road", listOf(first.id))
        fixture.playlists.value = listOf(list, Playlist(PlaylistId(12), "Other", emptyList()))
        start()
        tab(R.string.tab_collection).performClick()
        action(R.string.collection_search).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("roa")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Other").assertDoesNotExist()
        awaitText("Road")
        compose.onNodeWithText("Road").performClick()
        action(R.string.browse_select_tracks).performScrollTo().performClick()
        text(R.string.remove_from_playlist).assertIsDisplayed()
        action(R.string.cancel).performClick()
        action(R.string.collection_add_tracks).performScrollTo().performClick()
        compose.onNode(hasText(second.title) and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText(label(R.string.collection_add_count, 1)).performClick()
        compose.waitUntil(6000) { fixture.playlists.value.first { it.id == list.id }.tracks == music.map { it.id } }
    }

    @Test fun playlistMoveRemoveAndUndoPreserveOrder() {
        val playlist = Playlist(PlaylistId(11), "Road", music.map { it.id })
        fixture.playlists.value = listOf(playlist)
        start()
        tab(R.string.tab_collection).performClick()
        awaitText(playlist.name)
        compose.onNodeWithText(playlist.name).performClick()
        awaitText(first.title)
        action(R.string.playlist_grip, first.title).performScrollTo().performClick()
        text(R.string.queue_down_label).performClick()
        val reversed = playlist.tracks.reversed()
        compose.waitUntil(6000) { fixture.playlists.value.single().tracks == reversed }
        action(R.string.track_actions, second.title).performScrollTo().performClick()
        text(R.string.remove_from_playlist).performScrollTo().performClick()
        awaitText(label(R.string.queue_undo))
        assertEquals(listOf(first.id), fixture.playlists.value.single().tracks)
        text(R.string.queue_undo).performClick()
        compose.waitUntil(6000) { fixture.playlists.value.single().tracks == reversed }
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
        compose.waitUntil(6000) { fixture.model.home.shelves.value.recent.isNotEmpty() }
        val feed = compose.onNode(hasScrollToIndexAction() and
            !hasAnyAncestor(hasScrollToIndexAction()))
        feed.performScrollToIndex(0)
        awaitText(label(R.string.recently_played))
        feed.performScrollToNode(hasContentDescription(label(R.string.track_actions, "Track 5")))
        action(R.string.track_actions, "Track 5").assertIsDisplayed()
        action(R.string.open_player).assertIsDisplayed().performClick()
        text(R.string.playing).assertIsDisplayed()
        back()
        action(R.string.track_actions, "Track 5").assertIsDisplayed()
        val homePlayer = action(R.string.open_player).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        if (homePlayer.width > homePlayer.height * 2) {
            tab(R.string.tab_collection).performClick()
            assertEquals(homePlayer, action(R.string.open_player).fetchSemanticsNode().boundsInRoot)
            tab(R.string.tab_for_you).performClick()
            feed.performScrollToIndex(0)
            compose.waitForIdle()
            val cover = action(R.string.open_player).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(cover.bottom < homePlayer.top)
        }
    }

    @Test fun playerCoverAndSeekStayFixedWhenTitleWraps() {
        val songs = listOf(first, second.copy(title = "A very long title that wraps onto the second line ".repeat(3)))
        start(songs)
        compose.runOnIdle { fixture.model.play(songs) }
        action(R.string.open_player).performClick()
        for (spectrum in listOf(true, false)) {
            compose.runOnIdle {
                fixture.settings.value = fixture.settings.value.copy(visualizationEnabled = spectrum)
                fixture.model.play(songs, 0)
            }
            val cover = action(R.string.album_art).fetchSemanticsNode().boundsInRoot
            val seek = action(R.string.seek).fetchSemanticsNode().boundsInRoot
            compose.runOnIdle { fixture.model.play(songs, 1) }
            awaitText(songs.last().title)
            assertEquals(cover, action(R.string.album_art).fetchSemanticsNode().boundsInRoot)
            assertEquals(seek, action(R.string.seek).fetchSemanticsNode().boundsInRoot)
        }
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
            first.copy(id = TrackId(i + 1L), title = title, album = "Vol. ${i + 1}", artist = artists[i % artists.size],
                genre = listOf("Ambient", "Electronic", "Indie", "Jazz")[i % 4],
                durationMs = 244000, fileName = "$title.flac", year = if (i % 3 == 0) 0 else 2025 - i,
                trackNumber = if (i % 2 == 0) 0 else i + 1)
        }
        // Fallback samples exported by MusicArtworkTest on the Pixel.
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val fallbackCovers = List(2) { assets.open("orbit$it.png").use { stream -> stream.readBytes() } }
        fixture.covers = songs.associate { track ->
            val id = track.id.value.toInt()
            track.id to when (id) {
                1 -> fallbackCovers[0]
                4, 10 -> fallbackCovers[1]
                else -> sampleCover(id)
            }
        }
        fixture.favorites.value = songs.take(4).map { it.id }
        fixture.playlists.value = listOf(
            Playlist(PlaylistId(11), "Night drive", listOf(2, 4, 5, 6, 7).map { songs[it].id }),
            Playlist(PlaylistId(12), "Slow mornings", listOf(1, 3, 7, 8).map { songs[it].id }),
            Playlist(PlaylistId(13), "Focus", listOf(5, 6, 9, 8, 4, 1).map { songs[it].id }),
        )
        start(songs)
        compose.runOnIdle {
            fixture.statistics.value = songs.take(7).mapIndexed { index, song ->
                TrackStats(song.id, System.currentTimeMillis() - index * 90000000L,
                    29L - index * 3, 26L - index * 3, (26L - index * 3) * 184000L)
            }
            fixture.model.play(songs)
            if (export) fixture.model.playback.send(PlaybackCommand.ToggleRepeat)
            fixture.playbackState.value = fixture.playbackState.value.copy(positionMs = 83000)
        }
        fun capture(name: String, dialog: Boolean = false) {
            if (!export) return
            if (compose.mainClock.autoAdvance) compose.waitForIdle()
            Thread.sleep(750)
            val image = (if (dialog) compose.onNode(isDialog()) else compose.onRoot()).captureToImage().asAndroidBitmap()
            val dir = InstrumentationRegistry.getInstrumentation().targetContext.filesDir
            java.io.File(dir, "$name.png").outputStream().use {
                check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        capture("home")
        if (export) {
            action(R.string.listening_statistics).performClick()
            awaitText(label(R.string.stat_time))
            text(R.string.stat_week).performClick()
            capture("statistics")
            text(R.string.stat_rankings).performClick()
            capture("rankings")
            back()
            compose.waitForIdle()
        }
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
        if (export) {
            val prefs = fixture.settings.value
            fixture.settings.value = prefs.copy(lightTheme = true, accent = -1)
            capture("queue-white")
            fixture.settings.value = prefs
        }
        back()
        back()
        action(R.string.settings).performClick()
        capture("settings")
        if (export) {
            text(R.string.sound).performScrollTo().performClick()
            text(R.string.gain_track).performScrollTo().performClick()
            text(R.string.equalizer).performScrollTo().performClick()
            tab(R.string.eq_vocals).performScrollTo().performClick()
            text(R.string.sound_local_only).performScrollTo()
            capture("sound")
            returnToSettingsIfNeeded()
            text(R.string.language).performScrollTo().performClick()
            capture("language")
            back()
            text(R.string.playback_settings).performScrollTo().performClick()
            capture("playback")
            returnToSettingsIfNeeded()
            text(R.string.music_library).performScrollTo().performClick()
            capture("scan")
            back()
            text(R.string.maintenance).performScrollTo().performClick()
            text(R.string.maintenance_tags).performClick()
            capture("maintenance")
            back()
            text(R.string.backup_title).performScrollTo().performClick()
            capture("backup")
            back()
        }
        text(R.string.appearance).performScrollTo().performClick()
        control(R.string.light).performScrollTo().performClick()
        capture("appearance")
        back()
        back()
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performClick()
        capture("library")
        if (export) {
            text(R.string.albums).performClick()
            capture("albums")
            text(R.string.artists).performClick()
            capture("artists")
            tab(R.string.tab_search).performClick()
            compose.runOnIdle { fixture.model.search.setQuery("Vela") }
            awaitText(label(R.string.artists))
            capture("search")
            tab(R.string.tab_collection).performClick()
            capture("collection")
            text(R.string.favorites).performScrollTo().performClick()
            capture("favorites")
            back()
            tab(R.string.tab_library).performClick()
            text(R.string.tracks).performClick()
            action(R.string.open_player).performClick()
            val song = songs.first()
            fixture.sampleLyrics = Lyrics(listOf(
                "City lights in the rearview", "Windows down, the air is blue",
                "Every turn along the coastline", "Takes me somewhere new",
                "On the edge of summer", "We let the daylight go",
                "One more mile together", "In the afterglow",
                "All the houses on the hillside", "Light their windows one by one",
                "The last train crosses over", "And the tide comes in",
            ).mapIndexed { i, line -> LyricLine(60_000L + i * 4_000, line) })
            action(R.string.track_actions, song.title).performScrollTo().performClick()
            text(R.string.lyrics).performScrollTo().performClick()
            awaitText("We let the daylight go")
            capture("lyrics")
            back()
            action(R.string.track_actions, song.title).performScrollTo().performClick()
            text(R.string.tags_edit).performScrollTo().performClick()
            capture("tags", dialog = true)
        }
    }

    @Test fun librarySearchSortAndMultiSelect() {
        start()
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performClick()
        action(R.string.library_search).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Aval")
        compose.onNode(hasSetTextAction()).performImeAction()
        action(R.string.clear_search).performClick()
        awaitText(second.title)
        action(R.string.library_sort).performClick()
        text(R.string.sort_descending).performClick()
        text(R.string.apply).performClick()
        text(R.string.artists).performClick()
        text(R.string.tracks).performClick()
        action(R.string.library_sort).performClick()
        text(R.string.sort_descending).assertIsSelected()
        text(R.string.sort_ascending).performClick()
        text(R.string.apply).performClick()
        awaitText(first.title)
        compose.onNodeWithText(first.title).performTouchInput { longClick() }
        compose.onNodeWithText(second.title).performClick()
        action(R.string.play_selected).performClick()
        compose.runOnIdle { assertEquals(PlaybackCommand.Start(music.map { it.id }, 0), fixture.commands.single()) }
    }

    @Test fun libraryFastScrollAndBulkAppend() {
        val songs = (1..100).map { first.copy(id = TrackId(it.toLong()), title = "Track $it") }
        start(songs)
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performClick()
        awaitText("Track 1")
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).performSemanticsAction(SemanticsActions.SetProgress) { it(85f) }
        awaitText("Track 85")
        compose.onNodeWithText("Track 85").performTouchInput { longClick() }
        compose.onNodeWithText("Track 86").performClick()
        action(R.string.append_selected).performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.AppendAll(listOf(TrackId(85), TrackId(86))), fixture.commands.single())
        }
    }

    @Test fun libraryAlbumsAndRefresh() {
        start()
        tab(R.string.tab_library).performClick()
        text(R.string.albums).performClick()
        awaitText(first.album)
        compose.onNode(hasText(first.album) and hasClickAction()).performClick()
        awaitText(second.title)
        back()
        text(R.string.tracks).performClick()
        awaitText(first.title)
        compose.onNode(hasScrollToIndexAction()).performTouchInput {
            swipe(center.copy(y = 10f), center.copy(y = height * .98f), 450)
        }
        compose.waitUntil(5000) { fixture.starts == 1 }
        compose.runOnIdle { fixture.state.value = ScanState.Complete(2, 0) }
        awaitText(label(R.string.scan_done))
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
        action(R.string.library_search).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Aval")
        compose.onNode(hasSetTextAction()).performImeAction()
        awaitText(first.title)
        compose.onNodeWithText(second.title).assertDoesNotExist()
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
        compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Song 1"))).performScrollToIndex(22)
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
        val handle = action(R.string.queue_handle, second.title)
        compose.mainClock.autoAdvance = false
        handle.performTouchInput { down(center) }
        handle.performTouchInput {
            repeat(7) { moveBy(center.copy(x = 0f, y = -10.dp.toPx())) }
            up()
        }
        compose.mainClock.autoAdvance = true
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Move(original.order.last(), 0, original.revision), fixture.commands.last())
            assertEquals(1, fixture.commands.count { it is PlaybackCommand.Move })
        }
    }

    @Test fun queueSwipeUndoAndReturnToCurrent() {
        fixture.settings.value = UserSettings(lightTheme = true, accent = -1)
        val tracks = (1L..60L).map { first.copy(id = TrackId(it), title = "Song $it") }
        start(tracks)
        compose.runOnIdle { fixture.model.play(tracks, 25) }
        action(R.string.open_player).performClick()
        action(R.string.queue).performClick()
        val original = compose.runOnIdle { fixture.playbackState.value.queue }
        compose.onNode(hasText("Song 26") and isSelected()).assertIsDisplayed()
        compose.onNodeWithText("Song 27").performTouchInput { swipeLeft() }
        text(R.string.queue_undo).performClick()
        compose.runOnIdle { assertEquals(original.order, fixture.playbackState.value.queue.order) }
        val list = compose.onNode(hasScrollToIndexAction())
        list.performTouchInput { swipeUp() }
        list.performScrollToIndex(45)
        action(R.string.queue_handle, "Song 46").assertIsDisplayed()
        compose.runOnIdle { fixture.model.playback.send(PlaybackCommand.Select(original.order[4])) }
        action(R.string.queue_handle, "Song 46").assertIsDisplayed()
        text(R.string.queue_return).performClick()
        action(R.string.queue_handle, "Song 5").assertIsDisplayed()
        compose.runOnIdle { fixture.model.playback.send(PlaybackCommand.Select(original.order[52])) }
        action(R.string.queue_handle, "Song 53").assertIsDisplayed()
    }

    @Test fun narrowLightPlayerQueueIsVisibleWithoutScrolling() {
        fixture.settings.value = UserSettings(lightTheme = true)
        fixture.tracks.value = music
        fixture.folders.value = listOf(ScanRoot(ScanRootId("folder"), "Music", true))
        compose.setContent { Box(Modifier.size(320.dp, 568.dp)) { JupiterRoot(fixture.model) } }
        awaitText(label(R.string.recently_added))
        tab(R.string.tab_library).performClick()
        text(R.string.tracks).performScrollTo().performClick()
        awaitText(first.title)
        compose.onNodeWithText(first.title).performClick()
        action(R.string.open_player).performClick()
        action(R.string.queue).assertIsDisplayed().performClick()
        action(R.string.queue_options).assertIsDisplayed()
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
        compose.onNode(hasText(first.artist) and !hasText(first.title) and !hasText(second.title) and hasClickAction()).performClick()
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
            val current = action(R.string.queue_handle, "Song 40").fetchSemanticsNode().boundsInRoot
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
        text(R.string.append).performScrollTo().performClick()
        action(R.string.open_player).performClick()
        action(R.string.queue).assertIsDisplayed().performClick()
        val original = compose.runOnIdle { fixture.playbackState.value.queue }
        assertEquals(3, original.order.size)
        compose.onAllNodesWithContentDescription(label(R.string.queue_handle, first.title))[1].performClick()
        action(R.string.move_up, first.title).performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Move(original.order.last(), 1, original.revision), fixture.commands.last())
        }
        compose.onAllNodes(hasText(first.title) and hasAnyAncestor(hasScrollToIndexAction()))[1].performClick()
        compose.runOnIdle { assertEquals(PlaybackCommand.Select(original.order.last()), fixture.commands.last()) }
        compose.onAllNodesWithContentDescription(label(R.string.queue_handle, first.title))[0].performClick()
        action(R.string.remove_from_queue, first.title).performClick()
        compose.runOnIdle {
            assertEquals(PlaybackCommand.Remove(original.order.first(), original.revision + 1), fixture.commands.last())
        }
        text(R.string.queue_undo).performClick()
        compose.runOnIdle {
            assertEquals(original.order.first(), fixture.playbackState.value.queue.order.first())
            assertEquals(original.order.last(), fixture.playbackState.value.queue.current)
        }
        action(R.string.queue_options).performClick()
        text(R.string.clear).performClick()
        text(R.string.queue_clear_title).assertIsDisplayed()
        text(R.string.cancel).performClick()
        action(R.string.queue_options).performClick()
        text(R.string.clear).performClick()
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
        text(R.string.track_info).performScrollTo().performClick()
        compose.onNode(hasText(second.album) and hasAnyAncestor(isDialog())).assertExists()
        text(R.string.close).performClick()
        action(R.string.track_actions, second.title).performClick()
        text(R.string.add_to_playlist).performScrollTo().performClick()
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

    @Test fun seekPreviewFollowsThumbAndStaysInsidePlayer() {
        start()
        compose.runOnIdle { fixture.model.play(music) }
        action(R.string.open_player).performClick()
        val bar = action(R.string.seek).performScrollTo()
        val bounds = bar.fetchSemanticsNode().boundsInRoot
        val preview = compose.onNodeWithTag("seek_preview")
        preview.assertDoesNotExist()
        bar.performTouchInput { down(center); moveTo(centerRight); moveTo(center.copy(x = width + 32.dp.toPx())) }
        preview.assertTextEquals("2:00")
        val end = preview.fetchSemanticsNode().boundsInRoot
        assertEquals(bounds.right, end.right, 2f)
        assertTrue(end.bottom < bounds.center.y)
        bar.performTouchInput { moveTo(center) }
        val progress = bar.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo].current
        assertTrue(progress in 0.45f..0.55f)
        preview.assertTextEquals(timeLabel(Math.round(progress * first.durationMs).toLong()))
        val radius = with(compose.density) { 8.dp.toPx() }
        val thumb = bounds.left + radius + (bounds.width - radius * 2) * progress
        assertEquals(thumb, preview.fetchSemanticsNode().boundsInRoot.center.x, 2f)
        bar.performTouchInput { moveTo(centerLeft) }
        preview.assertTextEquals("0:00")
        assertEquals(bounds.left, preview.fetchSemanticsNode().boundsInRoot.left, 2f)
        assertEquals(bounds, bar.fetchSemanticsNode().boundsInRoot)
        bar.performTouchInput { up() }
        preview.assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, fixture.commands.count { it is PlaybackCommand.Seek }) }
        compose.runOnIdle {
            fixture.playbackState.value = fixture.playbackState.value.copy(positionMs = 90_000L)
        }
        val range = androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo
        assertEquals(.75f, bar.fetchSemanticsNode().config[range].current, .001f)
        bar.performTouchInput { click(center) }
        compose.runOnIdle { assertTrue(fixture.playbackState.value.positionMs in 59_000L..61_000L) }
    }

    @Test
    fun spectrumOffKeepsCoverHighAndTransportReachable() {
        fixture.tracks.value = music
        fixture.settings.value = fixture.settings.value.copy(visualizationEnabled = false)
        fixture.model.play(music)
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f)
            ) {
                Box(Modifier.size(380.dp, 740.dp)) { PlayerScreen(fixture.model, {}, { _, _ -> }, {}) }
            }
        }
        val art = action(R.string.album_art).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val play = action(R.string.pause).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val top = compose.onRoot().fetchSemanticsNode().boundsInRoot.top
        assertTrue(art.top - top < 72f)
        assertTrue(play.bottom - top in 670f..740f)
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
                Box(Modifier.size(740.dp, 360.dp)) { PlayerScreen(fixture.model, {}, { _, _ -> }, {}) }
            }
        }
        val cover = action(R.string.album_art).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val transport = action(R.string.pause).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(transport.left > cover.right)
        val bottom = compose.onRoot().fetchSemanticsNode().boundsInRoot.top + 360f
        assertTrue(bottom - cover.bottom >= 12f)
        compose.runOnIdle { fixture.settings.value = fixture.settings.value.copy(visualizationEnabled = false) }
        val off = action(R.string.album_art).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(bottom - off.bottom >= 12f)
        action(R.string.seek).assertIsDisplayed()
        action(R.string.pause).assertIsDisplayed()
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
    fun gravityPlaygroundOpensOnFifthTapAndCloses() {
        start()
        action(R.string.settings).performClick()
        text(R.string.about).performScrollTo().performClick()
        val planet = compose.onNodeWithContentDescription("Jupiter")
        planet.performScrollTo().performClick()
        compose.onNodeWithTag("gravity").assertDoesNotExist()
        repeat(3) { planet.performClick() }
        compose.onNodeWithTag("gravity").assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        try {
            planet.performClick()
            compose.mainClock.advanceTimeBy(500)
            val scene = compose.onNodeWithTag("gravity").assertIsDisplayed()
            fun capture(name: String) {
                if (InstrumentationRegistry.getArguments().getString("gravityCapture") != "true") return
                val image = scene.captureToImage().asAndroidBitmap()
                val dir = InstrumentationRegistry.getInstrumentation().targetContext.filesDir
                java.io.File(dir, "$name.png").outputStream().use {
                    check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                }
            }
            compose.mainClock.advanceTimeBy(1100)
            capture("orbit")
            scene.performTouchInput { doubleClick(center) }
            compose.mainClock.advanceTimeBy(32)
            scene.performTouchInput {
                val point = androidx.compose.ui.geometry.Offset(center.x + minOf(width, height) * .22f, center.y)
                down(point)
                moveBy(androidx.compose.ui.geometry.Offset(0f, 15.dp.toPx()))
            }
            compose.mainClock.advanceTimeBy(48)
            text(R.string.moon_io).assertIsDisplayed()
            scene.performTouchInput {
                moveBy(androidx.compose.ui.geometry.Offset(0f, 30.dp.toPx()))
                up()
            }
            compose.mainClock.advanceTimeBy(48)
            text(R.string.gravity_drag).assertIsDisplayed()
            compose.mainClock.advanceTimeBy(5600)
            action(R.string.close).assertDoesNotExist()
            scene.performTouchInput { click(center) }
            compose.mainClock.advanceTimeBy(100)
            text(R.string.gravity_drag).assertDoesNotExist()
            text(R.string.fact_jupiter).assertIsDisplayed()
            compose.mainClock.advanceTimeBy(400)
            text(R.string.gravity_title).assertDoesNotExist()
            Thread.sleep(350) // Let the platform double-tap window expire.
            scene.performTouchInput { doubleClick(center) }
            compose.mainClock.advanceTimeBy(32)
            scene.performTouchInput {
                click(androidx.compose.ui.geometry.Offset(center.x + minOf(width, height) * .22f, center.y))
            }
            compose.mainClock.advanceTimeBy(100)
            text(R.string.fact_io).assertIsDisplayed()
            capture("fact")
            scene.performTouchInput { advanceEventTime(400); click(center) }
            compose.mainClock.advanceTimeBy(100)
            text(R.string.fact_jupiter).assertIsDisplayed()
            compose.mainClock.advanceTimeBy(32000)
            capture("sky")
            for (foot in 0..1) {
                scene.performTouchInput {
                    val map = HiddenSky(androidx.compose.ui.geometry.Size(width.toFloat(), height.toFloat()))
                    advanceEventTime(500)
                    click(if (foot == 0) map.nu else map.tenTauri)
                }
                compose.mainClock.advanceTimeBy(400)
                text(R.string.fact_taurus).assertIsDisplayed()
            }
            scene.performTouchInput {
                val map = HiddenSky(androidx.compose.ui.geometry.Size(width.toFloat(), height.toFloat()))
                advanceEventTime(500)
                click(map.elnath)
            }
            compose.mainClock.advanceTimeBy(400)
            text(R.string.fact_taurus).assertIsDisplayed()
            scene.performTouchInput {
                advanceEventTime(500)
                click(HiddenSky(androidx.compose.ui.geometry.Size(width.toFloat(), height.toFloat())).aldebaran)
            }
            compose.mainClock.advanceTimeBy(400)
            text(R.string.fact_aldebaran).assertIsDisplayed()
            scene.performTouchInput {
                advanceEventTime(500)
                click(HiddenSky(androidx.compose.ui.geometry.Size(width.toFloat(), height.toFloat())).pleiades)
            }
            compose.mainClock.advanceTimeBy(400)
            text(R.string.fact_pleiades).assertIsDisplayed()
            scene.performTouchInput {
                advanceEventTime(500)
                down(HiddenSky(androidx.compose.ui.geometry.Size(width.toFloat(), height.toFloat())).pleiades)
            }
            compose.mainClock.advanceTimeBy(1200)
            scene.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(100)
            text(R.string.sky_dedication).assertIsDisplayed()
            text(R.string.gravity_title).assertDoesNotExist()
            scene.performTouchInput { advanceEventTime(500); click(center) }
            compose.mainClock.advanceTimeBy(800)
            text(R.string.fact_jupiter).assertIsDisplayed()
            text(R.string.gravity_title).assertDoesNotExist()
            scene.performTouchInput {
                advanceEventTime(500)
                click(androidx.compose.ui.geometry.Offset(width * .07f, height * .89f))
            }
            compose.mainClock.advanceTimeBy(400)
            text(R.string.gravity_title).assertIsDisplayed()
            action(R.string.close).performClick()
            compose.mainClock.advanceTimeBy(300)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithTag("gravity").assertDoesNotExist()
        planet.assertIsDisplayed()
    }

    @Test
    fun aboutReplayMovesOnlyMoons() {
        start()
        action(R.string.settings).performClick()
        text(R.string.about).performScrollTo().performClick()
        val planet = compose.onNodeWithContentDescription("Jupiter").assertIsDisplayed()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            fun frame() = planet.captureToImage().asAndroidBitmap()
            val resting = frame()
            planet.performClick()
            compose.mainClock.advanceTimeBy(144)
            val moving = frame()
            val edge = resting.width
            var changed = 0
            for (y in 0 until edge) for (x in 0 until edge) {
                if (resting.getPixel(x, y) == moving.getPixel(x, y)) continue
                val dx = x - edge / 2
                val dy = y - edge / 2
                check(dx * dx + dy * dy > edge * edge * 0.33f * 0.33f) { "Planet moved at ($x, $y)" }
                changed++
            }
            check(changed > 0) { "Moons did not move" }
            compose.mainClock.advanceTimeBy(800)
            check(resting.sameAs(frame())) { "Moons did not return to their launcher positions" }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun aboutShowsAuthorAndReturnsToSettings() {
        start()
        action(R.string.settings).performClick()
        text(R.string.about).performScrollTo().performClick()
        val planet = compose.onNodeWithContentDescription("Jupiter").assertIsDisplayed()
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("screenshots") == "true") {
            args.getString("additionalTestOutputDir")?.let { dir ->
                val icon = planet.captureToImage().asAndroidBitmap()
                java.io.File(dir, "about-icon.png").outputStream().use {
                    check(icon.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                }
            }
        }
        compose.onNodeWithText("Yurii Pasternak").performScrollTo().assertIsDisplayed()
        text(R.string.about_github).performScrollTo().assertIsDisplayed()
        text(R.string.about_news).performScrollTo().assertIsDisplayed()
        text(R.string.about_licenses).performScrollTo().performClick()
        text(R.string.close).assertIsDisplayed().performClick()
        back()
        text(R.string.about).performScrollTo().assertIsDisplayed()
    }

    @Test fun languageIsSeparateAndAppearanceResetIsScoped() {
        val initial = UserSettings(visualizationEnabled = false)
        fixture.settings.value = initial
        start()
        action(R.string.settings).performClick()
        text(R.string.language).performScrollTo().performClick()
        control(R.string.language_system).performScrollTo().assertIsDisplayed()
        back()
        text(R.string.appearance).performScrollTo().performClick()
        control(R.string.theme_system).performScrollTo().performClick().assertIsSelected()
        text(R.string.custom_color).performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("#5293CC")
        text(R.string.apply).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(0xFF5293CC.toInt(), fixture.settings.value.accent) }
        // The platform IME can still be resizing the activity after the color dialog closes.
        val reset = text(R.string.reset_appearance)
        compose.waitUntil(3000) { reset.performScrollTo().isDisplayed() }
        reset.assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(initial, fixture.settings.value) }
        control(R.string.dark).performScrollTo().assertIsSelected()
    }

    @Test
    fun bluetoothTimingFollowsActiveRoute() {
        start()
        action(R.string.settings).performClick()
        text(R.string.bluetooth_sync).assertDoesNotExist()
        compose.runOnIdle { fixture.sync.value = com.yp.jupiter.core.BluetoothSync("a", "Test headphones", 0) }
        text(R.string.bluetooth_sync).performScrollTo().performClick()
        val plus = compose.onNodeWithText(compose.activity.getString(R.string.sync_ms, 1))
        action(R.string.bluetooth_sync).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(137f) }
        plus.performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(138, fixture.previewMs)
            assertEquals(0, fixture.sync.value?.offsetMs)
        }
        text(R.string.cancel).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(null, fixture.previewMs) }
        text(R.string.bluetooth_sync).performClick()
        action(R.string.bluetooth_sync).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(137f) }
        text(R.string.apply).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(137, fixture.sync.value?.offsetMs) }
        text(R.string.bluetooth_sync).performClick()
        text(R.string.sync_reset).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(0, fixture.sync.value?.offsetMs)
            fixture.sync.value = null
        }
        text(R.string.bluetooth_sync).assertDoesNotExist()
    }

    @Test
    fun visualizationSwitchSurvivesReopeningSettings() {
        start()
        action(R.string.settings).performClick()
        text(R.string.visualization).performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertFalse(fixture.settings.value.visualizationEnabled)
        }
        back()
        action(R.string.settings).performClick()
        text(R.string.visualization).performScrollTo().assertIsDisplayed().assertIsOff().performClick()
        compose.runOnIdle { assertEquals(UserSettings(), fixture.settings.value) }
    }

    @Test
    fun themeAccentAndRealCrossfadePreferencesRemainIndependent() {
        start()
        action(R.string.settings).performClick()
        text(R.string.playback_settings).performClick()
        action(R.string.duration).performSemanticsAction(SemanticsActions.SetProgress) { it(12f) }
        control(R.string.gapless).performScrollTo().assertIsNotEnabled().assertIsOff()
        control(R.string.crossfade).performScrollTo().performClick()
        control(R.string.gapless).performScrollTo().assertIsEnabled().assertIsOn().performClick()
        action(R.string.duration).assertDoesNotExist()
        returnToSettingsIfNeeded()
        text(R.string.appearance).performScrollTo().performClick()
        control(R.string.light).performScrollTo().performClick()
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
