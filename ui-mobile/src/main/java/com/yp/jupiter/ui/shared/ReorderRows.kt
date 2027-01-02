package com.yp.jupiter.ui.shared

import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.JupiterMenu
import com.yp.jupiter.ui.designsystem.components.focusOutline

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
