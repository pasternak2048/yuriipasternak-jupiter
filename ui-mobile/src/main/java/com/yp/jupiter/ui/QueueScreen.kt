package com.yp.jupiter.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.QueueState
import kotlinx.coroutines.flow.first

@Composable
internal fun QueueRemaining(model: MobileModel, library: LibraryView) {
    val playback = model.playback.state.collectAsStateWithLifecycle()
    val queue by remember(playback) { derivedStateOf { playback.value.queue } }
    val total = remember(queue, library) {
        val start = queue.order.indexOf(queue.current)
        if (start < 0) 0L else {
            val tracks = queue.entries.associate { it.id to it.track }
            queue.order.subList(start, queue.order.size).sumOf { id ->
                library.byId[tracks[id]]?.takeIf { it.available }?.durationMs?.coerceAtLeast(0L) ?: 0L
            }
        }
    }
    if (total <= 0) return
    val seconds by remember(total, playback) {
        derivedStateOf { (total - playback.value.positionMs).coerceAtLeast(0L) / 1000 }
    }
    val duration = if (seconds < 3600) timeLabel(seconds * 1000)
        else "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    Text(stringResource(R.string.remaining_queue, duration), style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
}

@Composable
internal fun QueueTools(model: MobileModel) {
    val player = model.playback
    val playback = player.state.collectAsStateWithLifecycle()
    val count by remember(playback) { derivedStateOf { playback.value.queue.order.size } }
    var saving by rememberSaveable { mutableStateOf(false) }
    if (saving) {
        val lists by model.playlists.collectAsStateWithLifecycle()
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
        TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) }
        Button(onClick = { confirm = false; player.send(PlaybackCommand.Clear) },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError)) { Text(stringResource(R.string.clear)) }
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
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).heightIn(min = 48.dp)) {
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

@Composable
internal fun <T> ReorderRows(
    rows: List<T>, list: LazyListState, revision: Any, itemKey: (T) -> Any,
    onDrag: () -> Unit = {}, move: (Int, Int) -> Unit,
    header: (@Composable () -> Unit)? = null, empty: (@Composable () -> Unit)? = null,
    enabled: Boolean = true, row: @Composable (Int, T) -> Unit,
) {
    val offset = if (header == null) 0 else 1
    val drop by rememberUpdatedState(move)
    var source by remember(revision) { mutableIntStateOf(-1) }
    var finger by remember { mutableFloatStateOf(0f) }
    var grab by remember { mutableFloatStateOf(0f) }
    val target by remember(list, revision) {
        derivedStateOf {
            if (source < 0) -1 else (list.layoutInfo.visibleItemsInfo.firstOrNull {
                finger < it.offset + it.size
            }?.index ?: list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1).minus(offset).coerceAtLeast(0)
        }
    }
    val scroll by remember(list, revision) {
        derivedStateOf {
            if (source < 0) return@derivedStateOf 0f
            val layout = list.layoutInfo
            val rowHeight = layout.visibleItemsInfo.firstOrNull()?.size ?: return@derivedStateOf 0f
            val edge = minOf(layout.viewportSize.height / 4f, rowHeight.toFloat())
            val speed = finger - finger.coerceIn(edge, layout.viewportEndOffset - edge)
            if (speed < 0 && list.canScrollBackward || speed > 0 && list.canScrollForward) {
                speed.coerceIn(-edge, edge) * 10f
            } else 0f
        }
    }
    LaunchedEffect(list, revision, scroll != 0f) {
        if (scroll == 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = ((now - last) / 1_000_000_000f).coerceAtMost(.05f)
            list.scrollBy(scroll * seconds)
            last = now
        }
    }
    val haptic = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val accent = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        LazyColumn(
            Modifier.fillMaxWidth().pointerInput(list, revision, rtl, enabled) {
                if (!enabled || rows.size < 2) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val item = list.layoutInfo.visibleItemsInfo.firstOrNull {
                        down.position.y >= it.offset && down.position.y < it.offset + it.size
                    } ?: return@awaitEachGesture
                    if (item.index < offset) return@awaitEachGesture
                    val fromEnd = if (rtl) down.position.x else size.width - down.position.x
                    val press = if (fromEnd <= 48.dp.toPx()) {
                        // Let a tap open the menu. Claim a drag before the list consumes it.
                        var change = down
                        while (kotlin.math.abs(change.position.y - down.position.y) < viewConfiguration.touchSlop) {
                            change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                                ?: return@awaitEachGesture
                            if (!change.pressed || change.isConsumed || change.id != down.id) return@awaitEachGesture
                        }
                        change.consume()
                        change
                    } else if (offset > 0) return@awaitEachGesture else awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    finger = press.position.y
                    grab = down.position.y - item.offset
                    source = item.index - offset
                    onDrag()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    try {
                        // After the hold, claim movement before the list starts normal scrolling.
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial)
                                .changes.singleOrNull() ?: break
                            if (change.id != press.id || change.isConsumed) break
                            finger = change.position.y
                            change.consume()
                            if (!change.pressed) {
                                val to = target
                                if (to >= 0 && source != to) {
                                    drop(source, to)
                                }
                                break
                            }
                        }
                    } finally {
                        source = -1
                    }
                }
            },
            state = list, contentPadding = PaddingValues(bottom = 18.dp),
        ) {
            if (header != null) item(key = "header") { header() }
            if (rows.isEmpty() && empty != null) item { empty() }
            itemsIndexed(rows, key = { _, entry -> itemKey(entry) }) { index, entry ->
                Column(
                    Modifier.animateItem(
                        fadeInSpec = tween(130), placementSpec = tween(210), fadeOutSpec = tween(110),
                    ).drawWithContent {
                        if (index != source) drawContent()
                        if (index == target && index != source) {
                            val y = if (index < source) 2.dp.toPx() else size.height - 2.dp.toPx()
                            drawLine(accent, Offset(0f, y), Offset(size.width, y), 3.dp.toPx())
                        }
                    }
                ) {
                    row(index, entry)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }
        }
        if (source in rows.indices) {
            Box(
                Modifier.graphicsLayer {
                    translationY = (finger - grab).coerceIn(0f, (list.layoutInfo.viewportSize.height - size.height).coerceAtLeast(0f))
                    alpha = .98f
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    clip = true
                    shadowElevation = 12.dp.toPx()
                }.background(MaterialTheme.colorScheme.surfaceContainer)
                    .clearAndSetSemantics {}
            ) { row(source, rows[source]) }
        }
    }
}
