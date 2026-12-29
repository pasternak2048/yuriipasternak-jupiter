package com.yp.jupiter.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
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
internal fun Pill(label: String, selected: Boolean, showCheck: Boolean = false, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val panel = if (colors.isLight) colors.surfaceVariant else colors.surfaceContainer
    val fill = animateColorAsState(if (selected) colors.primaryContainer else panel, tween(150), label = "Pill fill")
    val ink = animateColorAsState(if (selected) colors.onPrimaryContainer else colors.onSurface, tween(150), label = "Pill label")
    Box(
        Modifier.heightIn(min = 48.dp).focusOutline().clip(CircleShape)
            .selectable(selected, role = Role.Tab, onClick = onSelect),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.background(fill.value, CircleShape).accentOutline(colors, selected)
                .padding(horizontal = if (showCheck) 10.dp else 13.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showCheck && selected) Icon(JupiterIcons.Check, null, Modifier.size(16.dp), tint = ink.value)
            Text(
                label, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1,
                color = ink.value,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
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
        horizontalArrangement = Arrangement.spacedBy(if (split) 10.dp else 13.dp),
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
        Column(Modifier.weight(1f)) {
            Text(group.name.ifBlank { stringResource(category.fallback) }, fontWeight = FontWeight.Bold,
                modifier = if (category == Category.Artists) Modifier.artistMarquee() else Modifier,
                maxLines = if (category == Category.Artists) 1 else 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(if (pinned) group.key.trimEnd('/') else trackCount(group.tracks.size), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (category == Category.Folders) {
            ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.folder_actions, group.name)) {
                folderTools.open(group.key)
            }
        } else if (!split) Icon(JupiterIcons.ChevronRight, null)
    }
    if (!split) HorizontalDivider(color = colors.outline)
}

@Composable
internal fun SearchField(model: MobileModel, history: SearchHistory, contentWidth: androidx.compose.ui.unit.Dp) {
    val query by model.query.collectAsStateWithLifecycle()
    var showing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun submit(term: String) {
        showing = false
        history.record(term)
        model.query.value = term
        focus.clearFocus()
    }
    androidx.activity.compose.BackHandler(showing) { showing = false }
    Box(Modifier.fillMaxWidth()) {
        InlineFilter(query, stringResource(R.string.search_hint), stringResource(R.string.clear),
            modifier = Modifier.onFocusChanged { showing = it.isFocused && history.entries.isNotEmpty() }
                .pointerInput(history) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        showing = history.entries.isNotEmpty()
                    }
                },
            onQuery = { showing = false; model.query.value = it }, onSubmit = { submit(query) })
        if (showing) RecentDropdown(history, contentWidth, { showing = false }, ::submit)
    }
}

@Composable
internal fun InlineFilter(
    query: String, hint: String, clear: String, modifier: Modifier = Modifier,
    onQuery: (String) -> Unit, onSubmit: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(if (colors.isLight) Color(0xFFE9EDF2) else colors.surfaceContainer, CircleShape)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(JupiterIcons.Search, null, tint = colors.onSurfaceVariant)
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit(); focus.clearFocus() }),
            modifier = modifier.weight(1f).padding(12.dp).semantics { contentDescription = hint },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            decorationBox = { field ->
                Box {
                    if (query.isEmpty()) Text(hint, color = colors.onSurfaceVariant)
                    field()
                }
            },
        )
        if (query.isNotEmpty()) ActionIcon(JupiterIcons.X, clear) { onQuery("") }
    }
}

@Composable
internal fun SearchScreen(model: MobileModel, history: SearchHistory, open: (Category, String) -> Unit) {
    val results by model.results.collectAsStateWithLifecycle()
    // Keep keyed rows mounted until the next search completes.
    val query = results.query
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val focus = LocalFocusManager.current
    val dragging by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragging) { if (dragging) focus.clearFocus() }
    var previous by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (previous != query) list.requestScrollToItem(0)
        previous = query
    }
    val colors = MaterialTheme.colorScheme
    Column {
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
        } else SearchList(model, results, history, list, open)
    }
}
