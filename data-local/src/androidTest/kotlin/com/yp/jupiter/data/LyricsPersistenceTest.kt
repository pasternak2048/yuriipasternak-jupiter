package com.yp.jupiter.data

import android.content.ContentValues
import android.os.Process
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.TrackId
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class LyricsPersistenceTest {
    @Test fun importedCopyAndDelay() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val store = LocalLyrics(context)
        val id = TrackId(-91L)
        val phase = InstrumentationRegistry.getArguments().getString("lyricsPhase")
        if (phase != "restore") {
            val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                ContentValues().apply {
                    put("_display_name", "Jupiter-" + UUID.randomUUID() + ".lrc")
                    put("mime_type", "application/octet-stream")
                    put("is_pending", 1)
                }))
            try {
                fun write(text: String) = requireNotNull(resolver.openOutputStream(uri, "wt"))
                    .use { it.write(text.toByteArray()) }
                write("\uFEFF[00:00.00]Intro\r\n[00:02.50]Рядок\r\n")
                assertTrue(store.save(id, uri.toString()))
                assertTrue(store.saveDelay(id, 150))
                write("No timed lines")
                assertFalse(store.save(id, uri.toString()))
            } finally {
                resolver.delete(uri, null, null)
            }
            if (phase == "save") {
                context.getSharedPreferences("test", 0).edit().putInt("pid", Process.myPid()).commit()
                return
            }
        } else {
            val previous = context.getSharedPreferences("test", 0).getInt("pid", -1)
            assertTrue(previous > 0 && previous != Process.myPid())
        }
        try {
            val lyrics = LocalLyrics(context).load(id, "", emptyList())
            assertTrue(lyrics.imported)
            assertEquals("Рядок", lyrics.lines[1].text)
            assertEquals(150, lyrics.delayMs)
            assertEquals(0, lyrics.current(2649))
            assertEquals(1, lyrics.current(2650))
            assertEquals(2650L, lyrics.seekPosition(1))
            assertEquals(0, store.load(TrackId(-92), "", emptyList()).delayMs)
        } finally {
            assertTrue(store.save(id, null))
            assertTrue(store.saveDelay(id, 0))
        }
        assertEquals(0, store.load(id, "", emptyList()).delayMs)
        assertFalse(store.load(id, "", emptyList()).imported)
    }
}
