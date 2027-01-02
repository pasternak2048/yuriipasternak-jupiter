package com.yp.jupiter.ui.shared

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.ui.MobileModel
import kotlin.math.abs

// Lock direction after touch slop. Vertical artwork drags still belong to the scroll container.
@Composable
internal fun Modifier.onSwipe(
    model: MobileModel,
    distance: Dp,
    enabled: () -> Boolean = { true },
    action: () -> Unit,
): Modifier {
    val latestAction by rememberUpdatedState(action)
    val isEnabled by rememberUpdatedState(enabled)
    return pointerInput(distance, model) {
        awaitEachGesture {
            val start = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val allowed = isEnabled()
            var horizontal: Boolean? = null
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.singleOrNull() ?: break
                if (finger.id != start.id || finger.isConsumed) break
                val delta = finger.position - start.position
                if (horizontal == null && delta.getDistance() > viewConfiguration.touchSlop) {
                    horizontal = abs(delta.x) > abs(delta.y) * 1.25f
                }
                // Cancel any pending tap on the mini-player, including its transport buttons.
                if (horizontal == true || (horizontal != null && distance < 0.dp)) finger.consume()
                if (!finger.pressed) {
                    if (horizontal == true && abs(delta.x) >= 56.dp.toPx() && abs(delta.x) > abs(delta.y) * 1.25f) {
                        model.playback.send(if (delta.x < 0f) PlaybackCommand.Next else PlaybackCommand.Previous)
                    } else if (horizontal == false && allowed && delta.y / distance.toPx() > 1 && abs(delta.y) > abs(delta.x)) {
                        latestAction()
                    }
                }
            } while (finger.pressed)
        }
    }
}
