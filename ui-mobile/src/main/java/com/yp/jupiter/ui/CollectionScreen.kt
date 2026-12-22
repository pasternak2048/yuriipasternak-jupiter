package com.yp.jupiter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
    val favorites by model.favorites.collectAsStateWithLifecycle()
    val playlists by model.playlists.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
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
            PlaylistCard(stringResource(R.string.favorites), favorites.size, 0) { open(null) }
        }
        itemsIndexed(playlists, key = { _, list -> list.id.value }) { index, list ->
            PlaylistCard(list.name, list.tracks.size, index + 1) { open(list.id.value) }
        }
    }
    if (creating) NewPlaylist(model, playlists, onDismiss = { creating = false })
}

@Composable
private fun PlaylistCard(name: String, count: Int, index: Int, open: () -> Unit) {
    Column(Modifier.focusOutline().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = open)) {
        PlaylistCover(index, Modifier.fillMaxWidth())
        Text(
            name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 9.dp, bottom = 3.dp),
        )
        Text(trackCount(count), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PlaylistCover(index: Int, modifier: Modifier) {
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
internal fun PlaylistScreen(model: MobileModel, library: LibraryView, id: Long?, onBack: () -> Unit) {
    val favorites by model.favorites.collectAsStateWithLifecycle()
    val playlists by model.playlists.collectAsStateWithLifecycle()
    val list = playlists.firstOrNull { it.id.value == id }
    val members = if (id == null) favorites else list?.tracks.orEmpty()
    val tracks = remember(library, members) { library.ordered(members) }
    val playable = remember(tracks) { tracks.filter { it.available } }
    TrackList(model, tracks) {
        BackAction(R.string.tab_collection, onBack)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            PlaylistCover(if (id == null) 0 else 1, Modifier.fillMaxWidth(0.55f).padding(vertical = 10.dp))
            Text(
                if (id == null) stringResource(R.string.favorites) else list?.name.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp).semantics { heading() },
            )
            Text(trackCount(members.size), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { model.play(playable) }, enabled = playable.isNotEmpty()) {
                Icon(JupiterIcons.Play, null)
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.play))
            }
            TextButton(onClick = { model.play(playable, shuffled = true) }, enabled = playable.isNotEmpty()) {
                Text(stringResource(R.string.shuffle), color = MaterialTheme.colorScheme.onSurface)
            }
        }
        if (members.isEmpty()) {
            MusicPrompt(
                stringResource(R.string.empty_playlist), stringResource(R.string.add_from_menu), icon = JupiterIcons.Heart,
            )
        }
    }
}
