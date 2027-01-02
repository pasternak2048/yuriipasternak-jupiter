package com.yp.jupiter.ui.feature.library

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.shared.TrackText
import com.yp.jupiter.ui.shared.trackCount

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
        .sortedWith(compareBy(naturalName) { it.name })
    songs.sortWith(compareBy<Track, String>(naturalName) { it.fileName }
        .thenBy { it.fileName }.thenBy { it.id.value })
    return FolderContents(folders, songs)
}

internal fun groupId(name: String, artist: String = "") = "${name.length}:$name$artist"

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
        Group(groupId(name, artist), title, ordered)
    }.sortedWith(compareBy(naturalName) { it.name })
}

@Composable
internal fun GroupRow(group: Group, category: Category, folderTools: FolderTools, selected: Boolean? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pinned = category == Category.Folders && group.key in folderTools.favorites
    val split = selected != null
    val active = selected == true
    val shape = MaterialTheme.shapes.small
    val row = Modifier.fillMaxWidth()
    Row(
        if (split) row.padding(vertical = 2.dp).clip(shape)
            .background(if (active) colors.primary.copy(alpha = .12f) else Color.Transparent)
            .then(if (active) Modifier.border(1.dp, colors.primary.copy(alpha = .55f), shape) else Modifier)
            .focusOutline().selectable(active, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
        else row.focusOutline().clickable(role = Role.Button, onClick = onClick).padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(if (split) 10.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            when (category) {
                Category.Artists -> JupiterIcons.UserRound
                Category.Folders -> if (pinned) JupiterIcons.HeartFilled else JupiterIcons.Folder
                else -> JupiterIcons.Music
            },
            contentDescription = null,
            tint = if (active) colors.onPrimaryContainer else colors.primary,
            modifier = Modifier.size(if (split) 36.dp else 48.dp)
                .background(if (active) colors.primaryContainer else colors.surfaceContainer, shape)
                .padding(if (split) 8.dp else 12.dp),
        )
        TrackText(
            group.name.ifBlank { stringResource(category.fallback) },
            if (pinned) group.key.trimEnd('/') else trackCount(group.tracks.size),
            Modifier.weight(1f),
        )
        if (category == Category.Folders) {
            ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.folder_actions, group.name)) {
                folderTools.open(group.key)
            }
        } else if (!split) Icon(JupiterIcons.ChevronRight, null)
    }
    if (!split) HorizontalDivider(color = colors.outline)
}
