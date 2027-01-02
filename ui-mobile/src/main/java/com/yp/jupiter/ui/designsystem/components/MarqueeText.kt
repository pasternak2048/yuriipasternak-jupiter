package com.yp.jupiter.ui.designsystem.components

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp

// List rows skip the player fade layers. Compose only animates overflowing text.
fun Modifier.slowMarquee(): Modifier =
    if (android.animation.ValueAnimator.areAnimatorsEnabled()) basicMarquee(
        iterations = Int.MAX_VALUE, initialDelayMillis = 3000, repeatDelayMillis = 1800, velocity = 22.dp,
    ) else this

@Composable
internal fun Modifier.playbackTitle(artist: Boolean = false): Modifier {
    if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return this
    var viewport by remember { mutableIntStateOf(0) }
    var natural by remember { mutableIntStateOf(0) }
    // Measure on both sides of the marquee. Short titles need neither a mask nor an offscreen buffer.
    return onSizeChanged { viewport = it.width }
        .graphicsLayer {
            compositingStrategy = if (natural > viewport) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
        .drawWithCache {
            val mask = if (natural > viewport && size.width > 0) {
                val edge = (10.dp.toPx() / size.width).coerceAtMost(.3f)
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = .55f), edge * .55f to Color.Black,
                    1f - edge to Color.Black, 1f to Color.Transparent,
                )
            } else null
            onDrawWithContent {
                drawContent()
                if (mask != null) drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }
        .basicMarquee(
            iterations = Int.MAX_VALUE, initialDelayMillis = if (artist) 3000 else 1800, repeatDelayMillis = 1800,
            velocity = if (artist) 22.dp else 28.dp,
        )
        .onSizeChanged { natural = it.width }
}
