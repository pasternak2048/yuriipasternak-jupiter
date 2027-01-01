package com.yp.jupiter.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.PlaybackState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import kotlinx.coroutines.launch

private val night = List(8) { androidx.compose.ui.graphics.lerp(Color(0xFFFFAB24), Color(0xFFFFE275), it / 7f) }
private val day = List(8) { androidx.compose.ui.graphics.lerp(Color(0xFFAC4905), Color(0xFF955D00), it / 7f) }

internal class CoverPalette(private val samples: List<Color>) {
    fun colors(light: Boolean) = List(8) { i ->
        val color = samples[i * samples.size / 8]
        val tint = if (light) Color.Black else Color.White
        var adjusted = androidx.compose.ui.graphics.lerp(color, tint, .14f + i % 4 * .065f)
        // Keep translucent strokes readable even on monochrome artwork.
        repeat(4) {
            if (if (light) adjusted.luminance() <= .20f else adjusted.luminance() >= .32f) return@List adjusted
            adjusted = androidx.compose.ui.graphics.lerp(adjusted, tint, .30f)
        }
        adjusted
    }
}

// Quantize the decoded cover once. Neutral covers retain their grayscale palette.
/** Use the player's cover palette, keeping the widget dark enough for white controls. */
fun widgetTint(bitmap: android.graphics.Bitmap?): Int {
    val base = Color(0xff141518)
    val color = bitmap?.let { coverPalette(it.asImageBitmap()) }?.colors(light = true)?.firstOrNull()
    return if (color == null) base.toArgb() else androidx.compose.ui.graphics.lerp(base, color, .16f).toArgb()
}

internal fun coverPalette(image: ImageBitmap): CoverPalette? {
    val sample = android.graphics.Bitmap.createScaledBitmap(image.asAndroidBitmap(), 24, 24, true)
    val pixels = IntArray(576)
    sample.getPixels(pixels, 0, 24, 0, 0, 24, 24)
    val scores = FloatArray(32)
    val swatches = IntArray(32)
    val best = FloatArray(32)
    val hsv = FloatArray(3)
    for (pixel in pixels) {
        if (android.graphics.Color.alpha(pixel) < 128) continue
        android.graphics.Color.colorToHSV(pixel, hsv)
        val bin = if (hsv[1] < .12f) 24 + (hsv[2] * 7).toInt() else (hsv[0] / 15).toInt() % 24
        val score = .035f + hsv[1] * hsv[2]
        scores[bin] += score
        if (score > best[bin]) {
            best[bin] = score
            swatches[bin] = pixel
        }
    }
    val bins = scores.indices.filter { scores[it] > 0 }.sortedByDescending { scores[it] }.take(8)
    return if (bins.isEmpty()) null else CoverPalette(bins.map { Color(swatches[it]) })
}

@Composable
internal fun PlayerVisualization(
    playback: Playback, state: PlaybackState, height: Dp, cover: CoverPalette?,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val waves = remember(state.queue.current) { ParticleField() }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(playback, waves, state.playing, visible, lifecycle) {
        if (visible) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val levels = MutableStateFlow(emptyList<Float>())
                if (state.playing) launch { playback.spectrum.collect { levels.value = it } }
                var previous = 0L
                while (state.playing || waves.moving) {
                    // Once the envelope settles, wait for sound instead of requesting display frames.
                    if (!waves.moving && levels.value.none { it > 0f }) {
                        levels.first { frame -> frame.any { it > 0f } }
                        previous = 0L
                    }
                    val now = if (state.playing) withInfiniteAnimationFrameNanos { it }
                        else withFrameNanos { it }
                    if (previous != 0L && now - previous < 15_000_000L) continue
                    val dt = if (previous == 0L) .016f else ((now - previous) / 1e9f).coerceIn(0f, .05f)
                    previous = now
                    waves.accept(levels.value, dt, state.playing)
                }
            }
        }
    }

    val light = MaterialTheme.colorScheme.isLight
    val palette = remember(light, cover) { cover?.colors(light) ?: if (light) day else night }
    val modifier = Modifier.fillMaxWidth().height(height)
        .onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }
    ParticleFlow(waves, palette, modifier)
}
