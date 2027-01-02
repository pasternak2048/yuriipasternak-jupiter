package com.yp.jupiter.ui

import com.yp.jupiter.ui.feature.player.ParticleField
import org.junit.Assert.*
import org.junit.Test

class SpectrumLightTest {
    @Test fun kickBrightensLineAndPauseSettlesIt() {
        val field = ParticleField()
        repeat(6) { field.accept(listOf(1f, 1f), .02f, true) }
        assertTrue(field.brightness in .5f..1f)
        val peak = field.brightness
        field.accept(emptyList(), .02f, false)
        assertTrue(field.brightness in .1f..peak)
        repeat(60) { field.accept(emptyList(), .02f, false) }
        assertFalse(field.moving)
    }

    @Test fun midrangeDrivesSeparatePeaksWithoutLightingBassLine() {
        val field = ParticleField()
        repeat(10) { field.accept(listOf(0f, 0f, 0f, 1f), .02f, true) }
        assertTrue(field.amplitude(3f / 7.6f, 1f) > .45f)
        assertEquals(0f, field.brightness, 0f)
    }
}
