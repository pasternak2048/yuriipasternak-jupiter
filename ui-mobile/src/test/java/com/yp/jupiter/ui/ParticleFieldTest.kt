package com.yp.jupiter.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.yp.jupiter.ui.feature.player.ParticleField
import com.yp.jupiter.ui.shared.CoverPalette
import org.junit.Assert.*
import org.junit.Test

class ParticleFieldTest {
    @Test fun monochromeCoversRemainVisibleOnMatchingThemes() {
        assertTrue(CoverPalette(listOf(Color.Black)).colors(false).all { it.luminance() >= .32f })
        assertTrue(CoverPalette(listOf(Color.White)).colors(true).all { it.luminance() <= .20f })
    }

    @Test fun bassPulsesOnceEvenOnSustainedNotes() {
        val field = ParticleField()
        val chord = List(8) { 1f }
        repeat(6) { field.accept(chord, .02f, true) }
        assertEquals(1f, field.pulse, .001f)
        repeat(40) {
            val before = field.pulse
            field.accept(chord, .02f, true)
            assertTrue(field.pulse <= before)
        }
        assertEquals(0f, field.pulse, 0f)
        repeat(20) { field.accept(chord, .02f, false) }
        field.accept(List(8) { if (it < 2) 0f else 1f }, .02f, true)
        assertEquals(0f, field.pulse, 0f)
        field.accept(chord, .02f, true)
        assertTrue(field.pulse > 0f)
    }

    @Test fun repeatedAccentsRemainDistinctAboveDenseSustainedMusic() {
        val field = ParticleField()
        val bed = List(8) { .78f }
        repeat(100) { field.accept(bed, .016f, true) }
        repeat(4) {
            val band = if (it % 2 == 0) 0 else 4
            val pulse = bed.toMutableList().apply { this[band] += .08f }
            val resting = field.amplitude(band / 7.6f, 1f)
            repeat(4) { field.accept(pulse, .016f, true) }
            assertTrue(field.amplitude(band / 7.6f, 1f) > resting + .30f)
            assertEquals(.32f * .78f, field.amplitude(2f / 7.6f, 1f), .01f)
            repeat(18) { field.accept(bed, .016f, true) }
            assertTrue(field.amplitude(band / 7.6f, 1f) < resting + .04f)
        }
    }

    @Test fun steadySignalSettlesWithLessMotionAtEdges() {
        val field = ParticleField()
        val frame = List(8) { .7f }
        repeat(60) { field.accept(frame, .02f, true) }
        val center = field.amplitude(0f, 1f)
        assertTrue(center > field.amplitude(.6f, 1f))
        assertEquals(0f, field.amplitude(1f, 1f), 0f)
        field.accept(frame, .02f, true)
        assertEquals(center, field.amplitude(0f, 1f), 0f)
    }

    @Test fun isolatedNotesScatterLocallyAndReturnToRest() {
        for (i in 0..7) {
            val field = ParticleField()
            val frame = List(8) { if (it == i) 1f else 0f }
            field.accept(frame, .02f, true)
            val distance = minOf(.95f, i / 7.6f)
            assertTrue(field.amplitude(distance, 1f) > field.amplitude(distance, 0f))
            assertEquals(0f, field.amplitude(if (i < 4) .9f else 0f, 1f), 0f)
            repeat(60) { field.accept(frame, .02f, false) }
            assertFalse(field.moving)
            assertEquals(0f, field.amplitude(distance, 1f), 0f)
        }
    }
}
