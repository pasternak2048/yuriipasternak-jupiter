package com.yp.jupiter.data

import org.junit.Assert.*
import org.junit.Test

class LocalLyricsTest {
    @Test fun delayAndFileOffsetComposeForHighlightAndSeek() {
        val song = parseLyrics("[offset:100]\n[00:01]First\n[00:02]Second")
        val late = song.copy(delayMs = 250)
        assertEquals(-1, late.current(1149))
        assertEquals(0, late.current(1150))
        assertEquals(2150L, late.seekPosition(1))
        val early = song.copy(delayMs = -1000)
        assertEquals(0L, early.seekPosition(0))
        assertEquals(1, early.current(900))
    }

    @Test fun offsetsRepeatedTimesAndSeeking() {
        val lyrics = parseLyrics("[offset:+100]\n[00:03][00:01.2]A\n[00:02.04]B\n[00:02.040]C")
        assertEquals(listOf(1100L,1940L,2900L), lyrics.lines.map { it.timeMs })
        assertEquals("B\nC", lyrics.lines[1].text)
        assertEquals(listOf(-1,0,2,1), listOf(1099L,1100L,4000L,2000L).map(lyrics::current))
    }

    @Test fun plainTextAndEmptyCues() {
        assertEquals(-1, parseLyrics("First\nSecond").current(900))
        assertEquals("", parseLyrics("[00:00]A\n[00:03]").lines.last().text)
        assertTrue(parseLyrics("[ar:Artist]\n[ti:Title]").lines.isEmpty())
    }
}
