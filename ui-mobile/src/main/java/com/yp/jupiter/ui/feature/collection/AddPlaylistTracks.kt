package com.yp.jupiter.ui.feature.collection

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yp.jupiter.core.Playlist
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.shared.TrackText
import com.yp.jupiter.ui.shared.artistLabel

@Composable
internal fun AddPlaylistTracks(model: MobileModel, library: LibraryView, list: Playlist, dismiss: () -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var ids by rememberSaveable { mutableStateOf(longArrayOf()) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val checked = remember(ids) { ids.toSet() }
    val candidates = remember(list.tracks, library) {
        val members = list.tracks.toSet()
        library.tracks.filterNot { it.id in members }
    }
    val matches = remember(candidates, search) {
        val term = search.trim()
        if (term.isEmpty()) candidates else candidates.filter {
            it.title.contains(term, true) || it.artist.contains(term, true) || it.album.contains(term, true)
        }
    }
    ThemedDialog(stringResource(R.string.collection_add_tracks), dismiss, editor = LocalWideLayout.current, actions = {
        CancelButton(dismiss)
        if (candidates.isNotEmpty()) Button(enabled = ids.isNotEmpty(), onClick = {
            val available = candidates.associateBy { it.id.value }
            val additions = ids.asSequence().mapNotNull { available[it]?.id }.toList()
            if (additions.isNotEmpty()) model.collection.replaceTracks(list, list.tracks + additions) {
                model.feedback.notifyUser(R.string.list_updated)
            }
            dismiss()
        }) { Text(stringResource(R.string.collection_add_count, ids.size)) }
    }) {
        if (candidates.isEmpty()) Caption(stringResource(R.string.collection_all_added))
        else {
            OutlinedTextField(search, { search = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
                trailingIcon = {
                    if (search.isNotEmpty()) ActionIcon(JupiterIcons.X, stringResource(R.string.clear_search)) { search = "" }
                })
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                if (matches.isEmpty()) item { Caption(stringResource(R.string.search_empty)) }
                items(matches, key = { it.id.value }) { track ->
                    val id = track.id.value
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).focusOutline()
                        .toggleable(id in checked, role = Role.Checkbox) {
                            ids = (if (it) checked + id else checked - id).toLongArray()
                        }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Checkbox(id in checked, null)
                        TrackText(track.title, track.artistLabel(), Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
