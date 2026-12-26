package com.yp.jupiter.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class Category(@StringRes val title: Int, @StringRes val fallback: Int) {
    Artists(R.string.artists, R.string.unknown_artist),
    Albums(R.string.albums, R.string.unknown_album),
    Tracks(R.string.tracks, R.string.tracks),
    Genres(R.string.genres, R.string.unknown_genre),
    Folders(R.string.folders, R.string.unknown_folder),
}

internal data class Group(val key: String, val name: String, val tracks: List<Track>)

internal data class FolderContents(val folders: List<Group>, val songs: List<Track>)

// A trailing slash separates path components ("Rock/" never matches "Rockabilly/").
internal fun LibraryView.folderContents(parent: String): FolderContents {
    val children = linkedMapOf<String, MutableList<Track>>()
    val songs = mutableListOf<Track>()
    for (track in tracks) {
        val path = track.folder.trim('/') + "/"
        if (!path.startsWith(parent)) continue
        if (path == parent) songs += track
        else {
            val name = path.substring(parent.length).substringBefore('/')
            children.getOrPut(name) { mutableListOf() }.add(track)
        }
    }
    val folders = children.map { (name, entries) -> Group("$parent$name/", name, entries) }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    songs.sortWith(compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.fileName }
        .thenBy { it.fileName }.thenBy { it.id.value })
    return FolderContents(folders, songs)
}

internal fun LibraryView.groupBy(category: Category): List<Group> {
    if (category == Category.Folders) return folderContents("").folders
    if (category == Category.Tracks) return emptyList()
    val groups = tracks.groupBy {
        when (category) {
            Category.Artists -> it.artist to ""
            Category.Albums -> it.album to it.albumArtist
            Category.Genres -> it.genre to ""
            Category.Folders, Category.Tracks -> error("Not a metadata group")
        }
    }
    return groups.map { (identity, entries) ->
        val (name, artist) = identity
        val title = if (artist.isNotEmpty()) "$name · $artist" else name
        val ordered = if (category == Category.Albums) {
            entries.sortedWith(compareBy(Track::discNumber, Track::trackNumber, { it.id.value }))
        } else entries
        Group("${name.length}:$name$artist", title, ordered)
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}

@Composable
private fun groups(library: LibraryView, category: Category): List<Group> {
    val groups by produceState(emptyList<Group>(), library, category) {
        value = withContext(Dispatchers.Default) { library.groupBy(category) }
    }
    return groups
}

@Composable
internal fun LibraryScreen(
    model: MobileModel,
    library: LibraryView,
    category: Category,
    onSelect: (Category) -> Unit,
    onGroup: (String) -> Unit,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup()
                .padding(top = 2.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Category.entries.forEach {
                Pill(stringResource(it.title), category == it) { onSelect(it) }
            }
        }
        key(category) {
            if (category == Category.Tracks) {
                TrackList(model, library.tracks)
            } else {
                val groups = groups(library, category)
                LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 18.dp)) {
                    items(groups, key = { it.key }) { group ->
                        GroupRow(group, category) { onGroup(group.key) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Pill(label: String, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val panel = if (colors.isLight) colors.surfaceVariant else colors.surfaceContainer
    val fill = animateColorAsState(if (selected) colors.primaryContainer else panel, tween(150), label = "Pill fill")
    val ink = animateColorAsState(if (selected) colors.onPrimaryContainer else colors.onSurface, tween(150), label = "Pill label")
    Box(
        Modifier.heightIn(min = 48.dp).focusOutline().clip(CircleShape)
            .selectable(selected, role = Role.Tab, onClick = onSelect),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            modifier = Modifier.background(fill.value, CircleShape).accentOutline(colors, selected)
                .padding(horizontal = 13.dp, vertical = 8.dp),
            fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1,
            color = ink.value,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun GroupRow(group: Group, category: Category, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().focusOutline().clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            when (category) {
                Category.Artists -> JupiterIcons.UserRound
                Category.Folders -> JupiterIcons.Folder
                else -> JupiterIcons.Music
            },
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(48.dp).background(colors.surfaceContainer, MaterialTheme.shapes.small).padding(12.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(group.name.ifBlank { stringResource(category.fallback) }, fontWeight = FontWeight.Bold)
            Text(trackCount(group.tracks.size), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Icon(JupiterIcons.ChevronRight, null)
    }
    HorizontalDivider(color = colors.outline)
}

@Composable
internal fun GroupScreen(
    model: MobileModel,
    library: LibraryView,
    category: Category,
    groupKey: String,
    onBack: () -> Unit,
    onFolder: (String) -> Unit,
) {
    if (category == Category.Folders) {
        key(groupKey) {
            val contents by produceState(FolderContents(emptyList(), emptyList()), library) {
                value = withContext(Dispatchers.Default) { library.folderContents(groupKey) }
            }
            TrackList(model, contents.songs, beforeTracks = {
                items(contents.folders, key = { it.key }) { child ->
                    GroupRow(child, category) { onFolder(child.key) }
                }
            }) {
                BackAction(onBack = onBack)
                SectionTitle(groupKey.trimEnd('/').ifBlank { stringResource(category.fallback) })
            }
        }
        return
    }
    val group = groups(library, category).firstOrNull { it.key == groupKey }
    TrackList(model, group?.tracks.orEmpty()) {
        BackAction(R.string.tab_library, onBack)
        if (group != null) SectionTitle(group.name.ifBlank { stringResource(category.fallback) })
    }
}

@Composable
internal fun SearchScreen(model: MobileModel, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val query by model.query.collectAsStateWithLifecycle()
    val results by model.results.collectAsStateWithLifecycle()
    val hint = stringResource(R.string.search_hint)
    val focus = LocalFocusManager.current
    Column {
        BackAction(onBack = onBack)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .background(if (colors.isLight) Color(0xFFE9EDF2) else colors.surfaceContainer, CircleShape)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(JupiterIcons.Search, null, tint = colors.onSurfaceVariant)
            BasicTextField(
                value = query,
                onValueChange = { model.query.value = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.weight(1f).padding(12.dp).semantics { contentDescription = hint },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                decorationBox = { field ->
                    Box {
                        if (query.isEmpty()) Text(hint, color = colors.onSurfaceVariant)
                        field()
                    }
                },
            )
            if (query.isNotEmpty()) ActionIcon(JupiterIcons.X, stringResource(R.string.clear)) {
                model.query.value = ""
            }
        }
        Spacer(Modifier.height(8.dp))
        if (results.isEmptyFor(query)) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.search_empty), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.search_tip), color = colors.onSurfaceVariant)
                androidx.compose.material3.TextButton(onClick = { model.query.value = "" }) {
                    Text(stringResource(R.string.clear_search))
                }
            }
        } else key(query) { TrackList(model, results.forQuery(query)) }
    }
}
