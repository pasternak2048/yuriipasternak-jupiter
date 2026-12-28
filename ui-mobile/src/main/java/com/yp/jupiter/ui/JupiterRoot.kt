package com.yp.jupiter.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.ScanState

internal val LocalWideLayout = staticCompositionLocalOf { false }

private enum class Tab(@StringRes val title: Int, val icon: ImageVector) {
    ForYou(R.string.tab_for_you, JupiterIcons.House),
    Search(R.string.tab_search, JupiterIcons.Search),
    Library(R.string.tab_library, JupiterIcons.Music),
    Collection(R.string.tab_collection, JupiterIcons.Heart),
}

private enum class Entry(@StringRes val title: Int) {
    Settings(R.string.settings),
    PlaybackOptions(R.string.playback_settings),
    Appearance(R.string.appearance),
    Language(R.string.language),
    About(R.string.about),
    Scan(R.string.scan),
    Player(R.string.playing),
    Queue(R.string.queue),
    Shelf(R.string.tab_for_you),
    Group(R.string.tab_library),
    Playlist(R.string.playlist),
}

@Composable
fun JupiterRoot(model: MobileModel, output: @Composable () -> Unit = {}) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val followSystem = rememberSystemTheme()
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
    var settingsOrigin by rememberSaveable { mutableStateOf<Entry?>(null) }
    var category by rememberSaveable { mutableStateOf(Category.Artists) }
    var groupKey by rememberSaveable { mutableStateOf("") }
    var searchDestination by rememberSaveable { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val history = remember(context) { SearchHistory(context) }
    var shelf by rememberSaveable { mutableStateOf(Shelf.Added) }
    var albumId by rememberSaveable { mutableStateOf<Long?>(null) }
    var playlistId by rememberSaveable { mutableStateOf<Long?>(null) }
    val screens = rememberSaveableStateHolder()
    val library by model.library.collectAsStateWithLifecycle()
    ObserveAudioAccess(model, library)
    val denied by model.denied.collectAsStateWithLifecycle()
    val hasMusic = library.tracks.isNotEmpty() && !denied
    val fullScreen = entry == Entry.Player || entry == Entry.Queue
    fun acknowledgeScan() {
        if (entry == Entry.Scan && model.indexer.state.value is ScanState.Complete) {
            model.scanAcknowledged.value = true
        }
    }
    fun goTo(next: Tab) {
        acknowledgeScan()
        searchDestination = null
        if (tab == next) details = details - next
        tab = next
        overlay = null
    }
    fun back() {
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
            Entry.Scan, Entry.About -> overlay = settingsOrigin
            Entry.Queue -> overlay = if (model.playback.state.value.track == null) playerOrigin else Entry.Player
            Entry.Player -> overlay = playerOrigin
            Entry.PlaybackOptions, Entry.Appearance, Entry.Language -> overlay = Entry.Settings
            null -> goTo(Tab.ForYou)
            else -> overlay = null
        }
    }
    fun browseTrack(track: com.yp.jupiter.core.Track, destination: Category) {
        category = destination
        groupKey = if (destination == Category.Artists) groupId(track.artist)
            else groupId(track.album, track.albumArtist)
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
    NavigationFrame(fullScreen, selected, ::goTo) { width ->
        val wide = LocalWideLayout.current
        val options = entry == Entry.Settings || entry == Entry.Appearance || entry == Entry.PlaybackOptions || entry == Entry.Language
        val title = stringResource(if (wide && options) R.string.settings else entry?.title ?: tab.title)
        val searching = entry == null && tab == Tab.Search && hasMusic
        val home = tab == Tab.ForYou && entry == null && hasMusic
        val browsing = tab == Tab.Library && overlay == null && hasMusic
        if (!browsing) Header(
            title = title,
            onBack = if (entry != null || searching) ::back else null,
            onSettings = if (options || entry == Entry.About || entry == Entry.Queue) null else ({
                acknowledgeScan()
                overlay = Entry.Settings
            }),
            onQueue = if (entry == Entry.Player) ({ overlay = Entry.Queue }) else null,
            search = if (searching) ({ SearchField(model, history) }) else null,
        ) {
            if (entry == Entry.Player) output()
            if (entry == Entry.Queue) QueueTools(model)
            if (entry == Entry.Playlist) playlistId?.let { PlaylistMenu(model, it, ::back) }
            if (wide && options) Box(Modifier.width(234.dp).padding(end = 12.dp)) { VisualizationSwitch(model) }
        }
        // Only the incoming page is composed. Outgoing pages cannot keep focus,
        // run playback effects or compete for the same saved scroll state.
        val destination = if (browsing) Tab.Library.name else entry?.name ?: tab.name
        val openingPlayer = entry == Entry.Player
        val entrance = remember(destination) { Animatable(0f) }
        LaunchedEffect(entrance) {
            entrance.animateTo(1f, tween(if (openingPlayer) 250 else 185, easing = LinearOutSlowInEasing))
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    val remaining = 1f - entrance.value
                    alpha = 1f - .38f * remaining
                    translationY = remaining * (if (openingPlayer) 32.dp else 8.dp).toPx()
                }
                .fillMaxWidth()
                .semantics { paneTitle = title }
                .padding(horizontal = if (browsing || home) 0.dp else 20.dp),
        ) {
            val page = entry
            screens.SaveableStateProvider(destination) {
                if (browsing) {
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
                    Entry.Settings, Entry.PlaybackOptions, Entry.Appearance, Entry.Language -> {
                        val overview: @Composable () -> Unit = {
                            SettingsScreen(
                                model,
                                onPlayback = { overlay = if (wide) Entry.Settings else Entry.PlaybackOptions },
                                onAppearance = { overlay = Entry.Appearance },
                                onLanguage = { overlay = Entry.Language },
                                onOpenScan = { settingsOrigin = page; overlay = Entry.Scan },
                                onAbout = { settingsOrigin = page; overlay = Entry.About },
                                selected = page.title,
                            )
                        }
                        val detail: @Composable () -> Unit = {
                            when (page) {
                                Entry.Appearance -> AppearanceSettings(model)
                                Entry.Language -> SettingsCard { LanguagePicker() }
                                else -> PlaybackSettings(model)
                            }
                        }
                        if (wide) {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Column(Modifier.weight(.42f).verticalScroll(rememberScrollState())) { overview() }
                                Column(Modifier.weight(.58f).verticalScroll(rememberScrollState())) { detail() }
                            }
                        } else {
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) {
                                if (page == Entry.Settings) overview() else detail()
                            }
                        }
                    }
                    Entry.About -> AboutScreen(model)
                    Entry.Scan -> ScanScreen(model) { goTo(Tab.Library) }
                    Entry.Player -> PlayerScreen(model, ::back, ::browseTrack)
                    Entry.Queue -> QueueScreen(model, library, ::back)
                    Entry.Group -> EmptyLibrary(denied, ::openScan)
                    Entry.Shelf -> ShelfScreen(model, shelf, albumId)
                    Entry.Playlist -> PlaylistScreen(model, library, playlistId)
                    null -> when {
                        tab == Tab.Collection -> CollectionScreen(model) {
                            screens.removeState(Entry.Playlist.name)
                            playlistId = it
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
                        else -> SearchScreen(model, history) { destination, key ->
                            goTo(Tab.Library)
                            searchDestination = key
                            category = destination
                            groupKey = key
                            if (Tab.Library !in details) details = details + Tab.Library
                        }
                    }
                }
            }
        }
        if (entry == Entry.Queue && !wide) {
            MiniPlayer(model, width >= 360.dp, ::back)
        } else if (!fullScreen && hasMusic && !home) {
            MiniPlayer(model, width >= 360.dp, ::openPlayer)
        }
    }
}

@Composable
private fun NavigationFrame(
    fullScreen: Boolean,
    selected: Tab?,
    onSelect: (Tab) -> Unit,
    content: @Composable ColumnScope.(androidx.compose.ui.unit.Dp) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = maxWidth >= 640.dp && maxWidth > maxHeight
        val rail = wide && !fullScreen
        val width = maxWidth - if (rail) 86.dp else 0.dp
        CompositionLocalProvider(LocalWideLayout provides wide) {
            Row(Modifier.fillMaxSize()) {
                if (rail) {
                    Column(
                        Modifier.width(86.dp).fillMaxHeight().selectableGroup().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    ) {
                        Tab.entries.forEach { NavigationItem(it, selected, onSelect, Modifier.fillMaxWidth()) }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    content(width)
                    if (!fullScreen && !wide) BottomNavigation(selected, onSelect)
                }
            }
        }
    }
}

// Scale only the glyph, keeping the tap target and focus outline stationary.
@Composable
internal fun Modifier.controlFeedback(state: Boolean): Modifier {
    val scale = remember { Animatable(1f) }
    var last by remember { mutableStateOf(state) }
    LaunchedEffect(state) {
        if (last != state) {
            last = state
            scale.animateTo(if (state) 1.13f else .91f, tween(75))
            scale.animateTo(1f, tween(145))
        }
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
internal fun ActionIcon(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    active: Boolean? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (active == true) colors.primary else colors.onSurface
    Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (enabled) tint else tint.copy(alpha = 0.45f),
        modifier = Modifier
            .size(48.dp)
            .focusOutline()
            .clip(MaterialTheme.shapes.medium)
            .then(
                if (active != null) Modifier.selectable(active, enabled = enabled, role = Role.Button, onClick = onClick)
                else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            )
            .drawBehind {
                if (active == true && (icon === JupiterIcons.Shuffle || icon === JupiterIcons.Repeat)) {
                    drawCircle(tint, 2.dp.toPx(), Offset(center.x, size.height - 5.dp.toPx()))
                }
            }
            .padding(12.dp)
            .then(if (active != null) Modifier.controlFeedback(active) else Modifier),
    )
}

@Composable
internal fun Header(
    title: String,
    onBack: (() -> Unit)?,
    onSettings: (() -> Unit)?,
    onQueue: (() -> Unit)?,
    search: (@Composable () -> Unit)?,
    tools: @Composable () -> Unit = {},
) {
    val wide = LocalWideLayout.current
    Row(
        Modifier.fillMaxWidth().padding(
            start = if (onBack == null) 20.dp else 4.dp, end = 8.dp, bottom = if (wide) 4.dp else 10.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) ActionIcon(JupiterIcons.ChevronLeft, stringResource(R.string.back), onClick = onBack)
        if (search != null) {
            Box(Modifier.weight(1f)) { search() }
        } else {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        tools()
        if (onQueue != null) ActionIcon(JupiterIcons.ListIcon, stringResource(R.string.queue), onClick = onQueue)
        if (onSettings != null) ActionIcon(JupiterIcons.Settings, stringResource(R.string.settings), onClick = onSettings)
    }
}

@Composable
private fun BottomNavigation(selected: Tab?, onSelect: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (colors.outlineVariant != Color.Transparent) HorizontalDivider(color = colors.outlineVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        Tab.entries.forEach { NavigationItem(it, selected, onSelect, Modifier.weight(1f)) }
    }
}

@Composable
private fun NavigationItem(tab: Tab, selected: Tab?, onSelect: (Tab) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val active = selected == tab
    val color by animateColorAsState(
        if (active) colors.primary else colors.onSurfaceVariant, tween(160), label = "Tab tint",
    )
    val indicator by animateFloatAsState(if (active) 1f else 0f, tween(180), label = "Tab selection")
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .focusOutline()
            .clip(MaterialTheme.shapes.medium)
            .selectable(
                selected = active,
                role = Role.Tab,
                onClick = { onSelect(tab) },
            )
            .padding(horizontal = 2.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(60.dp, 32.dp).drawBehind {
                val inset = size.width * .22f * (1f - indicator)
                drawRoundRect(
                    colors.primary.copy(alpha = .14f * indicator),
                    Offset(inset, 0f), Size(size.width - 2 * inset, size.height),
                    CornerRadius(size.height / 2),
                )
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(tab.icon, contentDescription = null, tint = if (active) colors.onSurface else color)
        }
        Text(
            text = stringResource(tab.title),
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun Modifier.focusOutline(): Modifier {
    var focused by remember { mutableStateOf(false) }
    val color = MaterialTheme.colorScheme.primary
    return onFocusChanged { focused = it.isFocused }.drawBehind {
        if (focused) {
            val outset = 3.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(-outset, -outset),
                size = Size(size.width + outset * 2, size.height + outset * 2),
                cornerRadius = CornerRadius(15.dp.toPx()),
                style = Stroke(2.dp.toPx()),
            )
        }
    }
}
