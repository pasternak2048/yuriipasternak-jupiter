package com.yp.jupiter.ui.feature.track

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yp.jupiter.core.Playlist
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.LocalFeedback
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.components.slowMarquee
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.shared.Artwork
import com.yp.jupiter.ui.shared.QueueGrip
import com.yp.jupiter.ui.shared.ReorderRows
import com.yp.jupiter.ui.shared.TrackText
import com.yp.jupiter.ui.shared.artistLabel
import com.yp.jupiter.ui.shared.timeLabel
import com.yp.jupiter.ui.shared.trackRowPadding
import kotlinx.coroutines.launch

@Composable
internal fun TrackList(
    model: MobileModel,
    tracks: List<Track>,
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    playlist: Playlist? = null,
    visibleCount: Int = tracks.size,
    onResult: () -> Unit = {},
    afterTracks: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {},
    beforeTracks: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {},
    playlistTools: (@Composable (() -> Unit) -> Unit)? = null,
    header: @Composable () -> Unit = {},
) {
    var menuTrack by rememberSaveable { mutableStateOf<Long?>(null) }
    val wide = LocalWideLayout.current
    var selectedIds by rememberSaveable(playlist?.id?.value) { mutableStateOf(longArrayOf()) }
    val ids = remember(selectedIds) { selectedIds.toSet() }
    var selectingManually by rememberSaveable(playlist?.id?.value) { mutableStateOf(false) }
    val selecting = ids.isNotEmpty() || selectingManually
    fun cancelSelection() {
        selectingManually = false
        selectedIds = longArrayOf()
    }
    fun toggle(id: Long) { selectedIds = (if (id in ids) ids - id else ids + id).toLongArray() }
    BackHandler(selecting) { cancelSelection() }
    val snack = LocalFeedback.current
    val scope = rememberCoroutineScope()
    val removed = stringResource(R.string.playlist_removed)
    val undo = stringResource(R.string.queue_undo)
    fun remove(keys: Set<Long>) {
        val original = playlist ?: return
        val remaining = original.tracks.filterNot { it.value in keys }
        cancelSelection()
        snack.currentSnackbarData?.dismiss()
        model.collection.replaceTracks(original, remaining) {
            scope.launch {
                if (snack.showSnackbar(removed, undo, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                    model.collection.replaceTracks(original.copy(tracks = remaining), original.tracks)
                }
            }
        }
    }
    fun move(from: Int, to: Int) {
        val original = playlist ?: return
        val order = original.tracks.toMutableList()
        val source = order.indexOf(tracks[from].id)
        val target = order.indexOf(tracks[to].id)
        if (source < 0 || target < 0) return
        order.add(target, order.removeAt(source))
        snack.currentSnackbarData?.dismiss()
        model.collection.replaceTracks(original, order)
    }
    val row: @Composable (Int, Track) -> Unit = { index, track ->
            val checked = track.id.value in ids
            Row(
                Modifier.fillMaxWidth().focusOutline()
                    .then(if (checked) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = .14f)) else Modifier)
                    .semantics { if (selecting) selected = checked }
                    .combinedClickable(
                        enabled = track.available || playlist != null, role = Role.Button,
                        onLongClickLabel = stringResource(R.string.select_track),
                        onLongClick = if (playlist == null) null else ({ toggle(track.id.value) }),
                        onClickLabel = if (selecting) null else stringResource(R.string.play),
                        onClick = {
                            if (selecting || !track.available) toggle(track.id.value)
                            else { onResult(); model.play(tracks, index) }
                        },
                    )
                    .padding(vertical = trackRowPadding()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Artwork(model.artwork, track, Modifier.size(48.dp), thumbnail = true)
                TrackText(
                    track.title, if (track.available) track.artistLabel() else stringResource(R.string.no_access),
                    Modifier.weight(1f),
                )
                if (wide && playlist == null) {
                    val muted = MaterialTheme.colorScheme.onSurfaceVariant
                    Text(
                        track.album.ifBlank { stringResource(R.string.unknown_album) },
                        Modifier.weight(.68f).slowMarquee(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = muted, style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        if (track.durationMs > 0) timeLabel(track.durationMs) else "—",
                        maxLines = 1, color = muted, style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (selecting) {
                    Checkbox(checked, onCheckedChange = { toggle(track.id.value) })
                } else {
                    ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.track_actions, track.title)) {
                        onResult()
                        menuTrack = track.id.value
                    }
                    if (playlist != null && tracks.size > 1) QueueGrip(track.title,
                        if (index > 0) ({ move(index, index - 1) }) else null,
                        if (index < tracks.lastIndex) ({ move(index, index + 1) }) else null)
                }
            }
    }
    if (playlist == null) {
        LazyColumn(Modifier.fillMaxWidth(), state = listState, contentPadding = PaddingValues(bottom = 18.dp)) {
            item(key = "header") { header() }
            beforeTracks()
            itemsIndexed(tracks.subList(0, visibleCount), key = { _, track -> track.id.value }) { index, track ->
                row(index, track)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
            afterTracks()
        }
    } else Box(Modifier.fillMaxSize()) {
        Column {
            if (selecting) Row(verticalAlignment = Alignment.CenterVertically) {
                ActionIcon(JupiterIcons.X, stringResource(R.string.cancel)) { cancelSelection() }
                Text(stringResource(R.string.tracks_selected, ids.size), Modifier.weight(1f))
                TextButton(onClick = { remove(ids) }, enabled = ids.isNotEmpty()) { Text(stringResource(R.string.remove_from_playlist)) }
            }
            ReorderRows(tracks, listState, playlist.tracks, { it.id.value }, move = ::move,
                header = {
                    if (!selecting) {
                        header()
                        playlistTools?.invoke { selectingManually = true }
                    }
                }, enabled = !selecting, row = row)
        }
    }
    menuTrack?.let { id ->
        tracks.firstOrNull { it.id.value == id }?.let {
            TrackActions(model, it, if (playlist == null) null else ({ remove(setOf(id)) })) { menuTrack = null }
        }
    }
}
