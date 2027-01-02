package com.yp.jupiter.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.ScanState
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.Header
import com.yp.jupiter.ui.designsystem.components.LocalFeedback
import com.yp.jupiter.ui.designsystem.components.SettingsCard
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.JupiterTheme
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.feature.about.AboutScreen
import com.yp.jupiter.ui.feature.backup.BackupScreen
import com.yp.jupiter.ui.feature.challenges.ChallengesScreen
import com.yp.jupiter.ui.feature.collection.CollectionScreen
import com.yp.jupiter.ui.feature.collection.PlaylistMenu
import com.yp.jupiter.ui.feature.collection.PlaylistScreen
import com.yp.jupiter.ui.feature.collection.SmartMix
import com.yp.jupiter.ui.feature.collection.playlistTitle
import com.yp.jupiter.ui.feature.home.HomeScreen
import com.yp.jupiter.ui.feature.home.Shelf
import com.yp.jupiter.ui.feature.home.ShelfScreen
import com.yp.jupiter.ui.feature.library.Category
import com.yp.jupiter.ui.feature.library.LibraryScreen
import com.yp.jupiter.ui.feature.library.groupId
import com.yp.jupiter.ui.feature.lyrics.LyricsScreen
import com.yp.jupiter.ui.feature.maintenance.MaintenanceScreen
import com.yp.jupiter.ui.feature.player.PlayerScreen
import com.yp.jupiter.ui.feature.player.PlayerTimer
import com.yp.jupiter.ui.feature.queue.QueueScreen
import com.yp.jupiter.ui.feature.queue.QueueTools
import com.yp.jupiter.ui.feature.scan.EmptyLibrary
import com.yp.jupiter.ui.feature.scan.ObserveAudioAccess
import com.yp.jupiter.ui.feature.scan.RecoveryDialog
import com.yp.jupiter.ui.feature.scan.ScanScreen
import com.yp.jupiter.ui.feature.search.SearchField
import com.yp.jupiter.ui.feature.search.SearchHistory
import com.yp.jupiter.ui.feature.search.SearchScreen
import com.yp.jupiter.ui.feature.settings.AppearanceSettings
import com.yp.jupiter.ui.feature.settings.LanguagePicker
import com.yp.jupiter.ui.feature.settings.LocalSystemTheme
import com.yp.jupiter.ui.feature.settings.PlaybackSettings
import com.yp.jupiter.ui.feature.settings.RememberScanTime
import com.yp.jupiter.ui.feature.settings.SettingsScreen
import com.yp.jupiter.ui.feature.settings.SoundOptions
import com.yp.jupiter.ui.feature.settings.rememberSystemTheme
import com.yp.jupiter.ui.shared.MiniPlayer

@Composable
fun JupiterRoot(model: MobileModel, output: @Composable () -> Unit = {}) {
    val settings by model.preferences.settings.collectAsStateWithLifecycle()
    val followSystem = rememberSystemTheme()
    val activity = LocalActivity.current
    LaunchedEffect(model, activity) {
        model.preferences.backups.restored.collect { (follow, recreate) ->
            followSystem.value = follow
            if (recreate) activity?.recreate()
        }
    }
    val dark = if (followSystem.value) androidx.compose.foundation.isSystemInDarkTheme() else !settings.lightTheme
    RememberScanTime(model)
    val window = LocalActivity.current?.window
    SideEffect {
        if (window != null) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    JupiterTheme(dark = dark, accent = Color(settings.accent)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalSystemTheme provides followSystem) { JupiterNavigation(model, output) }
            RecoveryDialog(model)
        }
    }
}

@Composable
private fun JupiterNavigation(model: MobileModel, output: @Composable () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.ForYou) }
    // Each tab owns its last detail. Temporary screens sit above that history.
    var details by rememberSaveable { mutableStateOf(emptyList<Tab>()) }
    var overlay by rememberSaveable { mutableStateOf<Entry?>(null) }
    var playerOrigin by rememberSaveable { mutableStateOf<Entry?>(null) }
    val detail = if (tab !in details) null else when (tab) {
        Tab.ForYou -> Entry.Shelf
        Tab.Library -> Entry.Group
        Tab.Collection -> Entry.Playlist
        Tab.Search -> null
    }
    val entry = overlay ?: detail
    var fromPlayer by rememberSaveable { mutableStateOf(false) }
    var settingsOrigin by rememberSaveable { mutableStateOf<Entry?>(null) }
    var category by rememberSaveable { mutableStateOf(Category.Artists) }
    var groupKey by rememberSaveable { mutableStateOf("") }
    var searchDestination by rememberSaveable { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val history = remember(context) { SearchHistory(context) }
    var shelf by rememberSaveable { mutableStateOf(Shelf.Added) }
    var albumId by rememberSaveable { mutableStateOf<Long?>(null) }
    var smart by rememberSaveable { mutableStateOf<SmartMix?>(null) }
    var playlistId by rememberSaveable { mutableStateOf<Long?>(null) }
    val screens = rememberSaveableStateHolder()
    val library by model.library.collectAsStateWithLifecycle()
    ObserveAudioAccess(model, library)
    val denied by model.scan.denied.collectAsStateWithLifecycle()
    val hasMusic = library.tracks.isNotEmpty() && !denied
    val fullScreen = entry == Entry.Lyrics || entry == Entry.Player || entry == Entry.Queue
    fun acknowledgeScan() {
        if (entry == Entry.Scan && model.scan.indexer.state.value is ScanState.Complete) {
            model.scan.scanAcknowledged.value = true
        }
    }
    fun goTo(next: Tab) {
        acknowledgeScan()
        fromPlayer = false
        searchDestination = null
        if (tab == next) details = details - next
        tab = next
        overlay = null
    }
    fun back() {
        if (entry == Entry.Backup) {
            val status = model.preferences.backups.state.value
            if (status.busy) return
            model.preferences.backups.dismissBackup()
            if (status.preview != null) return
        }
        acknowledgeScan()
        when (entry) {
            Entry.Group -> {
                if (groupKey == searchDestination) {
                    goTo(Tab.Search)
                    return
                }
                val parent = groupKey.dropLast(1).substringBeforeLast('/', "")
                if (category == Category.Folders && parent.isNotEmpty()) groupKey = "$parent/"
                else details = details - tab
            }
            Entry.Shelf, Entry.Playlist -> details = details - tab
            Entry.Scan, Entry.About, Entry.Maintenance, Entry.Backup -> overlay = settingsOrigin
            Entry.Queue, Entry.Lyrics -> overlay = if (model.playback.state.value.track == null) playerOrigin else Entry.Player
            Entry.Player -> overlay = playerOrigin
            Entry.Sound -> {
                overlay = if (fromPlayer) Entry.Player else Entry.Settings
                fromPlayer = false
            }
            Entry.PlaybackOptions, Entry.Appearance, Entry.Language -> overlay = Entry.Settings
            null -> goTo(Tab.ForYou)
            else -> overlay = null
        }
    }
    fun browseTrack(track: com.yp.jupiter.core.Track, destination: Category) {
        category = destination
        groupKey = when (destination) {
            Category.Artists -> groupId(track.artist)
            Category.Genres -> groupId(track.genre)
            else -> groupId(track.album, track.albumArtist)
        }
        goTo(Tab.Library)
        if (Tab.Library !in details) details = details + Tab.Library
    }
    fun openPlayer() {
        acknowledgeScan()
        playerOrigin = overlay
        overlay = Entry.Player
    }
    fun openScan() {
        settingsOrigin = null
        overlay = Entry.Scan
    }
    BackHandler(enabled = entry != null || tab != Tab.ForYou) { back() }
    val selected = tab.takeIf {
        entry == null || entry == Entry.Group || entry == Entry.Shelf || entry == Entry.Playlist
    }
    val settingsRail = rememberScrollState()
    NavigationFrame(fullScreen, selected, ::goTo) { width ->
        val wide = LocalWideLayout.current
        val options = entry == Entry.Settings || entry == Entry.Appearance || entry == Entry.PlaybackOptions || entry == Entry.Sound || entry == Entry.Language
        val title = if (entry == Entry.Playlist) smart?.let { stringResource(it.title) } ?: playlistTitle(model, playlistId)
        else if (entry == Entry.Shelf && shelf == Shelf.Statistics) stringResource(shelf.title)
        else stringResource(if (wide && options) R.string.settings else entry?.title ?: tab.title)
        val searching = entry == null && tab == Tab.Search && hasMusic
        var showHistory by rememberSaveable(searching) { mutableStateOf(false) }
        val home = tab == Tab.ForYou && entry == null && hasMusic
        val browsing = tab == Tab.Library && overlay == null && hasMusic
        if (!browsing) Header(
            title = title,
            onBack = if (entry != null) ::back else null,
            onSettings = if (options || entry == Entry.About || entry == Entry.Maintenance || entry == Entry.Backup ||
                entry == Entry.Queue || entry == Entry.Challenges) null else ({
                acknowledgeScan()
                overlay = Entry.Settings
            }),
            onQueue = if (entry == Entry.Player) ({ overlay = Entry.Queue }) else null,
            subtitle = if (entry == Entry.Player) ({ PlayerTimer(model) }) else null,
            search = if (searching) ({ SearchField(model.search, history) { showHistory = it } }) else null,
        ) {
            if ((tab == Tab.ForYou && entry == null) || (entry == Entry.Shelf && shelf == Shelf.Statistics)) {
                ActionIcon(JupiterIcons.Trophy, stringResource(R.string.challenges_title)) {
                    overlay = Entry.Challenges
                }
            }
            if (home) ActionIcon(JupiterIcons.Statistics, stringResource(R.string.listening_statistics)) {
                screens.removeState(Entry.Shelf.name)
                shelf = Shelf.Statistics
                albumId = null
                details = details + tab
            }
            if (entry == Entry.Player) output()
            if (entry == Entry.Queue) QueueTools(model)
            if (entry == Entry.Playlist) playlistId?.let { PlaylistMenu(model, it, ::back) }
        }
        // Only the incoming page is composed. Outgoing pages cannot keep focus,
        // run playback effects or compete for the same saved scroll state.
        val destination = if (browsing) Tab.Library.name else entry?.name ?: tab.name
        val openingPlayer = entry == Entry.Player
        val entrance = remember(destination) { Animatable(if (android.animation.ValueAnimator.areAnimatorsEnabled()) 0f else 1f) }
        LaunchedEffect(entrance) {
            entrance.animateTo(1f, tween(if (openingPlayer) 250 else 185, easing = LinearOutSlowInEasing))
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    val remaining = 1f - entrance.value
                    alpha = 1f - .28f * remaining
                    translationY = remaining * (if (openingPlayer) 22.dp else 6.dp).toPx()
                }
                .fillMaxWidth()
                .semantics { paneTitle = title }
                .padding(horizontal = if (browsing || home) 0.dp else JupiterSpacing.screen),
        ) {
            val page = entry
            val feedback = remember(destination) { androidx.compose.material3.SnackbarHostState() }
            CompositionLocalProvider(LocalFeedback provides feedback) {
                screens.SaveableStateProvider(destination) {
                    if (library.loading && (page == null || page == Entry.Group || page == Entry.Playlist)) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.CircularProgressIndicator()
                        }
                    } else if (browsing) {
                        LibraryScreen(
                            model, library, category, groupKey.takeIf { page == Entry.Group },
                            onSelect = { searchDestination = null; category = it; details = details - Tab.Library },
                            onGroup = {
                                groupKey = it
                                if (Tab.Library !in details) details = details + Tab.Library
                            },
                            onBack = ::back, onSettings = { overlay = Entry.Settings },
                        )
                    } else when (page) {
                        Entry.Settings, Entry.PlaybackOptions, Entry.Sound, Entry.Appearance, Entry.Language -> {
                            val overview: @Composable () -> Unit = {
                                SettingsScreen(
                                    model,
                                    onPlayback = { overlay = if (wide) Entry.Settings else Entry.PlaybackOptions },
                                    onSound = { fromPlayer = false; overlay = Entry.Sound },
                                    onAppearance = { overlay = Entry.Appearance },
                                    onLanguage = { overlay = Entry.Language },
                                    onOpenScan = { settingsOrigin = page; overlay = Entry.Scan },
                                    onMaintenance = { settingsOrigin = page; overlay = Entry.Maintenance },
                                    onBackup = { settingsOrigin = page; overlay = Entry.Backup },
                                    onAbout = { settingsOrigin = page; overlay = Entry.About },
                                    selected = page.title,
                                )
                            }
                            val detail: @Composable () -> Unit = {
                                when (page) {
                                    Entry.Sound -> SoundOptions(model)
                                    Entry.Appearance -> AppearanceSettings(model)
                                    Entry.Language -> SettingsCard { LanguagePicker() }
                                    else -> PlaybackSettings(model)
                                }
                            }
                            if (wide) {
                                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.section)) {
                                    Column(Modifier.weight(.42f).verticalScroll(settingsRail)) { overview() }
                                    Column(Modifier.weight(.58f).verticalScroll(rememberScrollState())) { detail() }
                                }
                            } else {
                                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) {
                                    if (page == Entry.Settings) overview() else detail()
                                }
                            }
                        }
                        Entry.About -> AboutScreen(model)
                        Entry.Maintenance -> MaintenanceScreen(model)
                        Entry.Backup -> BackupScreen(model)
                        Entry.Challenges -> ChallengesScreen(model)
                        Entry.Scan -> ScanScreen(model) { goTo(Tab.Library) }
                        Entry.Lyrics -> LyricsScreen(model)
                        Entry.Player -> PlayerScreen(model, ::back, ::browseTrack, openLyrics = { overlay = Entry.Lyrics }, openSound = {
                            fromPlayer = true
                            overlay = Entry.Sound
                        })
                        Entry.Queue -> QueueScreen(model, library, ::back)
                        Entry.Group -> EmptyLibrary(denied, ::openScan)
                        Entry.Shelf -> ShelfScreen(model, shelf, albumId, ::browseTrack)
                        Entry.Playlist -> if (wide) {
                            CollectionScreen(model, playlistId, smart) { id, mix -> playlistId = id; smart = mix }
                        } else PlaylistScreen(model, library, playlistId, smart)
                        null -> when {
                            tab == Tab.Collection -> CollectionScreen(model) { id, mix ->
                                screens.removeState(Entry.Playlist.name)
                                playlistId = id
                                smart = mix
                                details = details + tab
                            }
                            !hasMusic -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                EmptyLibrary(denied, ::openScan)
                            }
                            tab == Tab.ForYou -> HomeScreen(model, width >= 360.dp, ::openPlayer) { section, album ->
                                screens.removeState(Entry.Shelf.name)
                                shelf = section
                                albumId = album
                                details = details + tab
                            }
                            else -> SearchScreen(model, history, showHistory, { showHistory = it }) { destination, key ->
                                goTo(Tab.Library)
                                searchDestination = key
                                category = destination
                                groupKey = key
                                if (Tab.Library !in details) details = details + Tab.Library
                            }
                        }
                    }
                }
                androidx.compose.runtime.key(destination) {
                    Feedback(model, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        val typingInSearch = searching && wide && WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
        if (entry == Entry.Queue && !wide) {
            MiniPlayer(model, width >= 360.dp, ::back)
        } else if (!fullScreen && hasMusic && !home && !typingInSearch) {
            MiniPlayer(model, width >= 360.dp, ::openPlayer)
        }
    }
}
