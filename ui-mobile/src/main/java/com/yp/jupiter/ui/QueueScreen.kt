package com.yp.jupiter.ui

import androidx.compose.animation.core.tween

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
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
    Column(Modifier.fillMaxSize()) {
        FlowRow(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            BackAction(if (queue.current == null) R.string.back else R.string.player, onBack)
            TextButton(onClick = { player.send(PlaybackCommand.ShuffleQueue) }, enabled = !empty) {
                Text(stringResource(R.string.shuffle), color = MaterialTheme.colorScheme.onSurface)
            }
            TextButton(onClick = { player.send(PlaybackCommand.Clear) }, enabled = !empty) {
                Text(stringResource(R.string.clear), color = MaterialTheme.colorScheme.onSurface)
            }
        }
        LazyColumn(Modifier.fillMaxWidth(), state = listState, contentPadding = PaddingValues(bottom = 18.dp)) {
            if (empty) {
                item { MusicPrompt(stringResource(R.string.empty_queue), stringResource(R.string.add_from_library)) }
            }
            itemsIndexed(queue.order, key = { _, entry -> entry.value }) { index, entry ->
                val track = byEntry[entry]?.track?.let { library.byId[it] }
                val title = track?.title ?: stringResource(R.string.unavailable)
                Row(
                    Modifier.fillMaxWidth().animateItem(
                        fadeInSpec = tween(130), placementSpec = tween(210), fadeOutSpec = tween(110),
                    ).padding(vertical = 11.dp),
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
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
