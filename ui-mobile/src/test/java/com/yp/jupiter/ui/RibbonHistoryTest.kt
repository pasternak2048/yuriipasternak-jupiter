package com.yp.jupiter.ui

import org.junit.Assert.*
import org.junit.Test

class RibbonHistoryTest {
    @Test fun briefSoundTravelsFromLeftToRightAndSettles() {
        val wave = RibbonHistory(1)
        repeat(6) { wave.advance(1f, 1f / 60) }
        val left = wave.sample(0)
        assertTrue(kotlin.math.abs(left) > .01f)
        assertEquals(0f, wave.sample(47), .001f)
        repeat(47) { wave.advance(0f, 1f / 60) }
        assertEquals(left, wave.sample(47), .001f)
        repeat(100) { wave.advance(0f, 1f / 60) }
        assertEquals(0f, wave.peak, 0f)
    }

    @Test fun refreshRateDoesNotChangeTravelSpeed() {
        val a = RibbonHistory(3)
        val b = RibbonHistory(3)
        repeat(36) { a.advance(.7f, 1f / 60) }
        repeat(72) { b.advance(.7f, 1f / 120) }
        for (i in 0..47) assertEquals(a.sample(i), b.sample(i), .001f)
    }
}
