package com.yp.jupiter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.Playlist
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId

@Composable
internal fun playlistTitle(model: MobileModel, id: Long?): String {
    if (id == null) return stringResource(R.string.favorites)
    val lists by model.playlists.collectAsStateWithLifecycle()
    return lists.firstOrNull { it.id.value == id }?.name ?: stringResource(R.string.playlist)
}

private enum class CollectionOrder(val label: Int) {
    Name(R.string.library_sort_name), Descending(R.string.library_sort_descending), Count(R.string.library_sort_count),
}

@Composable
internal fun CollectionScreen(model: MobileModel, selectedId: Long? = null, open: (Long?) -> Unit) {
    val library by model.library.collectAsStateWithLifecycle()
    val favorites by model.favorites.collectAsStateWithLifecycle()
    val playlists by model.playlists.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf<String?>(null) }
    var order by rememberSaveable { mutableStateOf(CollectionOrder.Name) }
    val results = remember(playlists, search, order) {
        val query = search.orEmpty().trim()
        val byName = compareBy<Playlist, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        playlists.filter { it.name.contains(query, ignoreCase = true) }.sortedWith(when (order) {
            CollectionOrder.Name -> byName
            CollectionOrder.Descending -> byName.reversed()
            CollectionOrder.Count -> compareByDescending<Playlist> { it.tracks.size }.then(byName)
        })
    }
    val wide = LocalWideLayout.current
    val grid = rememberLazyGridState()
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val favoritesMatch = search.isNullOrBlank() ||
        stringResource(R.string.favorites).contains(search.orEmpty().trim(), ignoreCase = true)
    fun choose(id: Long?) {
        focusManager.clearFocus()
        search = null
        open(id)
    }
    LaunchedEffect(search, order) {
        if (!search.isNullOrBlank() || order != CollectionOrder.Name) grid.scrollToItem(0)
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.weight(if (wide) .39f else 1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (search != null) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(focus) { focus.requestFocus() }
                    OutlinedTextField(
                        search.orEmpty(), { search = it }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        placeholder = { Text(stringResource(R.string.collection_search), maxLines = 1) },
                        trailingIcon = { ActionIcon(JupiterIcons.X, stringResource(R.string.clear_search)) { search = null } },
                    )
                } else {
                    Text(stringResource(R.string.playlists), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).semantics { heading() })
                    if (playlists.isNotEmpty()) {
                        ActionIcon(JupiterIcons.Search, stringResource(R.string.collection_search)) { search = "" }
                        Box {
                            var menu by remember { mutableStateOf(false) }
                            ActionIcon(JupiterIcons.ListFilter, stringResource(R.string.library_sort),
                                active = order != CollectionOrder.Name) { menu = true }
                            DropdownMenu(menu, { menu = false }) {
                                CollectionOrder.entries.forEach { choice ->
                                    DropdownMenuItem(text = { Text(stringResource(choice.label)) },
                                        modifier = Modifier.semantics { selected = order == choice },
                                        trailingIcon = { if (choice == order) Icon(JupiterIcons.Check, null) },
                                        onClick = { order = choice; menu = false })
                                }
                            }
                        }
                    }
                }
                if (playlists.isNotEmpty()) ActionIcon(JupiterIcons.Plus, stringResource(R.string.new_playlist)) { creating = true }
            }
            LazyVerticalGrid(
                state = grid, columns = GridCells.Fixed(if (wide) 1 else 2),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(if (wide) 6.dp else 16.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = 18.dp),
            ) {
                if (favoritesMatch) item(key = "favorites", span = { GridItemSpan(maxLineSpan) }) {
                    PlaylistCard(model, library, stringResource(R.string.favorites), favorites,
                        favorite = true, active = wide && selectedId == null) { choose(null) }
                }
                if (playlists.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    OutlinedButton(onClick = { creating = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(JupiterIcons.Plus, stringResource(R.string.new_playlist), Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.new_playlist))
                    }
                } else if (results.isEmpty() && !favoritesMatch) item(span = { GridItemSpan(maxLineSpan) }) {
                    Caption(stringResource(R.string.search_empty))
                }
                items(results, key = { it.id.value }) { list ->
                    PlaylistCard(model, library, list.name, list.tracks,
                        favorite = false, active = wide && selectedId == list.id.value) { choose(list.id.value) }
                }
            }
        }
        if (wide) Box(Modifier.weight(.61f)) {
            key(selectedId) { PlaylistScreen(model, library, selectedId) }
        }
    }
    if (creating) PlaylistNameDialog(model, playlists, onDismiss = { creating = false })
}

@Composable
private fun PlaylistCard(
    model: MobileModel, library: LibraryView, name: String, ids: List<TrackId>,
    favorite: Boolean, active: Boolean, open: () -> Unit,
) {
    val wide = LocalWideLayout.current
    val colors = MaterialTheme.colorScheme
    val tracks = remember(library, ids) { library.ordered(ids) }
    val card = Modifier.fillMaxWidth().focusOutline().clip(MaterialTheme.shapes.small)
        .semantics { if (wide) selected = active }.clickable(role = Role.Button, onClick = open)
    if (wide || favorite) {
        Row(
            card.background(if (active) colors.primaryContainer else colors.surfaceContainer).padding(if (wide) 8.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            PlaylistCover(model, tracks, favorite, Modifier.size(if (wide) 48.dp else 68.dp))
            Column(Modifier.weight(1f)) {
                val ink = if (active) colors.onPrimaryContainer else colors.onSurface
                Text(name, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(playlistSummary(ids.size, tracks), color = if (active) ink else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            if (!wide) Icon(JupiterIcons.ChevronRight, null)
        }
    } else Column(card) {
        PlaylistCover(model, tracks, false, Modifier.fillMaxWidth())
        Text(name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, bottom = 3.dp))
        Caption(playlistSummary(ids.size, tracks))
    }
}

@Composable
private fun playlistSummary(count: Int, tracks: List<Track>): String {
    val duration = remember(tracks) { tracks.sumOf { it.durationMs.coerceAtLeast(0) } }
    val hours = duration / 3600000
    val length = if (hours == 0L) timeLabel(duration) else "$hours:" + timeLabel(duration % 3600000).padStart(5, '0')
    return trackCount(count) + if (duration > 0) " · $length" else ""
}

@Composable
private fun PlaylistCover(model: MobileModel, tracks: List<Track>, favorite: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val samples = remember(tracks, favorite) {
        if (favorite) emptyList() else tracks.asSequence()
            .distinctBy { it.album to it.albumArtist.ifBlank { it.artist } }.take(4).toList()
    }
    val box = modifier.aspectRatio(1f).clip(MaterialTheme.shapes.small)
    when (samples.size) {
        0 -> Box(box.background(Brush.linearGradient(listOf(colors.primaryContainer, colors.surfaceVariant))),
            contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize(.65f).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(if (favorite) JupiterIcons.HeartFilled else JupiterIcons.Music, null,
                    Modifier.fillMaxSize(.56f), tint = colors.onPrimaryContainer)
            }
        }
        1 -> Artwork(model.artwork, samples.first(), box)
        else -> Row(box, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (column in 0..1) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (index in column until samples.size step 2) {
                        Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.extraSmall), contentAlignment = Alignment.Center) {
                            Artwork(model.artwork, samples[index], Modifier.fillMaxHeight().wrapContentWidth(unbounded = true))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlaylistScreen(model: MobileModel, library: LibraryView, id: Long?) {
    val favorites by model.favorites.collectAsStateWithLifecycle()
    val playlists by model.playlists.collectAsStateWithLifecycle()
    val list = playlists.firstOrNull { it.id.value == id }
    val members = if (id == null) favorites else list?.tracks.orEmpty()
    val tracks = remember(library, members) { library.ordered(members) }
    val playable = remember(tracks) { tracks.filter { it.available } }
    val wide = LocalWideLayout.current
    var adding by rememberSaveable(id) { mutableStateOf(false) }
    if (adding && list != null) AddPlaylistTracks(model, library, list) { adding = false }
    TrackList(model, tracks, playlist = list, playlistTools = if (list == null) null else { select ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { adding = true }, modifier = Modifier.weight(1f)) {
                Icon(JupiterIcons.Plus, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.collection_add_tracks))
            }
            if (tracks.isNotEmpty()) TextButton(onClick = select) {
                Text(stringResource(R.string.collection_select))
            }
        }
    }) {
        if (!wide) {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PlaylistCover(model, tracks, id == null, Modifier.fillMaxWidth(.4f))
                Spacer(Modifier.height(10.dp))
                Caption(playlistSummary(members.size, tracks))
            }
        }
        if (members.isNotEmpty()) FlowRow(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalArrangement = Arrangement.Center,
        ) {
            Button(onClick = { model.play(playable) }, enabled = playable.isNotEmpty(), modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
                Icon(JupiterIcons.Play, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.play))
            }
            OutlinedButton(onClick = { model.play(playable, shuffled = true) }, enabled = playable.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                Icon(JupiterIcons.Shuffle, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.shuffle))
            }
        }
        if (members.isEmpty()) {
            if (id == null) MusicPrompt(stringResource(R.string.empty_playlist),
                stringResource(R.string.collection_favorites_hint), icon = JupiterIcons.Heart)
            else Caption(stringResource(R.string.empty_playlist))
        }
    }
}
