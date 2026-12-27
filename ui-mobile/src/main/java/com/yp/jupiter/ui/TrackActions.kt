package com.yp.jupiter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.Playlist
import com.yp.jupiter.core.Track
import java.text.Normalizer

@Composable
internal fun ThemedDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text(
                    title, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                    modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
                )
                content()
            }
        }
    }
}

internal fun validName(name: String, playlists: List<Playlist>): Boolean {
    fun key(s: String) = Normalizer.normalize(s.trim(), Normalizer.Form.NFC).lowercase()
    val normalized = key(name)
    return normalized.isNotEmpty() && normalized != "улюблені" && normalized != "favorites" &&
        playlists.none { key(it.name) == normalized }
}

@Composable
internal fun PlaylistMenu(model: MobileModel, id: Long, onDelete: () -> Unit) {
    val playlists by model.playlists.collectAsStateWithLifecycle()
    val playlist = playlists.firstOrNull { it.id.value == id } ?: return
    var expanded by remember(id) { mutableStateOf(false) }
    var confirming by rememberSaveable(id) { mutableStateOf(false) }
    var copying by rememberSaveable(id) { mutableStateOf(false) }
    var editing by rememberSaveable(id) { mutableStateOf(false) }
    Box {
        ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.playlist_actions)) { expanded = true }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = {
                expanded = false
                editing = true
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.duplicate_playlist)) }, onClick = {
                expanded = false
                copying = true
            })
            DropdownMenuItem(text = {
                Text(stringResource(R.string.delete_playlist), color = MaterialTheme.colorScheme.error)
            }, onClick = {
                expanded = false
                confirming = true
            })
        }
    }
    if (confirming) Dialog(onDismissRequest = { confirming = false }) {
        val colors = MaterialTheme.colorScheme
        Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(JupiterIcons.CircleAlert, null, tint = colors.error)
                    Text(stringResource(R.string.delete_playlist), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                }
                Text(stringResource(R.string.delete_playlist_confirm, playlist.name), color = colors.onSurfaceVariant)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    CancelButton { confirming = false }
                    Button(colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
                        onClick = {
                            confirming = false
                            model.deletePlaylist(playlist.id)
                            onDelete()
                        }) { Text(stringResource(R.string.confirm_delete)) }
                }
            }
        }
    }
    if (copying) PlaylistNameDialog(model, playlists, initial = playlist.tracks, copyName = playlist.name) { copying = false }
    if (editing) PlaylistNameDialog(model, playlists, playlist) { editing = false }
}

@Composable
internal fun PlaylistNameDialog(
    model: MobileModel, playlists: List<Playlist>, existing: Playlist? = null,
    initial: List<com.yp.jupiter.core.TrackId> = emptyList(), copyName: String? = null,
    folderName: String? = null, options: (@Composable () -> Unit)? = null,
    onCreated: (() -> Unit)? = null, onDismiss: () -> Unit,
) {
    val suggestion = copyName?.let { stringResource(R.string.copy_name, it) }
    var name by rememberSaveable(existing?.id?.value) { mutableStateOf(existing?.name ?: folderName ?: suggestion.orEmpty()) }
    val others = remember(playlists, existing) { playlists.filterNot { it.id == existing?.id } }
    val valid = validName(name, others)
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(JupiterIcons.ListIcon, null, tint = colors.onSurfaceVariant)
                    Text(stringResource(if (copyName != null) R.string.duplicate_playlist else if (existing == null) R.string.new_playlist else R.string.rename_playlist), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                }
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    label = { Text(stringResource(R.string.playlist_name)) },
                    isError = name.isNotEmpty() && !valid,
                )
                options?.invoke()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically) {
                    CancelButton(onDismiss)
                    Button(enabled = valid && (folderName == null || initial.isNotEmpty()) && name.trim() != existing?.name, onClick = {
                        if (existing == null) model.createPlaylist(name.trim(), initial)
                        else model.renamePlaylist(existing.id, name.trim())
                        (onCreated ?: onDismiss)()
                    }) { Text(stringResource(if (existing == null) R.string.create else R.string.rename)) }
                }
            }
        }
    }
}

@Composable
private fun CancelButton(onDismiss: () -> Unit) {
    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
}

private enum class Prompt { Actions, Add, Info, Sleep }

@Composable
internal fun TrackActions(
    model: MobileModel, track: Track, onRemove: (() -> Unit)? = null,
    browse: ((Track, Category) -> Unit)? = null, onDismiss: () -> Unit,
) {
    var prompt by rememberSaveable(track.id.value) { mutableStateOf(Prompt.Actions) }
    val favorites by model.favorites.collectAsStateWithLifecycle()
    fun enqueue(next: Boolean) {
        model.playback.send(PlaybackCommand.Enqueue(track.id, next))
        onDismiss()
    }
    when (prompt) {
        Prompt.Sleep -> SleepTimerDialog(model, onDismiss)
        Prompt.Actions -> Dialog(onDismissRequest = onDismiss) {
            val liked = track.id in favorites
            val colors = MaterialTheme.colorScheme
            Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
                    Row(
                        Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Artwork(model.artwork, track, Modifier.size(48.dp), thumbnail = true)
                        TrackText(track.title, track.artistLabel(), Modifier.weight(1f).semantics { heading() })
                    }
                    HorizontalDivider(Modifier.padding(8.dp), color = colors.outlineVariant)
                    DialogAction(
                        stringResource(R.string.favorite), checked = liked,
                        icon = if (liked) JupiterIcons.HeartFilled else JupiterIcons.Heart,
                    ) {
                        model.favorite(track.id)
                        onDismiss()
                    }
                    if (browse != null) {
                        SleepAction(model) { prompt = Prompt.Sleep }
                        DialogAction(stringResource(R.string.go_artist), icon = JupiterIcons.UserRound) {
                            onDismiss()
                            browse(track, Category.Artists)
                        }
                        DialogAction(stringResource(R.string.go_album), icon = JupiterIcons.Music) {
                            onDismiss()
                            browse(track, Category.Albums)
                        }
                    }
                    DialogAction(stringResource(R.string.play_next), enabled = track.available,
                        icon = JupiterIcons.SkipForward) { enqueue(next = true) }
                    DialogAction(stringResource(R.string.append), enabled = track.available,
                        icon = JupiterIcons.ListIcon) { enqueue(next = false) }
                    DialogAction(stringResource(R.string.add_to_playlist), icon = JupiterIcons.Plus) { prompt = Prompt.Add }
                    if (onRemove != null) {
                        DialogAction(stringResource(R.string.remove_from_playlist), icon = JupiterIcons.X) {
                            onRemove()
                            onDismiss()
                        }
                    }
                    HorizontalDivider(Modifier.padding(8.dp), color = colors.outlineVariant)
                    DialogAction(stringResource(R.string.track_info), icon = JupiterIcons.Info) { prompt = Prompt.Info }
                    Box(Modifier.align(Alignment.End)) { CancelButton(onDismiss) }
                }
            }
        }
        Prompt.Add -> PlaylistPicker(model, listOf(track), onDismiss, onDismiss)
        Prompt.Info -> TrackInfo(model, track, onDismiss)
    }
}

@Composable
internal fun DialogAction(
    label: String,
    checked: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).focusOutline().semantics { selected = checked }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            val colors = MaterialTheme.colorScheme
            Icon(icon, null, Modifier.padding(start = 8.dp, end = 16.dp).size(22.dp),
                tint = if (checked) colors.primary else colors.onSurfaceVariant.copy(alpha = if (enabled) 1f else .5f))
        }
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.6f))
        if (checked && icon == null) Icon(JupiterIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun TrackInfo(model: MobileModel, track: Track, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.track_info), Modifier.padding(vertical = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Artwork(model.artwork, track, Modifier.size(48.dp), thumbnail = true)
                        Column(Modifier.weight(1f)) {
                            Text(track.title, fontWeight = FontWeight.Bold)
                            Text(track.artistLabel(), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(Modifier.padding(top = 16.dp), color = colors.outlineVariant)
                    InfoLine(R.string.album, track.album)
                    InfoLine(R.string.album_artist, track.albumArtist)
                    InfoLine(R.string.genre, track.genre)
                    InfoLine(R.string.folder, track.folder)
                    InfoLine(R.string.type, track.mimeType)
                    if (track.durationMs > 0) InfoLine(R.string.duration, timeLabel(track.durationMs))
                    if (track.discNumber > 0) InfoLine(R.string.disc_number, track.discNumber.toString())
                    if (track.trackNumber > 0) InfoLine(R.string.track_number, track.trackNumber.toString())
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.close))
                }
            }
        }
    }
}

@Composable
private fun InfoLine(label: Int, text: String) {
    if (text.isBlank()) return
    Text(
        stringResource(label), Modifier.padding(top = 10.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(text)
}


@Composable
internal fun PlaylistPicker(model: MobileModel, tracks: List<Track>, onDismiss: () -> Unit, onAdded: () -> Unit) {
    val playlists by model.playlists.collectAsStateWithLifecycle()
    val ids = remember(tracks) { tracks.map { it.id } }
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        PlaylistNameDialog(model, playlists, initial = ids, onCreated = onAdded) { creating = false }
        return
    }
    Dialog(onDismissRequest = onDismiss) {
        val colors = MaterialTheme.colorScheme
        Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    item {
                        Text(stringResource(R.string.add_to_playlist),
                            Modifier.padding(8.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleMedium)
                        if (tracks.size == 1) Row(
                            Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Artwork(model.artwork, tracks.first(), Modifier.size(48.dp), thumbnail = true)
                            TrackText(tracks.first().title, tracks.first().artistLabel(), Modifier.weight(1f).semantics { heading() })
                        }
                        HorizontalDivider(Modifier.padding(8.dp), color = colors.outlineVariant)
                        DialogAction(stringResource(R.string.new_playlist), icon = JupiterIcons.Plus) {
                            creating = true
                        }
                    }
                    items(playlists, key = { it.id.value }) { list ->
                        val included = remember(ids, list.tracks) { list.tracks.toHashSet().containsAll(ids) }
                        DialogAction(list.name, checked = included, enabled = !included,
                            icon = if (included) JupiterIcons.Check else JupiterIcons.ListIcon) {
                            if (ids.size == 1) model.addToList(list.id, ids.first())
                            else model.replaceTracks(list, (list.tracks + ids).distinct())
                            onAdded()
                        }
                    }
                }
                Box(Modifier.align(Alignment.End)) { CancelButton(onDismiss) }
            }
        }
    }
}
