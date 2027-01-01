package com.yp.jupiter.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class PcmHistoryTest {
    @Test fun oversizedDirectWriteKeepsOnlyAcceptedStereoTail() {
        val history = PcmHistory(8000, 2, false, historyFrames = 400)
        val data = ByteBuffer.allocateDirect(5000).order(ByteOrder.nativeOrder())
        repeat(2500) { data.putShort(it.toShort()) }
        data.position(4600)
        history.write(data, 100)
        assertEquals(4600, data.position())
        assertEquals(5000, data.limit())
        assertArrayEquals(ShortArray(640) { (1660 + it).toShort() }, history.read(1125))
    }

    @Test fun disabledCaptureSkipsSamplesButPreservesHeadAlignment() {
        val history = PcmHistory(8000, 1, false)
        val pcm = ByteBuffer.allocate(640).order(ByteOrder.nativeOrder())
        repeat(320) { pcm.putShort(91) }
        history.write(pcm, 0, capture = false)
        assertNull(history.read(320))
        history.write(pcm, 0)
        assertArrayEquals(ShortArray(320) { 91 }, history.read(640))
        history.write(pcm, 0, capture = false)
        assertNull(history.read(640))
    }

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
