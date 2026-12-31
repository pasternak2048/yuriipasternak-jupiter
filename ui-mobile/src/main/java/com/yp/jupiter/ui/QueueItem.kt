package com.yp.jupiter.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yp.jupiter.core.Track

@Composable
internal fun QueueItem(
    model: MobileModel,
    track: Track?,
    active: Boolean,
    playing: Boolean,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    up: (() -> Unit)?,
    down: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val title = track?.title ?: stringResource(R.string.unavailable)
    val background = if (active) colors.primary.copy(alpha = .09f).compositeOver(colors.surfaceContainer)
        else colors.surface
    val remove by rememberUpdatedState(onRemove)
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    var armed by remember { mutableStateOf(false) }
    var offset by remember { mutableFloatStateOf(0f) }
    var swiping by remember { mutableStateOf(false) }
    val translation = animateFloatAsState(offset, tween(if (swiping) 0 else 160), label = "Queue swipe")
    Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small), contentAlignment = Alignment.CenterEnd) {
        if (swiping || translation.value != 0f) {
            Box(Modifier.matchParentSize().background(if (armed) colors.error else colors.errorContainer))
            Icon(JupiterIcons.X, null, Modifier.padding(end = 16.dp), tint = if (armed) colors.onError else colors.onErrorContainer)
        }
        Row(
            Modifier.fillMaxWidth().graphicsLayer { translationX = translation.value }
                .background(background).drawBehind {
                    if (active) drawRect(colors.primary, size = Size(3.dp.toPx(), size.height))
                }.padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Only the track area handles a swipe. The grip belongs to the list's vertical drag.
            Row(
                Modifier.weight(1f).focusOutline()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { armed = false; swiping = true },
                            onDragCancel = { swiping = false; offset = 0f },
                            onDragEnd = {
                                val dismiss = -offset >= minOf(size.width * .4f, 120.dp.toPx())
                                swiping = false
                                offset = 0f
                                if (dismiss) remove()
                            },
                        ) { change, amount ->
                            change.consume()
                            offset = (offset + amount).coerceIn(-size.width.toFloat(), 0f)
                            val ready = -offset >= minOf(size.width * .4f, 120.dp.toPx())
                            if (ready && !armed) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            armed = ready
                        }
                    }
                    .semantics { selected = active }
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.play), onClick = onPlay)
                    .padding(vertical = if (LocalWideLayout.current) 6.dp else 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (track != null) Artwork(model.artwork, track, Modifier.size(48.dp), thumbnail = true)
                else Icon(JupiterIcons.Music, null, Modifier.size(48.dp).padding(12.dp))
                // Neutral ink stays legible on the tinted surface even with white or black accents.
                TrackText(title, if (track?.available == true) track.artistLabel() else stringResource(R.string.no_access),
                    Modifier.weight(1f))
                if (active) PlayingBars(playing)
                if (track != null && track.durationMs > 0 && LocalDensity.current.fontScale <= 1.4f) {
                    Text(timeLabel(track.durationMs), color = colors.onSurfaceVariant, maxLines = 1,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            QueueGrip(title, up, down, onRemove)
        }
    }
}

@Composable
internal fun QueueGrip(title: String, up: (() -> Unit)?, down: (() -> Unit)?, remove: (() -> Unit)? = null) {
    var expanded by remember { mutableStateOf(false) }
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val label = stringResource(if (remove == null) R.string.playlist_grip else R.string.queue_handle, title)
    Box {
        Canvas(
            Modifier.size(48.dp).focusOutline().clip(MaterialTheme.shapes.medium)
                .semantics { contentDescription = label }
                .clickable(role = Role.Button) { expanded = true },
        ) {
            // Lucide grip-vertical at 24 dp, centered in the 48 dp touch target.
            for (x in -1..1 step 2) for (y in -1..1) {
                drawCircle(tint, 2.dp.toPx(), center + Offset(x * 3.dp.toPx(), y * 7.dp.toPx()))
            }
        }
        JupiterMenu(expanded, onDismissRequest = { expanded = false }) {
            @Composable
            fun Option(text: Int, description: Int, action: () -> Unit) {
                val name = stringResource(description, title)
                DropdownMenuItem(
                    text = { Text(stringResource(text), color = if (text == R.string.queue_remove_label)
                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
                    modifier = Modifier.semantics { contentDescription = name },
                    onClick = { expanded = false; action() },
                )
            }
            if (up != null) Option(R.string.queue_up_label, R.string.move_up, up)
            if (down != null) Option(R.string.queue_down_label, R.string.queue_move_down, down)
            if (remove != null) Option(R.string.queue_remove_label, R.string.remove_from_queue, remove)
        }
    }
}
