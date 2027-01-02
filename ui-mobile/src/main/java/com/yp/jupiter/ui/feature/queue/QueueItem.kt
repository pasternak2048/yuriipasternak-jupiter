package com.yp.jupiter.ui.feature.queue

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.shared.Artwork
import com.yp.jupiter.ui.shared.PlayingBars
import com.yp.jupiter.ui.shared.QueueGrip
import com.yp.jupiter.ui.shared.TrackText
import com.yp.jupiter.ui.shared.artistLabel
import com.yp.jupiter.ui.shared.timeLabel
import com.yp.jupiter.ui.shared.trackRowPadding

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
                    .padding(vertical = trackRowPadding()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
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
