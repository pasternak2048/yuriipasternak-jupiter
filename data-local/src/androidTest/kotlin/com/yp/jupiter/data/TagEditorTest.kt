package com.yp.jupiter.data

import android.content.ContentValues
import android.graphics.Bitmap
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.ScanState
import com.yp.jupiter.core.TagEdit
import com.yp.jupiter.core.TagResult
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class TagEditorTest {
    @Test fun mp3RoundTrip() = roundTrip("mp3", "audio/mpeg")
    @Test fun flacRoundTrip() = roundTrip("flac", "audio/flac")
    @Test fun m4aRoundTrip() = roundTrip("m4a", "audio/mp4")

    private fun roundTrip(extension: String, mime: String) = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val resolver = context.contentResolver
        val bytes = instrumentation.context.assets.open("Engine0.$extension").use { it.readBytes() }
        val name = "Jupiter-${UUID.randomUUID()}.$extension"
        val folder = "Music/JupiterTests"
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        val uri = requireNotNull(resolver.insert(Media.getContentUri(volume), ContentValues().apply {
            put(Media.DISPLAY_NAME, name)
            put(Media.RELATIVE_PATH, folder)
            put(Media.MIME_TYPE, mime)
            put(Media.IS_PENDING, 1)
        }))
        try {
            requireNotNull(resolver.openOutputStream(uri)).use { it.write(bytes) }
            assertEquals(1, resolver.update(uri, ContentValues().apply { put(Media.IS_PENDING, 0) }, null, null))
            val audio = AndroidAudioFiles(resolver)
            val db = Room.inMemoryDatabaseBuilder(context, JupiterDatabase::class.java).build()
            val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            try {
                // Only this test's URI is ever exposed to the scanner. Force a fresh tag read on each scan.
                var file = AudioFile(volume, uri.toString(), "$volume:$folder/$name", name, folder,
                    mime, bytes.size.toLong(), 1L)
                val provider = object : ScanProvider {
                    override fun accessible(root: ScanRootRow) = true
                    override suspend fun retain(treeUri: String) = null
                    override fun release(treeUri: String) = Unit
                    override suspend fun inventory(known: List<ScanRootRow>) =
                        Inventory(listOf(ScanRootRow(volume, volume)), listOf(file))
                }
                val indexer = ManualIndexer(db, provider, audio, scope)
                val editor = TagEditor(context, db, audio)
                // A failed prior run may have intentionally retained a private recovery copy.
                db.catalog().insertTrack(TrackRow(trackId = android.content.ContentUris.parseId(uri),
                    title = "Reserved ID", addedAtMs = 0))
                suspend fun scan() = withTimeout(20_000) {
                    val size = requireNotNull(resolver.openFileDescriptor(uri, "r")).use { it.statSize }
                    file = file.copy(sizeBytes = size, modifiedAtMs = file.modifiedAtMs + 1)
                    indexer.scan()
                    assertEquals(ScanState.Complete(1, 0), indexer.state.first { it !is ScanState.Running })
                    db.catalog().tracks().first().single { it.available }.track()
                }
                val initial = scan()
                val id = initial.id
                val image = ByteArrayOutputStream().apply {
                    val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.CYAN)
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, this))
                    bitmap.recycle()
                }.toByteArray()
                val desired = initial.copy(title = "Зорі", titleMissing = false, artist = "Jupiter",
                    album = "Orbit", albumArtist = "Solar", year = 2025, genre = "Ambient",
                    trackNumber = 7, discNumber = 2)
                // Simulate a provider that fails the first metadata read after writing.
                val failing = object : AudioFiles by audio {
                    override suspend fun metadata(file: AudioFile): TrackRow? = null
                }
                assertEquals(TagResult.Failed, TagEditor(context, db, failing).edit(TagEdit(desired, image)))
                assertArrayEquals(bytes, requireNotNull(resolver.openInputStream(uri)).use { it.readBytes() })
                assertEquals(TagResult.Saved, editor.edit(TagEdit(desired, image)))
                assertEquals(TagResult.Changed, editor.edit(TagEdit(desired)))
                assertTrue(editor.hasOriginal(id))
                val embedded = requireNotNull(audio.metadata(file))
                assertEquals(desired.title, embedded.title)
                assertEquals(desired.artist, embedded.artist)
                assertEquals(desired.album, embedded.album)
                assertEquals(desired.albumArtist, embedded.albumArtist)
                assertEquals("year", desired.year, embedded.year)
                assertEquals(desired.genre, embedded.genre)
                assertEquals("track number", desired.trackNumber, embedded.trackNumber)
                assertEquals("disc number", desired.discNumber, embedded.discNumber)
                assertNotNull(audio.cover(file.uri, 64))
                val tagged = scan()
                assertEquals(id, tagged.id)
                assertEquals(desired.title, tagged.title)
                assertNotEquals(initial.artworkRevision, tagged.artworkRevision)
                assertEquals(TagResult.Saved, editor.edit(TagEdit(tagged.copy(title = "Night"))))
                assertNotNull(audio.cover(file.uri, 64))
                val renamed = scan()
                assertEquals("Night", renamed.title)
                assertEquals(TagResult.Saved, editor.edit(TagEdit(renamed, byteArrayOf())))
                assertNull(audio.cover(file.uri, 64))
                assertEquals(id, scan().id)
                assertEquals(TagResult.Saved, TagEditor(context, db, audio).restore(id))
                assertArrayEquals(bytes, requireNotNull(resolver.openInputStream(uri)).use { it.readBytes() })
                val restored = scan()
                assertEquals(id, restored.id)
                assertEquals(initial.title, restored.title)
                // Recreate a terminated process halfway through a buffered rewrite.
                val dir = java.io.File(context.noBackupFilesDir, "tag-originals")
                java.io.File(dir, id.value.toString()).writeBytes(bytes)
                val staged = bytes.copyOf().apply { fill(0, 0, 512) }
                java.io.File(dir, "stage-${id.value}.$extension").writeBytes(staged)
                java.io.File(dir, "pending-${id.value}").writeText(uri.toString())
                requireNotNull(resolver.openOutputStream(uri, "wt")).use { out ->
                    out.write(staged, 0, 256)
                    out.write(bytes, 256, bytes.size - 256)
                }
                assertEquals(TagResult.RecoveryNeeded, editor.edit(TagEdit(restored)))
                assertEquals(TagResult.Saved, TagEditor(context, db, audio).restore(id))
                assertArrayEquals(bytes, requireNotNull(resolver.openInputStream(uri)).use { it.readBytes() })
            } finally {
                scope.coroutineContext.job.cancelAndJoin()
                db.close()
            }
        } finally {
            resolver.delete(uri, null, null)
        }
    }
}
