package com.yp.jupiter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.Playlist
import com.yp.jupiter.core.Track
import java.text.Normalizer
import kotlin.math.roundToInt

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
    var exporting by rememberSaveable(id) { mutableStateOf(false) }
    if (exporting) ExportPlaylist(model, playlist) { exporting = false }
    var editing by rememberSaveable(id) { mutableStateOf(false) }
    ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.playlist_actions)) { expanded = true }
    if (expanded) ThemedDialog(playlist.name, { expanded = false }, sheet = true,
        actions = { CancelButton { expanded = false } }) {
        PopupBody {
            DialogAction(stringResource(R.string.rename), icon = JupiterIcons.Rename) {
                expanded = false
                editing = true
            }
            DialogAction(stringResource(R.string.duplicate_playlist), icon = JupiterIcons.Copy) {
                expanded = false
                copying = true
            }
            DialogAction(stringResource(R.string.playlist_export), icon = JupiterIcons.FileOutput) {
                expanded = false
                exporting = true
            }
            GroupDivider()
            DialogAction(stringResource(R.string.delete_playlist), icon = JupiterIcons.Trash, destructive = true) {
                expanded = false
                confirming = true
            }
        }
    }
    if (confirming) ThemedDialog(stringResource(R.string.delete_playlist), { confirming = false }, actions = {
        CancelButton { confirming = false }
        val colors = MaterialTheme.colorScheme
        Button(colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
            onClick = {
                confirming = false
                model.deletePlaylist(playlist.id)
                onDelete()
            }) { Text(stringResource(R.string.confirm_delete)) }
    }) {
        PopupBody {
            Text(stringResource(R.string.delete_playlist_confirm, playlist.name),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    onCreated: (() -> Unit)? = null, titleRes: Int? = null, onDismiss: () -> Unit,
) {
    val suggestion = copyName?.let { stringResource(R.string.copy_name, it) }
    var name by rememberSaveable(existing?.id?.value) { mutableStateOf(existing?.name ?: folderName ?: suggestion.orEmpty()) }
    val others = remember(playlists, existing) { playlists.filterNot { it.id == existing?.id } }
    val valid = validName(name, others)
    val canSave = valid && (folderName == null || initial.isNotEmpty()) && name.trim() != existing?.name
    fun save() {
        if (!canSave) return
        if (existing == null) model.createPlaylist(name.trim(), initial) {
            model.notifyUser(R.string.list_saved)
        } else model.renamePlaylist(existing.id, name.trim())
        (onCreated ?: onDismiss)()
    }
    val title = titleRes ?: when {
        copyName != null -> R.string.duplicate_playlist
        existing != null -> R.string.rename_playlist
        else -> R.string.new_playlist
    }
    ThemedDialog(stringResource(title), onDismiss, editor = titleRes == R.string.playlist_import, actions = {
        CancelButton(onDismiss)
        Button(enabled = canSave, onClick = ::save) {
            Text(stringResource(if (existing == null) R.string.create else R.string.rename))
        }
    }) {
        PopupBody {
            OutlinedTextField(
                name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
                label = { Text(stringResource(R.string.playlist_name)) },
                isError = name.isNotEmpty() && !valid,
            )
            if (options != null) {
                Spacer(Modifier.height(JupiterSpacing.card))
                options()
            }
        }
    }
}

@Composable
internal fun CancelButton(onDismiss: () -> Unit) {
    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
}

private enum class Prompt { Actions, Add, Info, Sleep, Edit }

@Composable
internal fun TrackActions(
    model: MobileModel, track: Track, onRemove: (() -> Unit)? = null,
    browse: ((Track, Category) -> Unit)? = null, openSound: (() -> Unit)? = null,
    openLyrics: (() -> Unit)? = null, onDismiss: () -> Unit,
) {
    var prompt by rememberSaveable(track.id.value) { mutableStateOf(Prompt.Actions) }
    val favorites by model.favorites.collectAsStateWithLifecycle()
    fun enqueue(next: Boolean) {
        model.playback.send(PlaybackCommand.Enqueue(track.id, next))
        model.notifyUser(if (next) R.string.next_message else R.string.queued_message)
        onDismiss()
    }
    when (prompt) {
        Prompt.Sleep -> SleepTimerDialog(model, onDismiss)
        Prompt.Actions -> JupiterPopup(onDismiss, sheet = true, actions = { CancelButton(onDismiss) },
            header = { TrackHeader(model, track) }) {
            val liked = track.id in favorites
            PopupBody {
                DialogAction(stringResource(R.string.play_next), enabled = track.available,
                    icon = JupiterIcons.SkipForward) { enqueue(next = true) }
                DialogAction(stringResource(R.string.append), enabled = track.available,
                    icon = JupiterIcons.ListIcon) { enqueue(next = false) }
                if (openLyrics != null) DialogAction(stringResource(R.string.lyrics), icon = JupiterIcons.Music) {
                    onDismiss()
                    openLyrics()
                }
                if (openSound != null) DialogAction(stringResource(R.string.sound), icon = JupiterIcons.SlidersHorizontal) {
                    onDismiss()
                    openSound()
                }
                if (browse != null) SleepAction(model) { prompt = Prompt.Sleep }
                GroupDivider()
                DialogAction(stringResource(R.string.favorite), checked = liked,
                    icon = if (liked) JupiterIcons.HeartFilled else JupiterIcons.Heart) {
                    model.favorite(track.id)
                    onDismiss()
                }
                DialogAction(stringResource(R.string.add_to_playlist), icon = JupiterIcons.Plus) { prompt = Prompt.Add }
                GroupDivider()
                if (browse != null) {
                    DialogAction(stringResource(R.string.go_artist), icon = JupiterIcons.UserRound) {
                        onDismiss()
                        browse(track, Category.Artists)
                    }
                    DialogAction(stringResource(R.string.go_album), icon = JupiterIcons.Music) {
                        onDismiss()
                        browse(track, Category.Albums)
                    }
                }
                DialogAction(stringResource(R.string.track_info), icon = JupiterIcons.Info) { prompt = Prompt.Info }
                DialogAction(stringResource(R.string.tags_edit), icon = JupiterIcons.Rename) { prompt = Prompt.Edit }
                if (onRemove != null) {
                    GroupDivider()
                    DialogAction(stringResource(R.string.remove_from_playlist), icon = JupiterIcons.X, destructive = true) {
                        onRemove()
                        onDismiss()
                    }
                }
            }
        }
        Prompt.Add -> PlaylistPicker(model, listOf(track), onDismiss, onDismiss)
        Prompt.Info -> TrackInfo(model, track, onDismiss)
        Prompt.Edit -> TagEditor(model, track, onDismiss)
    }
}

@Composable
private fun TrackHeader(model: MobileModel, track: Track) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Artwork(model.artwork, track, Modifier.size(56.dp), thumbnail = true)
        TrackText(track.title, track.artistLabel(), Modifier.weight(1f).semantics { heading() })
    }
}

@Composable
internal fun DialogAction(
    label: String,
    checked: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    scrollLabel: Boolean = false,
    detail: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = PopupActionHeight).focusOutline().semantics { selected = checked }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            val colors = MaterialTheme.colorScheme
            Icon(icon, null, Modifier.size(22.dp),
                tint = if (destructive) colors.error else if (checked) colors.primary else colors.onSurfaceVariant.copy(alpha = if (enabled) 1f else .5f))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, if (scrollLabel) Modifier.slowMarquee() else Modifier,
            maxLines = if (scrollLabel) 1 else Int.MAX_VALUE, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.6f))
            if (detail != null) Caption(detail)
        }
        if (checked && icon == null) Icon(JupiterIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun TrackInfo(model: MobileModel, track: Track, onDismiss: () -> Unit) {
    val quality by produceState<com.yp.jupiter.core.AudioQuality?>(null, track) {
        value = if (track.available) model.catalog.audioQuality(track.id) else null
    }
    ThemedDialog(stringResource(R.string.track_info), onDismiss, actions = {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
    }) {
        PopupBody {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Artwork(model.artwork, track, Modifier.size(56.dp), thumbnail = true)
                androidx.compose.foundation.text.selection.SelectionContainer(Modifier.weight(1f)) {
                    TrackText(track.title, track.artistLabel())
                }
            }
            Spacer(Modifier.height(12.dp))
            GroupDivider()
            InfoLine(R.string.type, quality?.format ?: track.mimeType)
            quality?.let { audio ->
                audio.bitrate?.let { InfoLine(R.string.audio_bitrate, stringResource(R.string.audio_kbps, (it / 1000.0).roundToInt())) }
                audio.sampleRate?.let { InfoLine(R.string.audio_rate, stringResource(R.string.audio_hz, it)) }
                audio.bitDepth?.let { InfoLine(R.string.audio_depth, stringResource(R.string.audio_bits, it)) }
                audio.channels?.let {
                    InfoLine(R.string.audio_channels, when (it) {
                        1 -> stringResource(R.string.audio_mono)
                        2 -> stringResource(R.string.audio_stereo)
                        else -> it.toString()
                    })
                }
            }
            InfoLine(R.string.album, track.album)
            InfoLine(R.string.album_artist, track.albumArtist)
            InfoLine(R.string.genre, track.genre)
            InfoLine(R.string.folder, track.folder)
            if (track.fileName.isNotBlank()) InfoLine(R.string.maintenance_file, track.fileName)
            if (track.year > 0) InfoLine(R.string.maintenance_year, track.year.toString())
            if (track.durationMs > 0) InfoLine(R.string.duration, timeLabel(track.durationMs))
            if (track.discNumber > 0) InfoLine(R.string.disc_number, track.discNumber.toString())
            if (track.trackNumber > 0) InfoLine(R.string.track_number, track.trackNumber.toString())
        }
    }
}

@Composable
private fun InfoLine(label: Int, text: String) {
    if (text.isBlank()) return
    Column(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}


@Composable
internal fun PlaylistPicker(model: MobileModel, tracks: List<Track>, onDismiss: () -> Unit, onAdded: () -> Unit) {
    val playlists by model.playlists.collectAsStateWithLifecycle()
    val updated: () -> Unit = {
        model.notifyUser(R.string.list_updated)
    }
    val ids = remember(tracks) { tracks.map { it.id } }
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        PlaylistNameDialog(model, playlists, initial = ids, onCreated = onAdded) { creating = false }
        return
    }
    ThemedDialog(stringResource(R.string.add_to_playlist), onDismiss, sheet = true,
        actions = { CancelButton(onDismiss) }) {
        LazyColumn(Modifier.fillMaxWidth()) {
            if (tracks.size == 1) item {
                TrackHeader(model, tracks.first())
                Spacer(Modifier.height(12.dp))
            }
            item {
                DialogAction(stringResource(R.string.new_playlist), icon = JupiterIcons.Plus) { creating = true }
            }
            items(playlists, key = { it.id.value }) { list ->
                val included = remember(ids, list.tracks) { list.tracks.toHashSet().containsAll(ids) }
                DialogAction(list.name, checked = included, enabled = !included, scrollLabel = true,
                    icon = if (included) JupiterIcons.Check else JupiterIcons.ListIcon) {
                    if (ids.size == 1) model.addToList(list.id, ids.first(), updated)
                    else model.replaceTracks(list, (list.tracks + ids).distinct(), updated)
                    onAdded()
                }
            }
        }
    }
}
