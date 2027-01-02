package com.yp.jupiter.ui.feature.player

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.*
import kotlin.random.Random

/** Eight mirrored frequency zones. Fast particles lead, slower ones trail each attack. */
internal class ParticleField {
    private val average = FloatArray(8)
    private val fast = FloatArray(8)
    private val slow = FloatArray(8)
    var brightness = 0f
        private set
    var revision by mutableIntStateOf(0)
        private set
    private var age = .46f
    private var strength = 0f
    private var baseline = 0f
    var pulse = 0f
        private set
    val moving get() = brightness > 0f || age < .46f || slow.any { it > 0f } || fast.any { it > 0f }

    fun accept(frame: List<Float>, dt: Float, playing: Boolean) {
        val attack = 1f - exp(-38f * dt)
        val release = 1f - exp(-15f * dt)
        val follow = 1f - exp(-10f * dt)
        val adapt = 1f - exp(-4.5f * dt)
        // Compare bass against its recent level so sustained notes cannot retrigger.
        val low = if (playing) .65f * (frame.getOrNull(0) ?: 0f) + .35f * (frame.getOrNull(1) ?: 0f) else 0f
        val rise = low - baseline
        baseline += rise * (1f - exp(-dt * 9f))
        if (age >= .46f && low > .32f && rise > .058f) {
            age = 0f
            strength = (.42f + 1.9f * rise).coerceAtMost(1f)
        }
        age = minOf(.46f, age + dt)
        val t = if (age < .12f) age / .12f else (.46f - age) / .34f
        val previous = pulse
        pulse = strength * t * t * (3f - 2f * t)
        val before = brightness
        val targetLight = (.32f * low * low + 4.2f * maxOf(0f, rise - .01f) + .24f * pulse).coerceIn(0f, 1f)
        brightness = settle(before, targetLight, 1f - exp(-dt * if (targetLight > before) 19f else 7f))
        var changed = previous != pulse || before != brightness
        for (i in fast.indices) {
            val level = if (playing) frame.getOrNull(i)?.coerceIn(0f, 1f) ?: 0f else 0f
            // FFT levels already span 60 dB. A 5 dB accent is only 0.083 on that scale.
            // Keep a quiet bed and give each band independent headroom for new accents.
            val accent = (level - average[i] - .012f).coerceAtLeast(0f)
            average[i] = if (playing) settle(average[i], level, adapt) else 0f
            val target = .32f * level + .68f * (accent * 10f).coerceAtMost(1f)
            val old = fast[i]
            val tail = slow[i]
            fast[i] = settle(old, target, if (target > old) attack else release)
            slow[i] = settle(tail, target, follow)
            if (fast[i] != old || slow[i] != tail) changed = true
        }
        if (changed) revision++
    }

    private fun settle(value: Float, target: Float, rate: Float): Float {
        val next = value + (target - value) * rate
        return if (abs(next - target) < .001f) target else next
    }

    fun amplitude(distance: Float, response: Float): Float {

        val position = (distance * 7.6f).coerceAtMost(7f)
        val i = position.toInt()
        val j = minOf(i + 1, 7)
        val t = position - i
        val mix = t * t * (3f - 2f * t)
        val lead = fast[i] + (fast[j] - fast[i]) * mix
        val tail = slow[i] + (slow[j] - slow[i]) * mix
        val impulse = maxOf(0f, lead - tail)
        return (tail + response * (lead - tail + impulse * .32f)).coerceAtMost(1f) *
            (1f - distance * distance * distance * distance)
    }
}

// Stable vertical strands keep every particle attached to its own frequency.
private class Strand(random: Random, index: Int, half: Int, width: Float, height: Float, density: Float) {
    private val reach = .74f + .26f * random.nextFloat()
    val response = .4f + .6f * random.nextFloat()
    private val spacing = .84f + .32f * random.nextFloat()
    val lower = .48f + .31f * random.nextFloat()
    private val seed = random.nextFloat()
    val distance = abs(index).toFloat() / half
    val x = width * .5f * (1f + index.toFloat() / half)
    val fade = minOf(1f, (1f - distance) * 12f)
    val colorIndex = (distance * 7.6f).roundToInt().coerceAtMost(7)
    val radius = density * (.79f + seed * .49f)
    val pitch = density * 2.32f * spacing
    val start = .64f + .72f * seed
    val amplitude = height * .54f * (.32f + .68f * abs(cos(distance * 7.6f * PI.toFloat())).pow(5)) * reach
}

@Composable
internal fun ParticleFlow(field: ParticleField, palette: List<Color>, modifier: Modifier) {
    val tint = remember(palette) { palette.maxBy { it.red + it.green + it.blue } }
    // Reuse anti-aliased paints so each dot only changes alpha, never converts its color.
    val dots = remember(palette) {
        palette.map { color -> Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() } }
    }
    val centerDot = remember(tint) { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint.toArgb() } }
    // A spectrum frame and a playhead tick should never redraw one another.
    Spacer(modifier.graphicsLayer().drawWithCache {
        val half = (size.width / (4.6f * density)).toInt().coerceIn(40, 192)
        val random = Random(73)
        val strands = Array(2 * half + 1) { Strand(random, it - half, half, size.width, size.height, density) }
        val y = size.height * .56f
        val edge = tint.copy(alpha = .55f).toArgb()
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, size.width, 0f,
                intArrayOf(0, edge, tint.toArgb(), edge, 0), null, Shader.TileMode.CLAMP)
        }
        val glowWidth = size.height * .067f
        onDrawBehind {
            field.revision
            val light = field.brightness
            val canvas = drawContext.canvas.nativeCanvas
            for (layer in 1..8) {
                line.strokeWidth = glowWidth * layer
                line.alpha = ((.026f + .105f * light) * (9 - layer) * 255f / 8f).roundToInt()
                canvas.drawLine(0f, y, size.width, y, line)
            }
            line.strokeWidth = density * (.85f + 1.05f * light)
            line.alpha = ((.26f + .72f * light) * 255f).roundToInt()
            canvas.drawLine(0f, y, size.width, y, line)
            // The two outermost strands have zero opacity.
            for (i in 1 until strands.lastIndex) {
                val strand = strands[i]
                val x = strand.x
                val level = field.amplitude(strand.distance, strand.response)
                val height = strand.amplitude * level * (1.52f - .52f * level)
                val fade = strand.fade
                val paint = dots[strand.colorIndex]
                val radius = strand.radius
                centerDot.alpha = (fade * (.32f + .46f * level) * 255f).roundToInt()
                canvas.drawCircle(x, y, radius, centerDot)
                val spacing = strand.pitch * (.82f + .28f * level)
                val first = spacing * strand.start
                if (first >= height) continue
                for (sign in -1..1 step 2) {
                    val extent = if (sign < 0) height else height * strand.lower
                    var offset = first
                    while (offset < extent) {
                        val t = offset / extent
                        paint.alpha = (fade * (1f - t * t) * .94f * 255f).roundToInt()
                        canvas.drawCircle(x, y + sign * offset, radius * (1f - .62f * t), paint)
                        offset += spacing
                    }
                }
            }
        }
    })
}
