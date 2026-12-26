package com.yp.jupiter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.PlaybackState
import kotlin.math.sin
import androidx.compose.runtime.withFrameNanos
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import kotlinx.coroutines.launch

private val night = listOf(
    Color(0xFF9270FF), Color(0xFFCE78FF), Color(0xFFFF70B1), Color(0xFFFF9269),
    Color(0xFFFFD968), Color(0xFF66F5A2), Color(0xFF42E4F3), Color(0xFF54A1FF),
)
private val day = listOf(
    Color(0xFF5335CE), Color(0xFF942AC1), Color(0xFFCB206F), Color(0xFFD54A28),
    Color(0xFFAA6B00), Color(0xFF098248), Color(0xFF00818D), Color(0xFF235CC7),
)

// Reuse the decoded cover. Ignore shadows, neutral borders and low-saturation backgrounds.
internal fun coverHue(image: ImageBitmap): Float? {
    val sample = android.graphics.Bitmap.createScaledBitmap(image.asAndroidBitmap(), 24, 24, true)
    val pixels = IntArray(576)
    sample.getPixels(pixels, 0, 24, 0, 0, 24, 24)
    val scores = FloatArray(24)
    val hsv = FloatArray(3)
    for (pixel in pixels) {
        if (android.graphics.Color.alpha(pixel) < 128) continue
        android.graphics.Color.colorToHSV(pixel, hsv)
        if (hsv[1] > .19f && hsv[2] > .2f) scores[(hsv[0] / 15).toInt() % 24] += hsv[1] * hsv[2]
    }
    val best = scores.indices.maxBy { scores[it] }
    return if (scores[best] < 2f) null else best * 15f + 7.5f
}

@Composable
internal fun SpectrumWaves(playback: Playback, state: PlaybackState, height: Dp, hue: Float?) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val waves = remember(state.queue.current) { WaveField() }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(playback, waves, state.playing, visible, lifecycle) {
        if (visible) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var levels = emptyList<Float>()
                if (state.playing) launch { playback.spectrum.collect { levels = it } }
                var previous = 0L
                while (state.playing || waves.moving) {
                    val now = if (state.playing) withInfiniteAnimationFrameNanos { it }
                        else withFrameNanos { it }
                    val dt = if (previous == 0L) .016f else ((now - previous) / 1e9f).coerceIn(0f, .05f)
                    previous = now
                    waves.accept(levels, dt, state.playing)
                }
            }
        }
    }

    val light = MaterialTheme.colorScheme.isLight
    val palette = remember(light, hue) {
        if (hue == null) { if (light) day else night }
        else listOf(-63, -38, -16, 0, 19, 38, 62, 94).mapIndexed { index, shift ->
            Color.hsl((hue + shift + 360f) % 360f, if (light) .78f else .93f,
                (if (light) .33f else .64f) + (index % 3) * .045f)
        }
    }
    val path = remember { Path() }
    val silk = remember { Path() }
    val glow = remember(palette) {
        Brush.radialGradient(listOf(palette[3], palette[5].copy(alpha = .38f), Color.Transparent))
    }
    Canvas(
        Modifier.fillMaxWidth().height(height)
            .onGloballyPositioned { visible = !it.boundsInWindow().isEmpty },
    ) {
        val halo = Stroke(6.dp.toPx())
        val core = Stroke(1.25.dp.toPx())
        drawLine(palette[3].copy(alpha = .38f), Offset(0f, center.y), Offset(size.width, center.y), 1.dp.toPx())
        for (band in palette.indices) {
            val level = waves.trace(path, silk, band, size.width, size.height)
            val color = palette[band]
            if (level > .03f) {
                drawPath(silk, color, alpha = .12f + level * .32f)
                drawPath(path, color, alpha = level * .15f, style = halo)
                drawPath(path, color, alpha = .48f + .52f * level, style = core)
            }
        }
        val bass = waves.bass
        drawCircle(glow, radius = size.height * .5f, alpha = bass * .74f)
        drawCircle(palette[4], radius = (1.5f + 3f * bass).dp.toPx())
        drawCircle(Color.White, radius = (1f + 1.7f * bass).dp.toPx(), alpha = bass)
    }
}

// Each sample enters at the center. Older samples travel to both edges without
// being overwritten by new attacks. A fixed time step keeps travel independent of refresh rate.
internal class RibbonHistory(private val band: Int) {
    private val values = FloatArray(49)
    private var phase = band * 2.4
    private var energy = 0f
    private var lift = 0f
    private var carry = 0f
    private var head = 0
    var peak = 0f
        private set

    fun advance(input: Float, dt: Float) {
        carry += dt * 60f
        while (carry >= 1f) {
            carry -= 1f
            val level = input.coerceIn(0f, 1f)
            val attack = (level - energy).coerceAtLeast(0f)
            energy += (level - energy) * if (attack > 0f) .27f else .15f
            if (energy < .002f) energy = 0f
            phase += energy * (.24 + band * .024) + attack * .42
            val motion = sin(phase) * .78 + sin(phase * .53 + band) * .22
            lift += (motion.toFloat() * energy - lift) * .32f
            if (energy == 0f && kotlin.math.abs(lift) < .002f) lift = 0f
            head = (head + values.lastIndex) % values.size
            values[head] = lift
            peak = values.maxOf { kotlin.math.abs(it) }
        }
    }

    fun sample(index: Int): Float {
        val i = (head + index) % values.size
        return values[i] + (values[(i + values.lastIndex) % values.size] - values[i]) * carry
    }
}

private class WaveField {
    private val trailing = FloatArray(48)
    var bass by mutableFloatStateOf(0f)
        private set
    private val ribbons = Array(8) { RibbonHistory(it) }
    private var fade by mutableFloatStateOf(0f)
    private var revision by androidx.compose.runtime.mutableIntStateOf(0)
    val moving get() = fade > 0f

    fun accept(frame: List<Float>, dt: Float, playing: Boolean) {
        fade = (fade + if (playing && frame.isNotEmpty()) dt * 4f else -dt * 2.8f).coerceIn(0f, 1f)
        val low = maxOf(frame.getOrNull(0) ?: 0f, frame.getOrNull(1) ?: 0f)
        val target = low * low * fade
        val next = bass + (target - bass) * (dt * if (target > bass) 30f else 10f).coerceAtMost(1f)
        bass = if (next < .001f || fade == 0f) 0f else next
        var changed = false
        for (i in ribbons.indices) {
            val ribbon = ribbons[i]
            val before = ribbon.peak
            ribbon.advance(frame.getOrNull(i) ?: 0f, dt)
            if (before > 0f || ribbon.peak > 0f) changed = true
        }
        if (changed) revision++
    }

    fun trace(path: Path, silk: Path, band: Int, width: Float, height: Float): Float {
        @Suppress("UNUSED_VARIABLE") val frame = revision
        val scale = fade * fade * (3f - 2f * fade)
        val ribbon = ribbons[band]
        val center = width * .5f
        val step = center / 47f
        path.rewind()
        silk.rewind()
        for (side in 0..1) {
            val dx = if (side == 0) -step else step
            var y = height * .5f
            trailing[0] = y
            path.moveTo(center, y)
            silk.moveTo(center, y)
            for (i in 1..47) {
                // Ease out of a single shared origin with a horizontal tangent.
                val t = (i / 7f).coerceAtMost(1f)
                val spread = t * t * (3f - 2f * t)
                // Vary the two sides slightly without introducing a free-running animation.
                val lag = if (side == band % 2) 0 else 2
                val index = i - minOf(lag, i)
                val lift = .46f * spread * scale
                val next = height * (.5f - lift * ribbon.sample(index))
                trailing[i] = height * (.5f - lift * .82f * ribbon.sample((index - 3).coerceAtLeast(0)))
                path.quadraticTo(center + (i - 1) * dx, y, center + (i - .5f) * dx, (y + next) * .5f)
                silk.quadraticTo(center + (i - 1) * dx, y, center + (i - .5f) * dx, (y + next) * .5f)
                y = next
            }
            path.lineTo(if (side == 0) 0f else width, y)
            silk.lineTo(center + 47 * dx, y)
            for (i in 47 downTo 1) {
                silk.quadraticTo(center + i * dx, trailing[i],
                    center + (i - .5f) * dx, (trailing[i] + trailing[i - 1]) * .5f)
            }
            silk.close()
        }
        return ribbon.peak * scale
    }
}
