package com.yp.jupiter.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class PcmHistoryTest {
    @Test fun readsPresentedStereoAcrossWrapWithoutMovingAudioBuffer() {
        val history = PcmHistory(8000, 2, false)
        assertNull(history.read(0))
        val data = ByteBuffer.allocate(18000).order(ByteOrder.nativeOrder())
        repeat(9000) { data.putShort(it.toShort()) }
        data.position(10000)
        history.write(data, 0)
        data.position(18000)
        history.write(data, 10000)
        assertEquals(18000, data.position())
        assertArrayEquals(ShortArray(640) { (7560 + it).toShort() }, history.read(4100))
        assertNull(history.read(500))
        history.reset()
        assertNull(history.read(4100))
    }

    @Test fun fullyPrefilledFloatClipIsAvailableOnFirstPoll() {
        val history = PcmHistory(8000, 1, true)
        val data = ByteBuffer.allocate(1280).order(ByteOrder.nativeOrder())
        repeat(320) { data.putFloat(if (it % 2 == 0) 1.2f else -1f) }
        history.write(data, 0)
        assertArrayEquals(ShortArray(320) { if (it % 2 == 0) 32767 else -32767 }, history.read(320))
    }
}
