package com.yp.jupiter.ui.feature.about

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.*

internal class PlanetTaps {
    private var first = 0L
    private var count = 0

    fun register(now: Long): Boolean {
        if (count == 0 || now - first > 1600) {
            first = now
            count = 0
        }
        if (++count < 5) return false
        count = 0
        return true
    }
}

// Normalized coordinates keep the orbits and hit testing independent of the canvas size.
internal class GravityScene {
    class Moon(val index: Int) {
        val home = .49f + index * .14f
        private val angle = floatArrayOf(.2f, 2.6f, 4.1f, 1.4f)[index]
        private val start = Offset(cos(angle), sin(angle))
        var point = start * home
        var velocity = Offset.Zero
        val radius get() = point.getDistance()
        var recovery = 0f
        fun reset() {
            point = start * home
            velocity = start.tangent * (circularSpeed(home) * (.98f - .018f * index))
            recovery = 0f
        }
    }

    val moons = List(4) { Moon(it).apply { reset() } }
    var held: Moon? = null
        private set
    var tilt = Offset.Zero
    private var remainder = 0f

    fun reset() {
        held = null
        remainder = 0f
        moons.forEach { it.reset() }
    }

    var glow = 0f
        private set
    var treble = 0f
        private set
    private var highs = 0f
    private var bass = 0f
    private var age = 0f
    var meteor = -6f
        private set
    var origin = .12f
        private set

    fun acceptBass(levels: List<Float>) {
        bass = max(levels.getOrNull(0) ?: 0f, levels.getOrNull(1) ?: 0f).coerceIn(0f, 1f)
        highs = max(levels.getOrNull(6) ?: 0f, levels.getOrNull(7) ?: 0f).coerceIn(0f, 1f)
        age = 0f
    }

    fun step(dt: Float) {
        age += dt
        if (age > .18f) bass = 0f
        if (age > .18f) highs = 0f
        treble += (highs - treble) * (1f - exp(-dt / .18f))
        val target = bass * bass
        glow += (target - glow) * (1f - exp(-dt / if (target > glow) .08f else .32f))
        meteor += dt
        if (meteor >= 1f) {
            meteor = -9f - kotlin.random.Random.nextFloat() * 11f
            origin = .06f + kotlin.random.Random.nextFloat() * .88f
        }
        // Fixed symplectic steps keep orbital energy stable across display refresh rates.
        remainder += dt
        while (remainder >= STEP) {
            remainder -= STEP
            integrate()
        }
    }

    private fun integrate() {
        val drift = Offset(.96f * tilt.x - .28f * tilt.y, (.28f * tilt.x + .96f * tilt.y) / .76f) * .046f
        // Compute all kicks before moving any moon so pairs use the same positions.
        for (i in moons.indices) {
            val moon = moons[i]
            if (moon === held) continue
            val p = moon.point
            val r = moon.radius
            val normal = p / r
            val radial = moon.velocity dot normal
            val along = moon.velocity dot normal.tangent
            var force = attraction(-p, MU, SOFT) + drift
            for (j in moons.indices) {
                if (i != j) force += attraction(moons[j].point - p, .00036f, .012f)
            }

            // Gently recapture escapes and divert plunging throws around the planet.
            if (r > .96f || r < .425f) moon.recovery = 3f
            if (moon.recovery > 0f) {
                moon.recovery -= STEP
                val speed = circularSpeed(r) * if (along < 0f) -1f else 1f
                force += normal * (8f * (moon.home - r) - 5f * radial) +
                    normal.tangent * (5f * (speed - along))
            }
            moon.velocity += force * STEP
        }
        for (i in moons.indices) {
            val moon = moons[i]
            if (moon === held) continue
            moon.point += moon.velocity * STEP
            val r = moon.radius
            if (r < .41f) {
                val normal = moon.point / r
                moon.point = normal * .41f
                moon.velocity -= normal * (1.22f * (moon.velocity dot normal))
            }
        }
    }

    fun begin(point: Offset, size: Size, touchRadius: Float) {
        held = hit(point, size, touchRadius)
    }

    fun hit(point: Offset, size: Size, touchRadius: Float): Moon? =
        moons.minBy { (position(it, size) - point).getDistanceSquared() }
            .takeIf { (position(it, size) - point).getDistance() <= touchRadius }

    fun drag(point: Offset, size: Size) {
        val moon = held ?: return
        val local = unproject(point - size.centerPoint, size)
        val r = local.getDistance()
        val direction = if (r < .001f) moon.point / moon.radius else local / r
        moon.point = direction * r.coerceIn(.43f, .94f)
    }

    fun release(velocity: Offset, size: Size) {
        val moon = held ?: return
        val v = unproject(velocity, size)
        val speed = v.getDistance()
        val orbit = moon.point.tangent * (circularSpeed(moon.radius) / moon.radius)
        // A gentle placement starts an orbit. A flick controls speed and direction.
        val weight = (speed / 1.6f).coerceIn(0f, 1f)
        moon.velocity = orbit * (1f - weight) + v * (1.48f / (1.6f + speed))
        moon.recovery = 0f
        held = null
    }

    fun position(moon: Moon, size: Size) = project(moon.point, size)
}

private const val STEP = 1f / 120f
private const val MU = .145f
private const val SOFT = .0025f
private val Offset.tangent get() = Offset(-y, x)
private infix fun Offset.dot(other: Offset) = x * other.x + y * other.y
private fun attraction(delta: Offset, mass: Float, softening: Float): Offset {
    val d2 = delta.getDistanceSquared() + softening
    return delta * (mass / (d2 * sqrt(d2)))
}

private fun circularSpeed(radius: Float): Float {
    val d2 = radius * radius + SOFT
    return radius * sqrt(MU / (d2 * sqrt(d2)))
}

private val Size.centerPoint get() = Offset(width / 2, height / 2)
internal val Size.orbitUnit get() = minDimension * .48f

// A tilted orbital plane, with the same inverse transform for finger movement.
internal fun project(point: Offset, size: Size): Offset {
    val x = point.x * size.orbitUnit
    val y = point.y * size.orbitUnit * .76f
    return size.centerPoint + Offset(.96f * x + .28f * y, -.28f * x + .96f * y)
}

private fun unproject(point: Offset, size: Size) = Offset(
    .96f * point.x - .28f * point.y, (.28f * point.x + .96f * point.y) / .76f,
) / size.orbitUnit.coerceAtLeast(1f)
