package com.yp.jupiter.ui.feature.about

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// J2000 RA and declination in degrees. East is left, north is up.
// https://en.wikipedia.org/wiki/List_of_stars_in_Taurus
internal class HiddenSky(size: Size) {
    private val portrait = size.height >= size.width
    private val center = if (portrait) Offset(size.width * .5f, size.height * .195f)
        else Offset(size.width * .19f, size.height * .46f)
    private val scale = if (portrait) min(size.width * .84f / 32.2f, size.height * .31f / 28.3f)
        else min(size.width * .31f / 32.2f, size.height * .71f / 28.3f)

    // Tangent-plane projection, as seen looking out from Earth.
    private val origin = Math.toRadians(14.505)
    private fun star(ra: Float, dec: Float): Offset {
        val east = Math.toRadians(ra - 67.807)
        val latitude = Math.toRadians(dec.toDouble())
        val forward = cos(latitude) * cos(east)
        val depth = sin(origin) * sin(latitude) + cos(origin) * forward
        val x = -cos(latitude) * sin(east)
        val y = sin(origin) * forward - cos(origin) * sin(latitude)
        return center + Offset(x.toFloat(), y.toFloat()) * (scale * Math.toDegrees(1.0 / depth).toFloat())
    }

    // Taurus line figure: https://github.com/ofrohn/d3-celestial/blob/master/data/constellations.lines.json
    val aldebaran = star(68.9802f, 16.5093f)
    val elnath = star(81.573f, 28.6075f)
    private val gamma = star(64.9483f, 15.6276f)
    private val xi = star(51.7923f, 9.7327f)
    val nu = star(60.7891f, 5.9893f)
    val tenTauri = star(54.2183f, .4017f)
    // Stellarium Modern head and horns, D3-Celestial forelegs.
    private val ain = star(67.1542f, 19.1804f)
    private val delta = star(65.7337f, 17.5425f)
    private val paths = listOf(
        listOf(elnath, star(70.561f, 22.957f), ain, star(66.372f, 17.928f), delta, gamma,
            star(67.1656f, 15.8709f), aldebaran, star(84.4112f, 21.1425f)),
        listOf(aldebaran, ain),
        listOf(gamma, star(60.1701f, 12.4903f), xi, nu),
        listOf(xi, star(51.2033f, 9.0289f), tenTauri),
    )
    private val bull = paths.flatten().distinct()
    // Magnify only M45 around Alcyone. Preserve angles and relative spacing.
    val pleiades = star(56.8711f, 24.1053f)
    private val zoom = min(4.5f, size.minDimension * .091f / scale)
    internal val cluster = listOf(
        pleiades, star(57.2905f, 24.0535f), star(56.2188f, 24.1134f), star(56.4566f, 24.3679f),
        star(56.5815f, 23.9485f), star(56.3020f, 24.4674f), star(56.2008f, 24.2896f),
    ).map { pleiades + (it - pleiades) * zoom }
    private val segments = paths.flatMap { it.zipWithNext() }
    private val mistCenter = pleiades + Offset(.12f, -.16f) * (scale * zoom)
    private val mistRadius = scale * zoom * 1.14f
    private val blue = Color(0xFF80B8FF)
    private val amber = Color(0xFFFFB26C)
    private val haze = Brush.radialGradient(listOf(blue, Color.Transparent), mistCenter, mistRadius)
    private val halo = Brush.radialGradient(listOf(amber, Color.Transparent), aldebaran, scale * 1.9f)

    enum class Target { TAURUS, ALDEBARAN, PLEIADES }

    fun hit(point: Offset, radius: Float): Target? {
        if (cluster.any { (point - it).getDistance() <= radius }) return Target.PLEIADES
        if ((point - aldebaran).getDistance() <= radius) return Target.ALDEBARAN
        for ((start, end) in segments) {
            val delta = end - start
            val p = point - start
            val t = ((p.x * delta.x + p.y * delta.y) / delta.getDistanceSquared()).coerceIn(0f, 1f)
            if ((p - delta * t).getDistance() <= radius * .75f) return Target.TAURUS
        }
        return null
    }

    fun DrawScope.render(alpha: Float, bass: Float, treble: Float) {
        drawCircle(haze, mistRadius, mistCenter, alpha * (.31f + .16f * treble))
        drawCircle(halo, scale * 1.9f, aldebaran, alpha * (.44f + .22f * bass))
        for ((start, end) in segments) {
            drawLine(Color(0xFFB7CFFF), start, end, .75.dp.toPx(), alpha = alpha * .45f)
        }
        for (p in bull) {
            val color = if (p == aldebaran) amber else Color(0xFFDEEBFF)
            val r = when (p) {
                aldebaran -> 2.65f + bass * .48f
                elnath -> 2f
                else -> 1.45f
            }.dp.toPx()
            drawCircle(color, r * 2.1f, p, alpha * .12f)
            drawCircle(color, r, p, alpha)
        }
        cluster.forEachIndexed { i, p ->
            val r = min(scale * zoom * .056f, 1.65.dp.toPx()) * (1.16f - .057f * i)
            drawCircle(blue, r * 1.7f, p, alpha * .19f)
            drawCircle(Color.White, r, p, alpha * (.83f + treble * .17f))
        }
    }
}
