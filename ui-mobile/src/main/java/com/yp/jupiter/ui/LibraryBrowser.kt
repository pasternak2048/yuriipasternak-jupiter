package com.yp.jupiter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.ScanState
import com.yp.jupiter.core.Track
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
    category: Category, groupKey: String?, query: String, order: LibraryOrder, split: Boolean,
): BrowserContent {
    if (category == Category.Tracks) {
        return BrowserContent(emptyList(), null, search(query).sortedTracks(order), emptyList())
    }
    val folders = category == Category.Folders
    val parent = groupKey?.trimEnd('/')?.substringBeforeLast('/', "")?.takeIf { it.isNotEmpty() }
    val all = if (folders) folderContents(parent?.let { "$it/" }.orEmpty()).folders else groupBy(category)
    val groups = all.filter { groupKey != null || it.name.contains(query, true) }.sortedGroups(order)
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
    var order by rememberLibraryOrder(category)
    var query by rememberSaveable(category, groupKey) { mutableStateOf("") }
    var collapsed by remember(category, groupKey) { mutableStateOf(false) }
    val scroll = remember(category, groupKey) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (consumed.y < -2f) collapsed = true
                    if (consumed.y + available.y > 2f) collapsed = false
                }
                return Offset.Zero
            }
        }
    }
    val scan by model.indexer.state.collectAsStateWithLifecycle()
    val running = scan is ScanState.Running
    var refreshing by rememberSaveable { mutableStateOf(false) }
    val feedback = remember { SnackbarHostState() }
    val message = stringResource(if (scan is ScanState.Failed) R.string.scan_failed else R.string.scan_done)
    LaunchedEffect(scan, refreshing) {
        if (refreshing && !running && (scan is ScanState.Failed || scan is ScanState.Complete)) {
            feedback.showSnackbar(message)
            refreshing = false
        }
    }
    val states = rememberSaveableStateHolder()
    BackHandler(query.isNotBlank()) { query = "" }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = category != Category.Tracks && maxWidth >= 620.dp && LocalDensity.current.fontScale <= 1.35f
        val parentKey = if (category == Category.Folders) {
            groupKey?.trimEnd('/')?.substringBeforeLast('/', "").orEmpty()
        } else ""
        val data by key(category, groupKey, order, query, split) {
            produceState<BrowserContent?>(null, library) {
                value = withContext(Dispatchers.Default) { library.browse(category, groupKey, query, order, split) }
            }
        }
        Column(Modifier.fillMaxSize().nestedScroll(scroll)) {
            AnimatedVisibility(!collapsed, enter = expandVertically(), exit = shrinkVertically()) {
                Header(stringResource(R.string.tab_library), onBack.takeIf { groupKey != null }, onSettings, null, null) {
                    LibraryTools(category, query, { query = it }, order, { order = it })
                }
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                if (category == Category.Folders && groupKey != null) {
                    Breadcrumbs(groupKey, { onSelect(Category.Folders) }, onGroup)
                } else if (groupKey == null || split) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Category.entries.forEach { item ->
                            Pill(stringResource(item.title), category == item, true) { onSelect(item) }
                        }
                    }
                }
                if (query.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(query, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    ActionIcon(JupiterIcons.X, stringResource(R.string.clear_search)) { query = "" }
                }
                PullToRefreshBox(
                    isRefreshing = running,
                    onRefresh = { if (!running) { refreshing = true; model.startScan() } },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val page = data
                    if (page != null) {
                        val tracks = category == Category.Tracks
                        val showGroups = !tracks && (split || groupKey == null)
                        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            if (showGroups) Box(Modifier.weight(if (split) .38f else 1f)) {
                                states.SaveableStateProvider("groups-$category-$parentKey") {
                                    key(query, order) {
                                        if (page.groups.isEmpty()) EmptyResults()
                                        else GroupList(model, page.groups, category, page.selected?.key, split, onGroup)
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
                                            split, page.children, onGroup, page.folderQueue)
                                    }
                                }
                            } else if (!showGroups) EmptyResults()
                        }
                    }
                    SnackbarHost(feedback, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
}

@Composable
private fun EmptyResults() {
    Text(stringResource(R.string.search_empty), Modifier.padding(vertical = 16.dp))
}

@Composable
private fun Breadcrumbs(path: String, root: () -> Unit, open: (String) -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(path, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = root) { Text(stringResource(R.string.folders)) }
        val parts = path.trimEnd('/').split('/')
        parts.forEachIndexed { index, name ->
            Icon(JupiterIcons.ChevronRight, null, Modifier.size(16.dp))
            if (index == parts.lastIndex) Text(name, Modifier.padding(horizontal = 8.dp))
            else TextButton(onClick = { open(parts.take(index + 1).joinToString("/", postfix = "/")) }) { Text(name) }
        }
    }
}

@Composable
private fun GroupList(model: MobileModel, groups: List<Group>, category: Category, selected: String?, split: Boolean, open: (String) -> Unit) {
    val labels = remember(groups) { groups.map { it.name } }
    val colors = MaterialTheme.colorScheme
    if (category == Category.Albums) {
        val state = rememberLazyGridState()
        FastScroll(labels, { state.firstVisibleItemIndex }, { state.requestScrollToItem(it) }) {
            LazyVerticalGrid(GridCells.Adaptive(if (split) 100.dp else 136.dp), state = state,
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(vertical = 8.dp)) {
                items(groups, key = { it.key }) { album ->
                    val track = album.tracks.first()
                    val active = selected == album.key
                    Column(Modifier.focusOutline().clip(MaterialTheme.shapes.small)
                        .semantics { this.selected = active }.clickable(role = Role.Button) { open(album.key) }) {
                        Artwork(model.artwork, track, Modifier.fillMaxWidth().then(
                            if (active) Modifier.border(2.dp, colors.primary, MaterialTheme.shapes.small) else Modifier))
                        TrackText(track.album.ifBlank { stringResource(R.string.unknown_album) },
                            track.albumArtist.ifBlank { track.artistLabel() }, Modifier.padding(top = 6.dp), active)
                    }
                }
            }
        }
    } else {
        val state = rememberLazyListState()
        FastScroll(state, labels) {
            LazyColumn(state = state, contentPadding = PaddingValues(bottom = 18.dp)) {
                items(groups, key = { it.key }) { group ->
                    val active = selected == group.key
                    Box(Modifier.background(if (active) colors.primaryContainer.copy(alpha = .28f)
                        else colors.surface, MaterialTheme.shapes.small)) {
                        GroupRow(group, category) { open(group.key) }
                    }
                }
            }
        }
    }
}
