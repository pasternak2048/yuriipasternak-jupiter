package com.yp.jupiter.ui.feature.collection

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.Playlist
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.DestructiveButton
import com.yp.jupiter.ui.designsystem.components.DialogAction
import com.yp.jupiter.ui.designsystem.components.GroupDivider
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.shared.TrackHeader
import java.text.Normalizer

internal fun validName(name: String, playlists: List<Playlist>): Boolean {
    fun key(s: String) = Normalizer.normalize(s.trim(), Normalizer.Form.NFC).lowercase()
    val normalized = key(name)
    return normalized.isNotEmpty() && normalized != "улюблені" && normalized != "favorites" &&
        playlists.none { key(it.name) == normalized }
}

@Composable
internal fun PlaylistMenu(model: MobileModel, id: Long, onDelete: () -> Unit) {
    val playlists by model.collection.playlists.collectAsStateWithLifecycle()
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
        DestructiveButton(stringResource(R.string.confirm_delete)) {
            confirming = false
            model.collection.deletePlaylist(playlist.id)
            onDelete()
        }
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
        if (existing == null) model.collection.createPlaylist(name.trim(), initial) {
            model.feedback.notifyUser(R.string.list_saved)
        } else model.collection.renamePlaylist(existing.id, name.trim())
        (onCreated ?: onDismiss)()
    }
    val title = titleRes ?: when {
        copyName != null -> R.string.duplicate_playlist
        existing != null -> R.string.rename_playlist
        else -> R.string.new_playlist
    }
    ThemedDialog(stringResource(title), onDismiss, editor = LocalWideLayout.current || titleRes == R.string.playlist_import, actions = {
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
internal fun PlaylistPicker(model: MobileModel, tracks: List<Track>, onDismiss: () -> Unit, onAdded: () -> Unit) {
    val playlists by model.collection.playlists.collectAsStateWithLifecycle()
    val updated: () -> Unit = {
        model.feedback.notifyUser(R.string.list_updated)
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
                    if (ids.size == 1) model.collection.addToList(list.id, ids.first(), updated)
                    else model.collection.replaceTracks(list, (list.tracks + ids).distinct(), updated)
                    onAdded()
                }
            }
        }
    }
}
