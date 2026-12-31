package com.yp.jupiter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.Track
import kotlin.math.sin

@Composable
internal fun LibraryTracks(
    model: MobileModel,
    tracks: List<Track>,
    title: String?,
    compact: Boolean,
    folderTools: FolderTools,
    folders: List<Group> = emptyList(),
    onFolder: (String) -> Unit = {},
    folderQueue: List<Track>? = null,
    list: LazyListState = rememberLazyListState(),
    order: LibraryOrder = LibraryOrder.Default,
    albumOrder: Boolean = false,
    counts: Map<com.yp.jupiter.core.TrackId, Long> = emptyMap(),
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val dateFormat = remember(context) { android.text.format.DateFormat.getDateFormat(context) }
    val labels = remember(tracks, folders, folderQueue != null, order, albumOrder) {
        buildList {
            // The first lazy item is the toolbar, not a track.
            add("")
            folders.forEach { add(it.name) }
            tracks.forEachIndexed { i, track ->
                add(when {
                    folderQueue != null -> track.fileName.ifBlank { track.title }
                    albumOrder -> track.trackNumber.takeIf { it > 0 }?.toString() ?: (i + 1).toString()
                    order == LibraryOrder.Artist || order == LibraryOrder.ArtistDescending -> track.artist
                    order != LibraryOrder.Default && order != LibraryOrder.Descending -> (i + 1).toString()
                    else -> track.title
                })
            }
            if (size > 1) this[0] = this[1]
        }
    }
    var selectedIds by rememberSaveable { mutableStateOf(longArrayOf()) }
    val ids = remember(selectedIds) { selectedIds.toSet() }
    // Preserve the visible order (including filename order in folders), not the order of taps.
    val selection = remember(tracks, ids) {
        if (ids.isEmpty()) emptyList() else tracks.filter { it.id.value in ids && it.available }
    }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val selecting = choosing || selection.isNotEmpty()
    var picking by rememberSaveable { mutableStateOf(false) }
    fun clear() { choosing = false; selectedIds = longArrayOf() }
    fun toggle(id: Long) {
        selectedIds = (if (id in ids) ids - id else ids + id).toLongArray()
    }
    if (picking && selection.isNotEmpty()) PlaylistPicker(model, selection, { picking = false }) {
        picking = false
        clear()
    }
    BackHandler(selecting) { clear() }
    val playback = model.playback.state.collectAsStateWithLifecycle()
    val current by remember(playback) { derivedStateOf { playback.value.track?.id } }
    val playing by remember(playback) { derivedStateOf { playback.value.playing } }
    var menu by rememberSaveable { mutableStateOf<Long?>(null) }
    val wide = LocalWideLayout.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        if (selecting) {
            Row(
                Modifier.fillMaxWidth().background(colors.surfaceContainer, MaterialTheme.shapes.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActionIcon(JupiterIcons.X, stringResource(R.string.cancel)) { clear() }
                Text(stringResource(R.string.tracks_selected, selection.size), Modifier.weight(1f))
                ActionIcon(JupiterIcons.Play, stringResource(R.string.play_selected), enabled = selection.isNotEmpty()) {
                    model.play(selection)
                    clear()
                }
                ActionIcon(JupiterIcons.ListIcon, stringResource(R.string.add_to_playlist), enabled = selection.isNotEmpty()) { picking = true }
                ActionIcon(JupiterIcons.Plus, stringResource(R.string.append_selected), enabled = selection.isNotEmpty()) {
                    model.playback.send(PlaybackCommand.AppendAll(selection.map { it.id }))
                    model.notifyUser(R.string.queued_message)
                    clear()
                }
            }
        }
        FastScroll(list, labels) {
            LazyColumn(Modifier.fillMaxWidth(), state = list, contentPadding = PaddingValues(bottom = 18.dp)) {
                item(key = "header") {
                    if (!selecting) Row(
                        Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            if (!title.isNullOrBlank()) Text(
                                title, Modifier.slowMarquee().semantics { heading() }, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium,
                            )
                            if (tracks.isNotEmpty()) Text(
                                trackCount(tracks.size), color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (tracks.isNotEmpty()) {
                            ActionIcon(JupiterIcons.Check, stringResource(R.string.browse_select_tracks)) { choosing = true }
                            ActionIcon(JupiterIcons.Play, stringResource(R.string.library_play_all)) { model.play(tracks) }
                            ActionIcon(JupiterIcons.Shuffle, stringResource(R.string.shuffle_all)) {
                                model.play(tracks, shuffled = true)
                            }
                        }
                    }
                }
                items(folders, key = { it.key }) { folder ->
                    GroupRow(folder, Category.Folders, folderTools) { clear(); onFolder(folder.key) }
                }
                itemsIndexed(tracks, key = { _, track -> track.id.value }) { index, track ->
                    val id = track.id.value
                    val checked = id in ids
                    val active = current == track.id
                    Row(
                        Modifier.fillMaxWidth().focusOutline()
                            .then(if (checked) Modifier.background(colors.primary.copy(alpha = .14f), MaterialTheme.shapes.small) else Modifier)
                            .semantics { if (selecting) selected = checked }
                            .combinedClickable(
                                enabled = track.available, role = Role.Button,
                                onLongClickLabel = stringResource(R.string.select_track),
                                onLongClick = { toggle(id) },
                                onClickLabel = if (selecting) null else stringResource(R.string.play),
                                onClick = {
                                    when {
                                        selecting -> toggle(id)
                                        folderQueue != null -> model.play(folderQueue, folderQueue.indexOf(track))
                                        else -> model.play(tracks, index)
                                    }
                                },
                            ).padding(vertical = trackRowPadding()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                    ) {
                        Artwork(model.artwork, track, Modifier.size(48.dp), thumbnail = true)
                        TrackText(track.title, track.artistLabel(), Modifier.weight(1f), active = active && !checked)
                        if (wide && !compact) {
                            Text(track.album.ifBlank { stringResource(R.string.unknown_album) }, Modifier.weight(.68f).slowMarquee(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        if (!selecting && (!wide || !compact)) {
                            val value = when (order) {
                                LibraryOrder.YearAscending, LibraryOrder.YearDescending -> track.year.takeIf { it > 0 }?.toString()
                                LibraryOrder.Newest, LibraryOrder.Oldest -> track.addedAtMs.takeIf { it > 0 }?.let { dateFormat.format(java.util.Date(it)) }
                                LibraryOrder.MostPlayed, LibraryOrder.LeastPlayed -> (counts[track.id] ?: 0L).toString()
                                else -> track.durationMs.takeIf { it > 0 }?.let { timeLabel(it) }
                            }
                            Text(value ?: "—", color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (selecting) {
                            Checkbox(checked, onCheckedChange = null, modifier = Modifier.padding(horizontal = 8.dp))
                        } else {
                            if (active && playing) PlayingBars()
                            ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.track_actions, track.title)) {
                                menu = id
                            }
                        }
                    }
                    HorizontalDivider(color = colors.outline)
                }
            }
        }
    }
    menu?.let { id -> tracks.firstOrNull { it.id.value == id }?.let { TrackActions(model, it) { menu = null } } }
}

@Composable
internal fun PlayingBars(playing: Boolean = true) {
    val color = MaterialTheme.colorScheme.primary
    val description = stringResource(if (playing) R.string.playing else R.string.queue_paused)
    val phase = if (playing && android.animation.ValueAnimator.areAnimatorsEnabled()) {
        rememberInfiniteTransition(label = "Playing").animateFloat(
            0f, 6.2831855f, infiniteRepeatable(tween(980, easing = LinearEasing)), label = "Bar phase",
        )
    } else null
    Canvas(Modifier.size(16.dp).semantics { stateDescription = description }) {
        repeat(3) { i ->
            val x = size.width * (i + 1) / 4f
            val height = size.height * (.28f + .14f * sin((phase?.value ?: 0f) + i * 2f))
            drawLine(color, Offset(x, center.y - height), Offset(x, center.y + height), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
