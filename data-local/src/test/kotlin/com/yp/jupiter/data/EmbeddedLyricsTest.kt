package com.yp.jupiter.data

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmbeddedLyricsTest {
    private fun int(value: Int) = ByteBuffer.allocate(4).putInt(value).array()
    private fun String.bytes() = toByteArray(Charsets.ISO_8859_1)
    private fun read(file: ByteArray) = LyricsReader(file.size.toLong()) { offset, dest ->
        file.copyInto(dest, 0, offset.toInt(), offset.toInt() + dest.size)
        true
    }.read()

    private fun id3(frames: ByteArray, version: Byte = 3): ByteArray {
        require(frames.size < 128)
        return "ID3".bytes() + byteArrayOf(version, 0, 0) + int(frames.size) + frames
    }

    private fun frame(type: String, text: ByteArray) = type.bytes() + int(text.size) + byteArrayOf(0, 0) + text
    private val plain = frame("USLT", "\u0003ukrdesc\u0000".bytes() + "Тест".toByteArray())

    @Test fun prefersTimedTextAndKeepsMillisecondPrecision() {
        val sync = frame("SYLT", "\u0003eng\u0002\u0001\u0000one\u0000".bytes() + int(251) +
            "two\u0000".bytes() + int(62000))
        assertEquals("[00:00.251]one\n[01:02.000]two", read(id3(plain + sync, 4)))
        assertEquals("Тест", read(id3(plain)))
        val invalid = frame("SYLT", "\u0003eng\u0001\u0001\u0000bad\u0000".bytes() + int(7))
        assertEquals("Тест", read(id3(invalid + plain)))
    }

    @Test fun utf16DescriptionAndLyrics() {
        val lyrics = "[00:02]Тест"
        val frame = frame("USLT", "\u0001ukr\u0000\u0000".bytes() + lyrics.toByteArray(Charsets.UTF_16))
        assertEquals(lyrics, read(id3(frame)))
    }

    @Test fun vorbisCommentsInFlacAndOgg() {
        val text = "LYRICS=[00:01]Test".bytes()
        val comments = int(0) + int(1).reversedArray() + int(text.size).reversedArray() + text
        assertEquals("[00:01]Test", read("fLaC".bytes() + int(0x04000000 + comments.size) + comments))
        for (prefix in listOf("OpusTags", "\u0003vorbis")) {
            val packet = prefix.bytes() + comments
            val page = "OggS".bytes() + ByteArray(22) + byteArrayOf(2, 1, packet.size.toByte(), 0) + packet
            assertEquals("[00:01]Test", read(page))
        }
    }

    @Test fun mp4MetadataAfterAudio() {
        fun atom(name: String, body: ByteArray) = int(body.size + 8) + name.bytes() + body
        var data = atom("data", ByteArray(8) + "plain".bytes())
        for (name in listOf("©lyr", "ilst", "meta", "udta", "moov")) {
            data = atom(name, if (name == "meta") int(0) + data else data)
        }
        assertEquals("plain", read(atom("ftyp", "M4A ".bytes()) + atom("mdat", ByteArray(4096)) + data))
    }

    @Test fun rejectsOversizeAndTruncatedMetadata() {
        assertNull(read(id3(plain).dropLast(1).toByteArray()))
        assertNull(read("fLaC".bytes() + int(0x04ffffff) + int(0)))
        assertNull(read(id3("USLT".bytes() + int(Int.MAX_VALUE) + int(0))))
    }
}
