package com.yp.jupiter.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.yp.jupiter.ui.feature.about.GravityScene
import com.yp.jupiter.ui.feature.about.HiddenSky
import com.yp.jupiter.ui.feature.about.PlanetTaps
import com.yp.jupiter.ui.feature.about.project
import org.junit.Assert.*
import org.junit.Test

class GravitySceneTest {
    @Test fun sevenStarsStayDistinctAndTappable() {
        for (size in listOf(Size(380f, 780f), Size(780f, 320f))) {
            val sky = HiddenSky(size)
            assertEquals(7, sky.cluster.size)
            sky.cluster.forEachIndexed { i, p ->
                assertTrue(p.x in 0f..size.width && p.y in 0f..size.height)
                assertEquals(HiddenSky.Target.PLEIADES, sky.hit(p, 24f))
                for (q in sky.cluster.take(i)) assertTrue((p - q).getDistance() > 4f)
            }
            assertTrue(sky.elnath.x < sky.aldebaran.x && sky.elnath.y < sky.aldebaran.y)
        }
    }

    @Test fun moonSpeedsUpOnApproach() {
        val scene = GravityScene()
        val moon = scene.moons.last()
        val initial = moon.velocity.getDistance()
        repeat(100) { scene.step(.02f) }
        assertTrue(moon.radius < moon.home)
        assertTrue(moon.velocity.getDistance() > initial)
    }

    @Test fun outwardThrowEscapesAndReturnsInBothOrientations() {
        for (size in listOf(Size(400f, 800f), Size(800f, 400f))) {
            val scene = GravityScene()
            val moon = scene.moons.first()
            val point = scene.position(moon, size)
            scene.begin(point, size, 24f)
            scene.release((point - Offset(size.width / 2, size.height / 2)) * 50f, size)
            var peak = 0f
            repeat(300) {
                scene.step(.02f)
                peak = maxOf(peak, moon.radius)
            }
            assertTrue(peak > .96f)
            assertTrue(moon.radius in .41f..0.94f)
        }
    }

    @Test fun sustainedTiltKeepsOrbitsBounded() {
        val scene = GravityScene()
        scene.tilt = Offset(0f, 1f)
        repeat(3000) {
            scene.step(.04f)
            assertTrue(scene.moons.all { it.radius in .409f..1.3f })
        }
    }

    @Test fun glowRespondsToBassAndFadesWithoutNewSamples() {
        val scene = GravityScene()
        scene.acceptBass(listOf(0f, 0f, 1f))
        scene.step(.02f)
        assertEquals(0f, scene.glow, 0f)
        scene.acceptBass(listOf(0f, 1f))
        repeat(5) { scene.step(.02f) }
        assertTrue(scene.glow in 0.5f..0.9f)
        repeat(100) { scene.step(.02f) }
        assertTrue(scene.glow < .005f)
    }

    @Test fun shootingStarCrossesOnceThenRests() {
        val scene = GravityScene()
        repeat(325) { scene.step(.02f) }
        assertEquals(.5f, scene.meteor, .01f)
        repeat(50) { scene.step(.02f) }
        assertTrue(scene.meteor < -8f)
    }

    @Test fun requiresFiveRapidTapsAndDoesNotCarryOver() {
        val taps = PlanetTaps()
        repeat(4) { assertFalse(taps.register(it * 200L)) }
        repeat(4) { assertFalse(taps.register(2000L + it * 200L)) }
        assertTrue(taps.register(2800L))
        assertFalse(taps.register(2900L))
    }

    @Test fun orbitsRecoverAfterFling() {
        for (size in listOf(Size(400f, 800f), Size(800f, 400f))) {
            val scene = GravityScene()
            val io = scene.moons.first()
            scene.begin(scene.position(io, size), size, 24f)
            assertSame(io, scene.held)
            val target = project(Offset(.7f, .1f), size)
            scene.drag(target, size)
            assertTrue((target - scene.position(io, size)).getDistance() < .01f)
            scene.release(Offset(0f, 1500f), size)
            assertNull(scene.held)
            scene.tilt = Offset(1f, 0f)
            repeat(500) { scene.step(.016f) }
            assertTrue(io.radius in .41f.. .94f)
            scene.reset()
            scene.tilt = Offset.Zero
            assertEquals(io.home, io.radius, .001f)
            repeat(150) { scene.step(.016f) }
            assertTrue(io.radius in .41f..0.94f)
        }
    }
}
