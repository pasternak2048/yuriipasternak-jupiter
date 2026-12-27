package com.yp.jupiter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun CollectionScreen(model: MobileModel, open: (Long?) -> Unit) {
    val library by model.library.collectAsStateWithLifecycle()
    val favorites by model.favorites.collectAsStateWithLifecycle()
    val playlists by model.playlists.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    val wide = LocalWideLayout.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val count = if (wide) ((maxWidth + 14.dp) / 148.dp).toInt().coerceIn(3, 5) else 2
        LazyVerticalGrid(
            columns = GridCells.Fixed(count),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(if (wide) 8.dp else 18.dp),
            contentPadding = PaddingValues(bottom = 18.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.playlists), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    ActionIcon(JupiterIcons.Plus, stringResource(R.string.new_playlist)) { creating = true }
                }
            }
            item(key = "favorites") {
                PlaylistCard(model, stringResource(R.string.favorites), favorites.size, 0, null) { open(null) }
            }
            itemsIndexed(playlists, key = { _, list -> list.id.value }) { index, list ->
                val cover = list.tracks.firstNotNullOfOrNull { library.byId[it] }
                PlaylistCard(model, list.name, list.tracks.size, index + 1, cover) { open(list.id.value) }
            }
        }
    }
    if (creating) PlaylistNameDialog(model, playlists, onDismiss = { creating = false })
}

@Composable
private fun PlaylistCard(model: MobileModel, name: String, count: Int, index: Int, cover: com.yp.jupiter.core.Track?, open: () -> Unit) {
    Column(Modifier.focusOutline().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = open)) {
        PlaylistCover(index, Modifier.fillMaxWidth(), model, cover)
        Text(
            name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 9.dp, bottom = 3.dp),
        )
        Text(trackCount(count), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PlaylistCover(index: Int, modifier: Modifier, model: MobileModel, cover: com.yp.jupiter.core.Track?) {
    if (index != 0 && cover != null) {
        Artwork(model.artwork, cover, modifier)
        return
    }
    val colors = MaterialTheme.colorScheme
    val gradient = when {
        index == 0 && colors.isLight -> listOf(Color(0xFFE0E6EC), Color(0xFFCBD4DF))
        index == 0 -> listOf(Color(0xFF31363B), Color(0xFF17191C))
        index % 3 == 1 -> listOf(Color(0xFF34455C), Color(0xFF151D2A))
        index % 3 == 2 -> listOf(Color(0xFF76594D), Color(0xFF30262B))
        else -> listOf(Color(0xFF54486C), Color(0xFF22202C))
    }
    Box(
        modifier.aspectRatio(1f).background(Brush.linearGradient(gradient), MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (index == 0) JupiterIcons.Heart else JupiterIcons.Music, null, Modifier.size(48.dp),
            tint = if (index == 0) colors.primary else Color.White,
        )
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
    val details: @Composable () -> Unit = {
        Text(
            if (id == null) stringResource(R.string.favorites) else list?.name.orEmpty(),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp).semantics { heading() },
        )
        Text(trackCount(members.size), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    val header: @Composable () -> Unit = {
        val cover = if (id == null) 0 else 1
        if (wide) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlaylistCover(cover, Modifier.fillMaxWidth(.36f), model, tracks.firstOrNull())
                Column(Modifier.weight(1f)) { details() }
            }
        } else {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                PlaylistCover(cover, Modifier.fillMaxWidth(.46f).padding(vertical = 10.dp), model, tracks.firstOrNull())
                details()
            }
        }
        if (members.isNotEmpty()) FlowRow(
            Modifier.fillMaxWidth().padding(vertical = if (wide) 8.dp else 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = { model.play(playable) }, enabled = playable.isNotEmpty()) {
                Icon(JupiterIcons.Play, null)
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.play))
            }
            TextButton(onClick = { model.play(playable, shuffled = true) }, enabled = playable.isNotEmpty()) {
                Text(stringResource(R.string.shuffle), color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    val songs: @Composable () -> Unit = {
        TrackList(model, tracks, playlist = list) {
            if (!wide) header()
            if (members.isEmpty()) {
                MusicPrompt(
                    stringResource(R.string.empty_playlist), stringResource(R.string.add_from_menu), icon = if (id == null) JupiterIcons.Heart else JupiterIcons.Music,
                )
            }
        }
    }
    if (wide) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.fillMaxWidth(.39f).verticalScroll(rememberScrollState()).padding(top = 8.dp)) { header() }
            Box(Modifier.weight(1f)) { songs() }
        }
    } else {
        songs()
    }
}
