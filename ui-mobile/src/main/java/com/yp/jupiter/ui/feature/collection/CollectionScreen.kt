package com.yp.jupiter.ui.feature.collection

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
import com.yp.jupiter.ui.HomeShelves
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.JupiterMenu
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.components.slowMarquee
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.feature.scan.MusicPrompt
import com.yp.jupiter.ui.feature.track.TrackList
import com.yp.jupiter.ui.shared.Artwork
import com.yp.jupiter.ui.shared.timeLabel
import com.yp.jupiter.ui.shared.trackCount

@Composable
internal fun playlistTitle(model: MobileModel, id: Long?): String {
    if (id == null) return stringResource(R.string.favorites)
    val lists by model.collection.playlists.collectAsStateWithLifecycle()
    return lists.firstOrNull { it.id.value == id }?.name ?: stringResource(R.string.playlist)
}

internal enum class SmartMix(val title: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Added(R.string.smart_added, JupiterIcons.Disc),
    Popular(R.string.most_played, JupiterIcons.Spectrum),
    Forgotten(R.string.smart_forgotten, JupiterIcons.History),
    Unplayed(R.string.smart_unplayed, JupiterIcons.Play);

    fun tracks(home: HomeShelves) = when (this) {
        Added -> home.added.take(50)
        Popular -> home.popular
        Forgotten -> home.forgotten
        Unplayed -> home.neverPlayed
    }
}

@Composable
private fun MixArt(mix: SmartMix, modifier: Modifier, selected: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val ink = if (selected) colors.onPrimaryContainer else colors.primary
    Box(modifier.aspectRatio(1f).clip(MaterialTheme.shapes.small)
        .background(Brush.linearGradient(listOf(ink.copy(alpha = .22f), ink.copy(alpha = .04f)))),
        contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val center = androidx.compose.ui.geometry.Offset(
                if (mix == SmartMix.Added || mix == SmartMix.Popular) 0f else size.width,
                if (mix == SmartMix.Added || mix == SmartMix.Forgotten) 0f else size.height)
            repeat(5) { i ->
                drawCircle(ink.copy(alpha = .14f), size.width * (.28f + .18f * i), center,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(size.width * .016f))
            }
        }
        Icon(mix.icon, null, Modifier.fillMaxSize(.54f), tint = ink)
    }
}

private enum class CollectionOrder(val label: Int) {
    Name(R.string.library_sort_name), Descending(R.string.library_sort_descending), Count(R.string.library_sort_count),
}

@Composable
internal fun CollectionScreen(model: MobileModel, selectedId: Long? = null, smart: SmartMix? = null,
    open: (Long?, SmartMix?) -> Unit) {
    val library by model.library.collectAsStateWithLifecycle()
    val favorites by model.collection.favorites.collectAsStateWithLifecycle()
    val playlists by model.collection.playlists.collectAsStateWithLifecycle()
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
    val home by model.home.shelves.collectAsStateWithLifecycle()
    val mixes = SmartMix.entries.filter { stringResource(it.title).contains(search.orEmpty().trim(), true) }
    fun choose(id: Long?, mix: SmartMix? = null) {
        focusManager.clearFocus()
        search = null
        open(id, mix)
    }
    LaunchedEffect(search, order) {
        if (!search.isNullOrBlank() || order != CollectionOrder.Name) grid.scrollToItem(0)
    }
    @Composable
    fun playlistTools() {
        ActionIcon(JupiterIcons.Search, stringResource(R.string.collection_search)) { search = "" }
        Box {
            var menu by remember { mutableStateOf(false) }
            ActionIcon(JupiterIcons.ListFilter, stringResource(R.string.library_sort),
                active = order != CollectionOrder.Name) { menu = true }
            JupiterMenu(menu, { menu = false }) {
                CollectionOrder.entries.forEach { choice ->
                    DropdownMenuItem(text = { Text(stringResource(choice.label)) },
                        modifier = Modifier.semantics { selected = order == choice },
                        trailingIcon = { if (choice == order) Icon(JupiterIcons.Check, null) },
                        onClick = { order = choice; menu = false })
                }
            }
        }
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.section)) {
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
                    Text(stringResource(R.string.playlists), style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f).slowMarquee().semantics { heading() }, maxLines = 1)
                    if (playlists.isNotEmpty() && !wide) playlistTools()
                    ImportPlaylist(model, playlists)
                }
                ActionIcon(JupiterIcons.Plus, stringResource(R.string.new_playlist)) { creating = true }
            }
            fun LazyGridScope.personalPlaylists() {
                if (results.isNotEmpty()) item("personal", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.my_playlists), Modifier.weight(1f).slowMarquee().semantics { heading() },
                            maxLines = 1, style = MaterialTheme.typography.titleSmall)
                        if (wide && search == null) playlistTools()
                    }
                }
                items(results, key = { it.id.value }) { list ->
                    PlaylistCard(model, library, list.name, list.tracks,
                        favorite = false, active = wide && selectedId == list.id.value) { choose(list.id.value) }
                }
            }
            LazyVerticalGrid(
                state = grid, columns = GridCells.Fixed(if (wide) 1 else 2),
                horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card),
                verticalArrangement = Arrangement.spacedBy(JupiterSpacing.card),
                contentPadding = PaddingValues(top = 6.dp, bottom = 18.dp),
            ) {
                if (favoritesMatch) item(key = "favorites", span = { GridItemSpan(maxLineSpan) }) {
                    PlaylistCard(model, library, stringResource(R.string.favorites), favorites,
                        favorite = true, active = wide && selectedId == null && smart == null) { choose(null) }
                }
                if (wide) personalPlaylists()
                if (mixes.isNotEmpty()) item("smart", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(top = JupiterSpacing.section - JupiterSpacing.card,
                        bottom = if (wide) 0.dp else JupiterSpacing.section - JupiterSpacing.card),
                        verticalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
                        Text(stringResource(R.string.smart_lists), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val width = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width
                        val columns = if (wide || density.fontScale > 1.15f ||
                            width < with(density) { 360.dp.roundToPx() }) 1 else 2
                        mixes.chunked(columns).forEach { group ->
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
                                group.forEach { mix ->
                                    val active = wide && smart == mix
                                    val colors = MaterialTheme.colorScheme
                                    Surface(onClick = { choose(null, mix) },
                                        modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 56.dp).semantics { selected = active },
                                        shape = MaterialTheme.shapes.small,
                                        color = if (active) colors.primaryContainer else colors.surfaceContainer) {
                                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MixArt(mix, Modifier.size(if (wide) 40.dp else 34.dp), active)
                                            Column(Modifier.weight(1f)) {
                                                Text(stringResource(mix.title), Modifier.slowMarquee(), style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(trackCount(mix.tracks(home).size), style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (!wide) personalPlaylists()
                if (results.isEmpty() && !favoritesMatch && mixes.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Caption(stringResource(R.string.search_empty))
                }
            }
        }
        if (wide) Box(Modifier.weight(.61f)) {
            key(selectedId, smart) { PlaylistScreen(model, library, selectedId, smart) }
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
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            PlaylistCover(model, tracks, favorite, Modifier.size(if (wide) 48.dp else 68.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(JupiterSpacing.subtitle)) {
                val ink = if (active) colors.onPrimaryContainer else colors.onSurface
                Text(name, Modifier.slowMarquee(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(playlistSummary(ids.size, tracks), Modifier.slowMarquee(), maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (active) ink else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            if (!wide) Icon(JupiterIcons.ChevronRight, null)
        }
    } else Column(card) {
        PlaylistCover(model, tracks, false, Modifier.fillMaxWidth())
        Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, bottom = 3.dp).slowMarquee())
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
internal fun PlaylistScreen(model: MobileModel, library: LibraryView, id: Long?, smart: SmartMix?) {
    val favorites by model.collection.favorites.collectAsStateWithLifecycle()
    val playlists by model.collection.playlists.collectAsStateWithLifecycle()
    val list = playlists.firstOrNull { it.id.value == id }
    val members = if (id == null) favorites else list?.tracks.orEmpty()
    val tracks = if (smart != null) {
        val home by model.home.shelves.collectAsStateWithLifecycle()
        smart.tracks(home)
    } else remember(library, members) { library.ordered(members) }
    val playable = remember(tracks) { tracks.filter { it.available } }
    val wide = LocalWideLayout.current
    var adding by rememberSaveable(id) { mutableStateOf(false) }
    if (adding && list != null) AddPlaylistTracks(model, library, list) { adding = false }
    TrackList(model, tracks, playlist = list, playlistTools = if (list == null) null else { select ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(playlistSummary(tracks.size, tracks), Modifier.weight(1f).slowMarquee(),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            ActionIcon(JupiterIcons.Plus, stringResource(R.string.collection_add_tracks)) { adding = true }
            if (tracks.isNotEmpty()) {
                ActionIcon(JupiterIcons.Check, stringResource(R.string.browse_select_tracks), onClick = select)
            }
        }
    }) {
        if (!wide) {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (smart != null) MixArt(smart, Modifier.fillMaxWidth(.34f))
                else PlaylistCover(model, tracks, id == null, Modifier.fillMaxWidth(.4f))
                if (list == null) {
                    Spacer(Modifier.height(10.dp))
                    Caption(playlistSummary(tracks.size, tracks))
                }
            }
        }
        if (tracks.isNotEmpty()) FlowRow(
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
        if (tracks.isEmpty()) {
            if (smart != null) MusicPrompt(stringResource(R.string.empty_playlist), stringResource(when (smart) {
                SmartMix.Added -> R.string.smart_empty_added
                SmartMix.Popular -> R.string.smart_empty_popular
                SmartMix.Forgotten -> R.string.smart_empty_forgotten
                SmartMix.Unplayed -> R.string.smart_empty_unplayed
            }), icon = smart.icon)
            else if (id == null) MusicPrompt(stringResource(R.string.empty_playlist),
                stringResource(R.string.collection_favorites_hint), icon = JupiterIcons.Heart)
            else Caption(stringResource(R.string.empty_playlist))
        }
    }
}
