package com.yp.jupiter.ui.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

@Composable
internal fun FastScroll(state: LazyListState, labels: List<String>, content: @Composable () -> Unit) {
    FastScroll(labels, { state.firstVisibleItemIndex }, { state.requestScrollToItem(it) },
        scrolling = { state.isScrollInProgress }, content = content)
}

@Composable
internal fun FastScroll(
    labels: List<String>, first: () -> Int, jump: (Int) -> Unit,
    scrolling: () -> Boolean = { false }, content: @Composable () -> Unit,
) {
    if (labels.size < 40) {
        content()
        return
    }
    val latestJump by rememberUpdatedState(jump)
    val latestFirst by rememberUpdatedState(first)
    val moving by rememberUpdatedState(scrolling)
    var dragging by remember(labels) { mutableIntStateOf(-1) }
    var visible by remember(labels) { mutableStateOf(false) }
    val end = labels.lastIndex
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    LaunchedEffect(labels) {
        // Grid callers report their index. Lists also report slow motion within a row.
        snapshotFlow { if (dragging >= 0 || moving()) -1 else latestFirst() }
            .drop(1).collectLatest {
                visible = true
                if (it >= 0) {
                    delay(1050)
                    visible = false
                }
            }
    }
    // Observe from the parent. A tap on a trailing menu or a long press still reaches its row.
    Box(Modifier.fillMaxSize().pointerInput(labels, rtl) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val distance = if (rtl) down.position.x else size.width - down.position.x
            if (distance > 48.dp.toPx()) return@awaitEachGesture
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || change.isConsumed || event.changes.size > 1) break
                    if (dragging < 0) {
                        val delta = change.position - down.position
                        if (abs(delta.x) > viewConfiguration.touchSlop) break
                        if (abs(delta.y) < viewConfiguration.touchSlop) continue
                    }
                    change.consume()
                    val next = (change.position.y / size.height.coerceAtLeast(1) * end).roundToInt().coerceIn(0, end)
                    if (next != dragging) {
                        dragging = next
                        latestJump(next)
                    }
                }
            } finally {
                dragging = -1
            }
        }
    }) {
        content()
        val opacity = animateFloatAsState(if (visible || dragging >= 0) 1f else 0f,
            tween(if (visible) 90 else 220), label = "Fast scroll")
        BoxWithConstraints(
            Modifier.align(Alignment.CenterEnd).width(48.dp).fillMaxHeight()
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(first().coerceIn(0, end).toFloat(), 0f..end.toFloat())
                    setProgress { jump(it.roundToInt().coerceIn(0, end)); true }
                },
        ) {
            val colors = MaterialTheme.colorScheme
            val index = (if (dragging >= 0) dragging else first()).coerceIn(0, end)
            val active = dragging >= 0
            val fraction = index.toFloat() / end
            Box(Modifier.align(Alignment.TopEnd).graphicsLayer { alpha = opacity.value }
                .offset(y = (maxHeight - 40.dp).coerceAtLeast(0.dp) * fraction)
                .width(if (active) 7.dp else 4.dp).height(40.dp)
                .background(colors.primary.copy(alpha = if (active) 1f else .66f), CircleShape))
            if (active) {
                val key = labels[index].trimStart()
                val marker = if (key.firstOrNull()?.isDigit() == true) key.take(4).takeWhile { it.isDigit() }
                    else key.take(1).uppercase().ifEmpty { "#" }
                Box(
                    Modifier.offset(x = (-36).dp, y = (maxHeight - 48.dp).coerceAtLeast(0.dp) * fraction)
                        .size(48.dp).background(colors.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(marker, maxLines = 1, color = colors.onPrimaryContainer,
                        style = if (marker.length > 2) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
