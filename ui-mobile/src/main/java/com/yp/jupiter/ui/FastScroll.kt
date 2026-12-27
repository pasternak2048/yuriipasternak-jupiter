package com.yp.jupiter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun FastScroll(state: LazyListState, labels: List<String>, content: @Composable () -> Unit) {
    FastScroll(labels, { state.firstVisibleItemIndex }, { state.requestScrollToItem(it) }, content)
}

@Composable
internal fun FastScroll(
    labels: List<String>, first: () -> Int, jump: (Int) -> Unit, content: @Composable () -> Unit,
) {
    if (labels.size < 40) {
        content()
        return
    }
    val colors = MaterialTheme.colorScheme
    val latestJump by rememberUpdatedState(jump)
    var dragging by remember(labels) { mutableIntStateOf(-1) }
    val end = labels.lastIndex
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { content() }
        BoxWithConstraints(
            Modifier.width(48.dp).fillMaxHeight()
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(first().toFloat(), 0f..end.toFloat())
                    setProgress { jump(it.roundToInt().coerceIn(0, end)); true }
                }
                .pointerInput(end) {
                    fun seek(y: Float) {
                        dragging = (y / size.height.coerceAtLeast(1) * end).roundToInt().coerceIn(0, end)
                        latestJump(dragging)
                    }
                    detectVerticalDragGestures(
                        onDragStart = { seek(it.y) }, onDragEnd = { dragging = -1 },
                        onDragCancel = { dragging = -1 },
                    ) { change, _ -> change.consume(); seek(change.position.y) }
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            val index = (if (dragging >= 0) dragging else first()).coerceIn(0, end)
            val active = dragging >= 0
            val edge = if (active) 44.dp else 32.dp
            Box(Modifier.fillMaxHeight().width(2.dp).background(colors.outline.copy(alpha = .35f)))
            Box(
                Modifier.offset(y = (maxHeight - edge).coerceAtLeast(0.dp) * (index.toFloat() / end))
                    .size(edge).background(if (active) colors.primary else colors.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(labels[index].trimStart().take(1).uppercase().ifEmpty { "#" },
                    color = if (active) colors.onPrimary else colors.onPrimaryContainer,
                    style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
