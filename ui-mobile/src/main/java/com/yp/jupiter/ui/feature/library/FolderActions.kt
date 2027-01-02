package com.yp.jupiter.ui.feature.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.DialogAction
import com.yp.jupiter.ui.designsystem.components.PopupActionHeight
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.feature.collection.PlaylistNameDialog
import com.yp.jupiter.ui.shared.trackCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class FolderTools(val favorites: Set<String>, val open: (String) -> Unit)

// Match whole path components, including nested favorites at the library root.
internal fun LibraryView.favoriteFolders(paths: Set<String>): List<Group> {
    if (paths.isEmpty()) return emptyList()
    val groups = mutableMapOf<String, MutableList<Track>>()
    for (track in tracks) {
        var path = track.folder.trim('/')
        while (path.isNotEmpty()) {
            val key = "$path/"
            if (key in paths) groups.getOrPut(key) { mutableListOf() }.add(track)
            path = path.substringBeforeLast('/', "")
        }
    }
    return groups.map { (key, songs) -> Group(key, key.dropLast(1).substringAfterLast('/'), songs) }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}

internal fun LibraryView.playlistTracks(path: String, nested: Boolean): List<TrackId> =
    tracks.filter {
        val folder = it.folder.trim('/') + "/"
        if (nested) folder.startsWith(path) else folder == path
    }.sortedWith(compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.folder.trim('/') }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.fileName }
        .thenBy { it.fileName }.thenBy { it.id.value }).map { it.id }.distinct()

@Composable
internal fun FolderDialog(
    model: MobileModel, library: LibraryView, path: String, favorite: Boolean,
    toggle: () -> Unit, dismiss: () -> Unit,
) {
    var creating by rememberSaveable(path) { mutableStateOf(false) }
    val name = path.dropLast(1).substringAfterLast('/')
    if (!creating) {
        ThemedDialog(name, dismiss, sheet = true, actions = { CancelButton(dismiss) }) {
            PopupBody {
                DialogAction(stringResource(if (favorite) R.string.folder_remove else R.string.folder_add),
                    icon = if (favorite) JupiterIcons.HeartFilled else JupiterIcons.Heart) {
                    toggle()
                    dismiss()
                }
                DialogAction(stringResource(R.string.folder_create), icon = JupiterIcons.Plus) { creating = true }
            }
        }
        return
    }
    val playlists by model.collection.playlists.collectAsStateWithLifecycle()
    var nested by rememberSaveable(path) { mutableStateOf(false) }
    val ids by key(path, nested) {
        produceState<List<TrackId>?>(null, library) {
            value = withContext(Dispatchers.Default) { library.playlistTracks(path, nested) }
        }
    }
    PlaylistNameDialog(model, playlists, initial = ids.orEmpty(), folderName = name, options = {
        Row(Modifier.fillMaxWidth().heightIn(min = PopupActionHeight).toggleable(nested, role = Role.Switch) { nested = it },
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(stringResource(R.string.folder_nested))
                ids?.let {
                    Text(if (it.isEmpty()) stringResource(R.string.folder_empty) else trackCount(it.size),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Switch(checked = nested, onCheckedChange = null)
        }
    }, onDismiss = dismiss)
}
