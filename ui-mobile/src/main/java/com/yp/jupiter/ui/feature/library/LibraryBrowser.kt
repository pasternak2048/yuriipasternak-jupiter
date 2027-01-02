package com.yp.jupiter.ui.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.ScanState
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.Header
import com.yp.jupiter.ui.designsystem.components.InlineFilter
import com.yp.jupiter.ui.designsystem.components.LocalFeedback
import com.yp.jupiter.ui.designsystem.components.Pill
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.accentOutline
import com.yp.jupiter.ui.shared.Artwork
import com.yp.jupiter.ui.shared.FastScroll
import com.yp.jupiter.ui.shared.TrackText
import com.yp.jupiter.ui.shared.artistLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class BrowserContent(
    val groups: List<Group>,
    val selected: Group?,
    val songs: List<Track>,
    val children: List<Group>,
    val folderQueue: List<Track>? = null,
)

private fun LibraryView.browse(
    category: Category, groupKey: String?, query: String, order: LibraryOrder, split: Boolean, favorites: Set<String>,
    counts: Map<TrackId, Long>,
): BrowserContent {
    if (category == Category.Tracks) {
        return BrowserContent(emptyList(), null, search(query).sortedTracks(order, counts), emptyList())
    }
    val folders = category == Category.Folders
    val parent = groupKey?.trimEnd('/')?.substringBeforeLast('/', "")?.takeIf { it.isNotEmpty() }
    val all = if (folders) folderContents(parent?.let { "$it/" }.orEmpty()).folders else groupBy(category)
    val pinned = if (folders && groupKey == null) favoriteFolders(favorites)
        .filter { it.name.contains(query, true) }.sortedWith(compareBy(naturalName) { it.name }).sortedGroups(order) else emptyList()
    val groups = pinned + all.filter {
        (pinned.isEmpty() || it.key !in favorites) && (groupKey != null || it.name.contains(query, true))
    }.sortedGroups(order)
    val selected = if (groupKey != null) groups.find { it.key == groupKey } else groups.firstOrNull()?.takeIf { split }
    val contents = if (folders && selected != null) folderContents(selected.key) else null
    val term = if (groupKey != null) query else ""
    val songs = (contents?.songs ?: selected?.tracks.orEmpty()).filter {
        term.isEmpty() || it.title.contains(term, true) || it.artist.contains(term, true) ||
            (folders && it.fileName.contains(term, true))
    }
    val children = contents?.folders.orEmpty().filter { it.name.contains(term, true) }.sortedGroups(order)
    return BrowserContent(groups, selected, songs, children, contents?.songs)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    model: MobileModel, library: LibraryView, category: Category, groupKey: String?,
    onSelect: (Category) -> Unit, onGroup: (String) -> Unit, onBack: () -> Unit, onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("favorite_folders", 0) }
    var favorites by remember(prefs) { mutableStateOf(prefs.getStringSet("paths", null).orEmpty().toSet()) }
    var folderMenu by rememberSaveable { mutableStateOf<String?>(null) }
    folderMenu?.let { path ->
        FolderDialog(model, library, path, path in favorites, {
            favorites = if (path in favorites) favorites - path else favorites + path
            prefs.edit { putStringSet("paths", favorites) }
        }) { folderMenu = null }
    }
    val folderTools = FolderTools(favorites) { folderMenu = it }
    var order by rememberLibraryOrder(category)
    var query by rememberSaveable(category, groupKey) { mutableStateOf("") }
    val scan by model.scan.indexer.state.collectAsStateWithLifecycle()
    val running = scan is ScanState.Running
    var refreshing by rememberSaveable { mutableStateOf(false) }
    val feedback = LocalFeedback.current
    val message = stringResource(if (scan is ScanState.Failed) R.string.scan_failed else R.string.scan_done)
    LaunchedEffect(scan, refreshing) {
        if (refreshing && !running && (scan is ScanState.Failed || scan is ScanState.Complete)) {
            feedback.showSnackbar(message)
            refreshing = false
        }
    }
    val states = rememberSaveableStateHolder()
    var filtering by rememberSaveable(category, groupKey) { mutableStateOf(false) }
    fun closeFilter() {
        filtering = false
        query = ""
    }
    BackHandler(filtering) { closeFilter() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = category != Category.Tracks && maxWidth >= 620.dp && LocalDensity.current.fontScale <= 1.35f
        val parentKey = if (category == Category.Folders) {
            groupKey?.trimEnd('/')?.substringBeforeLast('/', "").orEmpty()
        } else ""
        val counts = if (order == LibraryOrder.MostPlayed || order == LibraryOrder.LeastPlayed) {
            model.statistics.playCounts.collectAsStateWithLifecycle(initialValue = null).value
        } else emptyMap()
        val data by key(category, groupKey, order, query, split) {
            produceState<BrowserContent?>(null, library, favorites, counts) {
                if (counts == null) return@produceState
                value = withContext(Dispatchers.Default) { library.browse(category, groupKey, query, order, split, favorites, counts) }
            }
        }
        Column(Modifier.fillMaxSize()) {
            val back = if (filtering) ::closeFilter else onBack.takeIf { groupKey != null }
            Header(stringResource(R.string.tab_library), back, onSettings.takeUnless { filtering }, null,
                search = if (filtering) ({
                    val focus = remember { FocusRequester() }
                    InlineFilter(query, stringResource(R.string.library_search), stringResource(R.string.clear_search),
                        Modifier.focusRequester(focus), onQuery = { query = it })
                    LaunchedEffect(focus) { focus.requestFocus() }
                }) else null,
            ) {
                LibraryTools(category, filtering, { filtering = true }, order, { order = it })
            }
            Column(Modifier.padding(horizontal = JupiterSpacing.screen)) {
                if (category == Category.Folders && groupKey != null) {
                    Breadcrumbs(groupKey, { onSelect(Category.Folders) }, onGroup)
                } else if (groupKey == null || split) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.related)) {
                        Category.entries.forEach { item ->
                            Pill(stringResource(item.title), category == item, true) { onSelect(item) }
                        }
                    }
                }
                PullToRefreshBox(
                    isRefreshing = running,
                    onRefresh = { if (!running) { refreshing = true; model.scan.startScan() } },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val page = data
                    if (page == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.CircularProgressIndicator()
                        }
                    } else {
                        val tracks = category == Category.Tracks
                        val showGroups = !tracks && (split || groupKey == null)
                        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.section)) {
                            if (showGroups) Box(Modifier.weight(if (split) .38f else 1f)) {
                                states.SaveableStateProvider("groups-$category-$parentKey") {
                                    key(query, order) {
                                        if (page.groups.isEmpty()) EmptyResults()
                                        else GroupList(model, page.groups, category, page.selected?.key, split, folderTools, order, onGroup)
                                    }
                                }
                            }
                            if (tracks || page.selected != null) Box(Modifier.weight(.62f)) {
                                val selected = page.selected
                                states.SaveableStateProvider("songs-$category-${selected?.key}") {
                                    key(query, order) {
                                        if (page.songs.isEmpty() && page.children.isEmpty()) EmptyResults()
                                        else LibraryTracks(model, page.songs,
                                            selected?.name?.takeUnless { category == Category.Folders },
                                            split, folderTools, page.children, onGroup, page.folderQueue,
                                            order = if (tracks) order else LibraryOrder.Default,
                                            counts = counts.orEmpty(),
                                            albumOrder = category == Category.Albums)
                                    }
                                }
                            } else if (!showGroups) EmptyResults()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyResults() {
    Column(Modifier.padding(vertical = JupiterSpacing.inset), verticalArrangement = Arrangement.spacedBy(JupiterSpacing.related)) {
        Text(stringResource(R.string.search_empty), style = MaterialTheme.typography.titleSmall)
        Caption(stringResource(R.string.search_tip))
    }
}

@Composable
private fun Breadcrumbs(path: String, root: () -> Unit, open: (String) -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(path, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = root) {
            Icon(JupiterIcons.Folder, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.folders))
        }
        val parts = path.trimEnd('/').split('/')
        parts.forEachIndexed { index, name ->
            Icon(JupiterIcons.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            if (index == parts.lastIndex) Text(name, Modifier.padding(start = 6.dp).semantics { heading() }
                .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
                .padding(horizontal = 10.dp, vertical = 6.dp),
                style = MaterialTheme.typography.titleSmall)
            else TextButton(onClick = { open(parts.take(index + 1).joinToString("/", postfix = "/")) }) { Text(name) }
        }
    }
}

@Composable
private fun GroupList(model: MobileModel, groups: List<Group>, category: Category, selected: String?, split: Boolean, folderTools: FolderTools, order: LibraryOrder, open: (String) -> Unit) {
    val labels = remember(groups, order) {
        groups.mapIndexed { i, group ->
            if (order == LibraryOrder.Default || order == LibraryOrder.Descending) group.name else (i + 1).toString()
        }
    }
    val colors = MaterialTheme.colorScheme
    if (category == Category.Albums) {
        val state = rememberLazyGridState()
        FastScroll(labels, { state.firstVisibleItemIndex }, { state.requestScrollToItem(it) }) {
            LazyVerticalGrid(GridCells.Adaptive(if (split) 100.dp else 136.dp), state = state,
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(JupiterSpacing.card),
                contentPadding = PaddingValues(vertical = 8.dp)) {
                items(groups, key = { it.key }) { album ->
                    val track = album.tracks.first()
                    val active = selected == album.key
                    Column(Modifier.focusOutline().clip(MaterialTheme.shapes.small)
                        .semantics { this.selected = active }.clickable(role = Role.Button) { open(album.key) }) {
                        Box {
                            Artwork(model.artwork, track, Modifier.fillMaxWidth().then(
                                if (active) Modifier.border(2.dp, colors.primary, MaterialTheme.shapes.small) else Modifier))
                            if (active) Icon(JupiterIcons.Check, null,
                                Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp)
                                    .background(colors.primaryContainer, androidx.compose.foundation.shape.CircleShape)
                                    .accentOutline(colors).padding(4.dp),
                                tint = colors.onPrimaryContainer)
                        }
                        TrackText(track.album.ifBlank { stringResource(R.string.unknown_album) },
                            track.albumArtist.ifBlank { track.artistLabel() }, Modifier.padding(top = JupiterSpacing.related), active)
                    }
                }
            }
        }
    } else {
        val state = rememberLazyListState()
        FastScroll(state, labels) {
            LazyColumn(state = state, contentPadding = PaddingValues(bottom = 18.dp)) {
                items(groups, key = { it.key }) { group ->
                    GroupRow(group, category, folderTools, selected = if (split) selected == group.key else null) {
                        open(group.key)
                    }
                }
            }
        }
    }
}
