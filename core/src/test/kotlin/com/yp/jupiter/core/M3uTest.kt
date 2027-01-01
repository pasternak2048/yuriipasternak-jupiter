package com.yp.jupiter.core

import org.junit.Assert.*
import org.junit.Test

class M3uTest {
    private val a = Track(TrackId(1), "Вітер", "Artist", "", "", "Music/A", 8500, 1, 1, fileName = "one two.mp3")
    private val b = a.copy(id = TrackId(2), folder = "Music/B")
    private val c = a.copy(id = TrackId(3), fileName = "#ніч.flac")
    private val tracks = listOf(b, c, a)

    @Test fun relativeAndAbsoluteRoundTrips() {
        for (dir in listOf(null, "Music/A", "Download/Playlists", "")) {
            val bytes = M3u.encode("Ніч", tracks, dir)
            assertEquals(PlaylistPreview("Ніч", tracks.map { it.id }, 0), M3u.parse(bytes, "a.m3u8", tracks, dir))
        }
    }

    @Test fun resolvesWindowsFileUriAndRelativePaths() {
        val file = "\uFEFF#EXTM3U\r\nC:\\Music\\A\\one two.mp3\r\nfile:///sdcard/Music/B/one%20two.mp3\n../A/#ніч.flac"
        assertEquals(listOf(a.id,b.id,c.id), M3u.parse(file.toByteArray(), "List.m3u", tracks, "Music/Lists").tracks)
    }

    @Test fun ignoresAmbiguityRemoteUnavailableAndDuplicates() {
        val data = "one two.mp3\nMusic/B/one two.mp3\nMusic/B/one two.mp3\nhttps://host/Music/A/one two.mp3\n./#ніч.flac\nmissing"
        val result = M3u.parse(data.toByteArray(), "List.m3u", listOf(a,b,c.copy(available=false)))
        assertEquals(PlaylistPreview("List", listOf(b.id), 5), result)
    }

    @Test fun legacyCyrillicPlaylist() {
        val bytes = "Music/A/#ніч.flac".toByteArray(charset("windows-1251"))
        assertEquals(listOf(c.id), M3u.parse(bytes, "List.m3u", tracks).tracks)
    }

    @Test fun rejectsBinaryAndMalformedUtf8() {
        for (bytes in listOf(byteArrayOf(0),byteArrayOf(-1))) {
            assertTrue(runCatching { M3u.parse(bytes,"a.m3u8",tracks) }.isFailure)
        }
    }
}
