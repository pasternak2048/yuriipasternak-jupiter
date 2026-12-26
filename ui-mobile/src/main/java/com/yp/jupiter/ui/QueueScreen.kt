package com.yp.jupiter.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.QueueState
import kotlinx.coroutines.flow.first

@Composable
internal fun QueueScreen(model: MobileModel, library: LibraryView, onBack: () -> Unit) {
    val player = model.playback
    val playback = player.state.collectAsStateWithLifecycle()
    val queue by remember(playback) { derivedStateOf { playback.value.queue } }
    // Resolve the current occurrence once per opening, then let the user scroll freely.
    val listState = remember(player) {
        val index = queue.current?.let { queue.order.indexOf(it) } ?: 0
        LazyListState(firstVisibleItemIndex = index.coerceAtLeast(0))
    }
    LaunchedEffect(listState) {
        val current = queue.current ?: return@LaunchedEffect
        val layout = snapshotFlow { listState.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        val row = layout.visibleItemsInfo.firstOrNull { it.key == current.value } ?: return@LaunchedEffect
        val middle = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
        listState.scrollBy(row.offset + row.size / 2f - middle)
    }
    val byEntry = remember(queue.entries) { queue.entries.associateBy { it.id } }
    val empty = queue.order.isEmpty()
    val wide = LocalWideLayout.current
    val currentTrack by remember(playback) { derivedStateOf { playback.value.track } }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        if (wide && !empty) currentTrack?.let { current ->
            val artist = current.artistLabel()
            val label = stringResource(R.string.open_player) + ", " + current.title + ", " + artist
            BoxWithConstraints(
                Modifier.fillMaxWidth(.32f).fillMaxHeight().focusOutline()
                    .clickable(role = Role.Button, onClick = onBack)
                    .clearAndSetSemantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                val edge = minOf(maxWidth, (maxHeight - 72.dp).coerceAtLeast(0.dp), 288.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (edge >= 64.dp) Artwork(model.catalog, current, Modifier.size(edge))
                    TrackText(current.title, artist)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            FlowRow(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
                TextButton(onClick = { player.send(PlaybackCommand.ShuffleQueue) }, enabled = !empty) {
                    Text(stringResource(R.string.shuffle), color = MaterialTheme.colorScheme.onSurface)
                }
                TextButton(onClick = { player.send(PlaybackCommand.Clear) }, enabled = !empty) {
                    Text(stringResource(R.string.clear), color = MaterialTheme.colorScheme.onSurface)
                }
            }
            QueueRows(queue, listState, { player.send(it) }) { index, entry ->
                val track = byEntry[entry]?.track?.let { library.byId[it] }
                val title = track?.title ?: stringResource(R.string.unavailable)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = if (wide) 6.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).focusOutline()
                            .semantics { selected = entry == queue.current }
                            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.play)) {
                                player.send(PlaybackCommand.Select(entry))
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (track != null) Artwork(model.catalog, track, Modifier.size(48.dp), thumbnail = true)
                        TrackText(
                            title, if (track?.available == true) track.artistLabel() else stringResource(R.string.no_access),
                            Modifier.weight(1f), active = entry == queue.current,
                        )
                    }
                    ActionIcon(JupiterIcons.ArrowUp, stringResource(R.string.move_up, title), enabled = index > 0) {
                        player.send(PlaybackCommand.Move(entry, index - 1, queue.revision))
                    }
                    ActionIcon(JupiterIcons.X, stringResource(R.string.remove_from_queue, title)) {
                        player.send(PlaybackCommand.Remove(entry, queue.revision))
                    }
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
    move: (PlaybackCommand.Move) -> Unit,
    row: @Composable (Int, EntryId) -> Unit,
) {
    var source by remember(queue.revision) { mutableIntStateOf(-1) }
    var finger by remember { mutableFloatStateOf(0f) }
    var grab by remember { mutableFloatStateOf(0f) }
    val target by remember(list, queue.revision) {
        derivedStateOf {
            if (source < 0) -1 else list.layoutInfo.visibleItemsInfo.firstOrNull {
                finger < it.offset + it.size
            }?.index ?: list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        }
    }
    val scroll by remember(list, queue.revision) {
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
    LaunchedEffect(list, queue.revision, scroll != 0f) {
        if (scroll == 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = ((now - last) / 1_000_000_000f).coerceAtMost(.05f)
            list.scrollBy(scroll * seconds)
            last = now
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        LazyColumn(
            Modifier.fillMaxWidth().pointerInput(list, queue.revision) {
                if (queue.order.size < 2) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    val item = list.layoutInfo.visibleItemsInfo.firstOrNull {
                        press.position.y >= it.offset && press.position.y < it.offset + it.size
                    } ?: return@awaitEachGesture
                    finger = press.position.y
                    grab = finger - item.offset
                    source = item.index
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
                                    move(PlaybackCommand.Move(queue.order[source], to, queue.revision))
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
            if (queue.order.isEmpty()) {
                item { MusicPrompt(stringResource(R.string.empty_queue), stringResource(R.string.add_from_library)) }
            }
            itemsIndexed(queue.order, key = { _, entry -> entry.value }) { index, entry ->
                Column(
                    Modifier.animateItem(
                        fadeInSpec = tween(130), placementSpec = tween(210), fadeOutSpec = tween(110),
                    ).drawWithContent {
                        if (index != source) drawContent()
                        if (index == target && index != source) {
                            val y = if (index < source) 0f else size.height
                            drawLine(accent, Offset(0f, y), Offset(size.width, y), 3.dp.toPx())
                        }
                    }
                ) {
                    row(index, entry)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }
        }
        if (source in queue.order.indices) {
            Box(
                Modifier.graphicsLayer {
                    translationY = (finger - grab).coerceIn(0f, (list.layoutInfo.viewportSize.height - size.height).coerceAtLeast(0f))
                    alpha = .9f
                    shadowElevation = 6.dp.toPx()
                }.background(MaterialTheme.colorScheme.surfaceContainer)
                    .clearAndSetSemantics {}
            ) { row(source, queue.order[source]) }
        }
    }
}
