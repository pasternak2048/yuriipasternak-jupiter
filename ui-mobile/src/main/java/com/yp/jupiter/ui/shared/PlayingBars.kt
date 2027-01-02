package com.yp.jupiter.ui.shared

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.yp.jupiter.ui.R
import kotlin.math.sin

@Composable
internal fun PlayingBars(playing: Boolean = true) {
    val color = MaterialTheme.colorScheme.primary
    val description = stringResource(if (playing) R.string.playing else R.string.queue_paused)
    val phase = if (playing && android.animation.ValueAnimator.areAnimatorsEnabled()) {
        rememberInfiniteTransition(label = "Playing").animateFloat(
            0f, 6.2831855f, infiniteRepeatable(tween(980, easing = LinearEasing)), label = "Bar phase",
        )
    } else null
    Canvas(Modifier.size(16.dp).semantics { stateDescription = description }) {
        repeat(3) { i ->
            val x = size.width * (i + 1) / 4f
            val height = size.height * (.28f + .14f * sin((phase?.value ?: 0f) + i * 2f))
            drawLine(color, Offset(x, center.y - height), Offset(x, center.y + height), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
