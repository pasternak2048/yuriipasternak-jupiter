package com.yp.jupiter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Brush
import kotlin.random.Random
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.*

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
private class Strand(random: Random) {
    private var lastDistance = -1f
    private var peak = 0f
    fun envelope(distance: Float): Float {
        if (distance != lastDistance) {
            lastDistance = distance
            peak = .32f + .68f * abs(cos(distance * 7.6f * PI.toFloat())).pow(5)
        }
        return peak
    }

    val reach = .74f + .26f * random.nextFloat()
    val response = .4f + .6f * random.nextFloat()
    val spacing = .84f + .32f * random.nextFloat()
    val lower = .48f + .31f * random.nextFloat()
    val seed = random.nextFloat()
}

@Composable
internal fun ParticleFlow(field: ParticleField, palette: List<Color>, modifier: Modifier) {
    val strands = remember {
        val random = Random(73)
        Array(385) { Strand(random) }
    }
    val tint = remember(palette) { palette.maxBy { it.red + it.green + it.blue } }
    val line = remember(tint) {
        Brush.horizontalGradient(
            0f to Color.Transparent, .25f to tint.copy(alpha = .55f), .5f to tint,
            .75f to tint.copy(alpha = .55f), 1f to Color.Transparent,
        )
    }
    Canvas(modifier) {
        field.revision
        val half = (size.width / (4.6f * density)).toInt().coerceIn(40, 192)
        val y = size.height * .56f
        val light = field.brightness
        val start = Offset(0f, y)
        val end = Offset(size.width, y)
        for (layer in 1..8) {
            drawLine(line, start, end, size.height * layer * .067f,
                alpha = (.026f + .105f * light) * (9 - layer) / 8f)
        }
        drawLine(line, start, end, density * (.85f + 1.05f * light), alpha = .26f + .72f * light)
        for (i in -half..half) {
            val strand = strands[i + half]
            val distance = abs(i).toFloat() / half
            val x = center.x * (1f + i.toFloat() / half)
            val level = field.amplitude(distance, strand.response)
            val height = size.height * .54f * level * (1.52f - .52f * level) * strand.envelope(distance) * strand.reach
            val fade = minOf(1f, (1f - distance) * 12f)
            val color = palette[(distance * 7.6f).roundToInt().coerceAtMost(7)]
            val radius = density * (.79f + strand.seed * .49f)
            drawCircle(tint, radius, Offset(x, y), alpha = fade * (.32f + .46f * level))
            for (sign in -1..1 step 2) {
                val extent = if (sign < 0) height else height * strand.lower
                val spacing = density * 2.32f * strand.spacing * (.82f + .28f * level)
                var offset = spacing * (.64f + .72f * strand.seed)
                while (offset < extent) {
                    val t = offset / extent
                    drawCircle(color, radius * (1f - .62f * t), Offset(x, y + sign * offset),
                        alpha = fade * (1f - t * t) * .94f)
                    offset += spacing
                }
            }
        }
    }
}
