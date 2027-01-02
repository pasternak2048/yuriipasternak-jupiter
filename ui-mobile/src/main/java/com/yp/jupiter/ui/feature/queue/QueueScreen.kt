package com.yp.jupiter.ui.feature.queue

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.QueueState
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.DestructiveButton
import com.yp.jupiter.ui.designsystem.components.DialogAction
import com.yp.jupiter.ui.designsystem.components.GroupDivider
import com.yp.jupiter.ui.designsystem.components.LocalFeedback
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.feature.collection.PlaylistNameDialog
import com.yp.jupiter.ui.feature.home.HomeFeature
import com.yp.jupiter.ui.feature.scan.MusicPrompt
import com.yp.jupiter.ui.shared.ReorderRows
import kotlinx.coroutines.flow.first

@Composable
internal fun QueueTools(model: MobileModel) {
    val player = model.playback
    val playback = player.state.collectAsStateWithLifecycle()
    val count by remember(playback) { derivedStateOf { playback.value.queue.order.size } }
    var saving by rememberSaveable { mutableStateOf(false) }
    if (saving) {
        val lists by model.collection.playlists.collectAsStateWithLifecycle()
        val ids = remember {
            val queue = playback.value.queue
            val tracks = queue.entries.associate { it.id to it.track }
            queue.order.mapNotNull { tracks[it] }.distinct()
        }
        PlaylistNameDialog(model, lists, initial = ids) { saving = false }
    }
    var menu by remember { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    ActionIcon(JupiterIcons.Shuffle, stringResource(R.string.shuffle), enabled = count > 1) {
        player.send(PlaybackCommand.ShuffleQueue)
    }
    Box {
        ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.queue_options), enabled = count > 0) {
            menu = true
        }
        if (menu) ThemedDialog(stringResource(R.string.queue_options), { menu = false },
            sheet = true, actions = { CancelButton { menu = false } }) {
            PopupBody {
                DialogAction(stringResource(R.string.save_queue), icon = JupiterIcons.ListIcon) {
                    menu = false
                    saving = true
                }
                GroupDivider()
                DialogAction(stringResource(R.string.clear), icon = JupiterIcons.Trash, destructive = true) {
                    menu = false
                    confirm = true
                }
            }
        }
    }
    if (confirm) ThemedDialog(stringResource(R.string.queue_clear_title), { confirm = false }, actions = {
        CancelButton { confirm = false }
        DestructiveButton(stringResource(R.string.clear)) {
            confirm = false
            player.send(PlaybackCommand.Clear)
        }
    }) {
        PopupBody { Text(stringResource(R.string.queue_clear_hint)) }
    }
}

private suspend fun LazyListState.centerEntry(index: Int, entry: EntryId, animate: Boolean) {
    if (index < 0) return
    val visible = layoutInfo.visibleItemsInfo.any { it.key == entry.value }
    if (!visible) scrollToItem(index)
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.key == entry.value } ?: return
    val delta = item.offset + item.size / 2f - (info.viewportStartOffset + info.viewportEndOffset) / 2f
    if (animate && visible) animateScrollBy(delta) else scrollBy(delta)
}

@Composable
internal fun QueueScreen(model: MobileModel, library: LibraryView, onBack: () -> Unit) {
    val player = model.playback
    val playback = player.state.collectAsStateWithLifecycle()
    val queue by remember(playback) { derivedStateOf { playback.value.queue } }
    val playing by remember(playback) { derivedStateOf { playback.value.playing } }
    val currentTrack by remember(playback) { derivedStateOf { playback.value.track } }
    val current = queue.current
    // Start near the centered viewport so the first layout decodes fewer offscreen rows.
    val preceding = if (LocalWideLayout.current) 1 else 3
    val list = remember(player) { LazyListState((queue.order.indexOf(current) - preceding).coerceAtLeast(0)) }
    var following by remember { mutableStateOf(true) }
    var opened by remember { mutableStateOf(false) }
    val offscreen by remember(list, current) {
        derivedStateOf { current != null && list.layoutInfo.visibleItemsInfo.none { it.key == current.value } }
    }
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) following = false
        }
    }
    LaunchedEffect(current, following, queue.revision) {
        if (current == null || !following) return@LaunchedEffect
        snapshotFlow { list.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        list.centerEntry(queue.order.indexOf(current), current, animate = opened)
        opened = true
    }

    val byEntry = remember(queue.entries) { queue.entries.associateBy { it.id } }
    val snackbar = LocalFeedback.current
    var undo by remember { mutableStateOf<PlaybackCommand.RestoreRemoved?>(null) }
    val removed = stringResource(R.string.queue_removed)
    val restore = stringResource(R.string.queue_undo)
    LaunchedEffect(queue.revision, undo) {
        val pending = undo ?: return@LaunchedEffect
        snackbar.currentSnackbarData?.dismiss()
        if (queue.revision < pending.revision) return@LaunchedEffect
        if (pending.revision == queue.revision && pending.entry.id !in byEntry &&
            snackbar.showSnackbar(removed, actionLabel = restore, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed
        ) player.send(pending)
        undo = null
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.section)) {
        if (LocalWideLayout.current && queue.order.isNotEmpty()) currentTrack?.let { track ->
            Box(Modifier.fillMaxWidth(.36f).fillMaxHeight().padding(bottom = 12.dp)) {
                HomeFeature(model, track, wide = true, onOpen = onBack)
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            QueueRows(queue, list, onDrag = { following = false }, move = { player.send(it) }) { index, id ->
                val entry = byEntry.getValue(id)
                fun moveTo(target: Int) {
                    following = false
                    player.send(PlaybackCommand.Move(id, target, queue.revision))
                }
                QueueItem(
                    model, library.byId[entry.track], id == current, playing,
                    onPlay = { following = true; player.send(PlaybackCommand.Select(id)) },
                    onRemove = {
                        undo = PlaybackCommand.RestoreRemoved(entry, index, queue.revision + 1, queue.entries.indexOf(entry))
                        player.send(PlaybackCommand.Remove(id, queue.revision))
                    },
                    up = if (index > 0) ({ moveTo(index - 1) }) else null,
                    down = if (index < queue.order.lastIndex) ({ moveTo(index + 1) }) else null,
                )
            }
            if (offscreen && !following && undo == null) {
                ElevatedButton(onClick = { following = true },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = JupiterSpacing.related).heightIn(min = JupiterSpacing.touch)) {
                    Icon(JupiterIcons.Spectrum, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.queue_return))
                }
            }
        }
    }
}

// Keep the gesture on the list so it survives recycling the source row during edge scrolling.
// Send a single revision-checked move on drop, leaving the actual queue untouched on cancel.
@Composable
private fun QueueRows(
    queue: QueueState,
    list: LazyListState,
    onDrag: () -> Unit,
    move: (PlaybackCommand.Move) -> Unit,
    row: @Composable (Int, EntryId) -> Unit,
) {
    ReorderRows(queue.order, list, queue.revision, { it.value }, onDrag = onDrag,
        move = { from, to -> move(PlaybackCommand.Move(queue.order[from], to, queue.revision)) },
        empty = { MusicPrompt(stringResource(R.string.empty_queue), stringResource(R.string.add_from_library)) },
        row = row)
}
