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
import androidx.compose.foundation.layout.union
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
    About(R.string.about),
    Scan(R.string.scan),
    Player(R.string.playing),
    Queue(R.string.queue),
    Shelf(R.string.tab_for_you),
    Group(R.string.tab_library),
    Playlist(R.string.playlist),
}

@Composable
fun JupiterRoot(model: MobileModel) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val dark = !settings.lightTheme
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
            JupiterNavigation(model)
            RecoveryDialog(model)
        }
    }
}

@Composable
private fun JupiterNavigation(model: MobileModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.ForYou) }
    var entry by rememberSaveable { mutableStateOf<Entry?>(null) }
    var scanFromSettings by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf(Category.Artists) }
    var groupKey by rememberSaveable { mutableStateOf("") }
    var shelf by rememberSaveable { mutableStateOf(Shelf.Continue) }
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
        tab = next
        entry = null
    }
    fun back() {
        acknowledgeScan()
        when (entry) {
            Entry.Group -> {
                val parent = groupKey.dropLast(1).substringBeforeLast('/', "")
                if (category == Category.Folders && parent.isNotEmpty()) groupKey = "$parent/"
                else entry = null
            }
            Entry.Scan -> entry = if (scanFromSettings) Entry.Settings else null
            Entry.Queue -> entry = if (model.playback.state.value.track == null) null else Entry.Player
            Entry.About, Entry.PlaybackOptions, Entry.Appearance -> entry = Entry.Settings
            null -> goTo(Tab.ForYou)
            else -> entry = null
        }
    }
    fun openScan() {
        scanFromSettings = entry == Entry.Settings
        entry = Entry.Scan
    }
    BackHandler(enabled = entry != null || tab != Tab.ForYou) { back() }
    val title = stringResource(entry?.title ?: tab.title)
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets(top = 23.dp))),
    ) {
        val inSettings = when (entry) {
            Entry.Settings, Entry.PlaybackOptions, Entry.Appearance, Entry.About -> true
            else -> false
        }
        Header(title, showSettings = !inSettings, onSettings = {
            acknowledgeScan()
            entry = Entry.Settings
        })
        // Only the incoming page is composed. Outgoing pages cannot keep focus,
        // run playback effects or compete for the same saved scroll state.
        val destination = entry?.name ?: tab.name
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
                .padding(horizontal = 20.dp),
        ) {
            val page = entry
            screens.SaveableStateProvider(destination) {
                when (page) {
                    Entry.Settings, Entry.PlaybackOptions, Entry.Appearance -> Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 18.dp),
                    ) {
                        BackAction { back() }
                        when (page) {
                            Entry.PlaybackOptions -> PlaybackSettings(model)
                            Entry.Appearance -> AppearanceSettings(model)
                            else -> SettingsScreen(
                                model,
                                onPlayback = { entry = Entry.PlaybackOptions },
                                onAppearance = { entry = Entry.Appearance },
                                onOpenScan = ::openScan,
                                onAbout = { entry = Entry.About },
                            )
                        }
                    }
                    Entry.About -> AboutScreen(::back)
                    Entry.Scan -> ScanScreen(model, ::back) { goTo(Tab.Library) }
                    Entry.Player -> PlayerScreen(model, ::back) { entry = Entry.Queue }
                    Entry.Queue -> QueueScreen(model, library, ::back)
                    Entry.Group -> GroupScreen(model, library, category, groupKey, ::back) { groupKey = it }
                    Entry.Shelf -> ShelfScreen(model, shelf, ::back)
                    Entry.Playlist -> PlaylistScreen(model, library, playlistId, ::back)
                    null -> when {
                        tab == Tab.Collection -> CollectionScreen(model) {
                            screens.removeState(Entry.Playlist.name)
                            playlistId = it
                            entry = Entry.Playlist
                        }
                        !hasMusic -> Column(Modifier.verticalScroll(rememberScrollState())) {
                            EmptyLibrary(denied, ::openScan)
                        }
                        tab == Tab.ForYou -> HomeScreen(model) {
                            screens.removeState(Entry.Shelf.name)
                            shelf = it
                            entry = Entry.Shelf
                        }
                        tab == Tab.Library -> LibraryScreen(model, library, category, { category = it }) {
                            screens.removeState(Entry.Group.name)
                            groupKey = it
                            entry = Entry.Group
                        }
                        else -> SearchScreen(model, ::back)
                    }
                }
            }
        }
        if (!fullScreen) {
            if (hasMusic) MiniPlayer(model) {
                acknowledgeScan()
                entry = Entry.Player
            }
            BottomNavigation(selected = tab.takeIf {
                entry == null || entry == Entry.Group || entry == Entry.Shelf || entry == Entry.Playlist
            }, onSelect = ::goTo)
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
private fun Header(title: String, showSettings: Boolean, onSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 20.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (showSettings) ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.settings), onClick = onSettings)
    }
}

@Composable
internal fun BackAction(@StringRes label: Int = R.string.back, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .focusOutline()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onBack)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(JupiterIcons.ChevronLeft, contentDescription = null)
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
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
        Tab.entries.forEach { tab ->
            val active = selected == tab
            val color by animateColorAsState(
                if (active) colors.primary else colors.onSurfaceVariant, tween(160), label = "Tab tint",
            )
            val indicator by animateFloatAsState(if (active) 1f else 0f, tween(180), label = "Tab selection")
            Column(
                modifier = Modifier
                    .weight(1f)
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
