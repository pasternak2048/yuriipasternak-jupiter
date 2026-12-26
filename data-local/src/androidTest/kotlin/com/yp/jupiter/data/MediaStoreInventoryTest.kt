package com.yp.jupiter.data

import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media
import androidx.test.platform.app.InstrumentationRegistry
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Exercise the platform's scoped, app-owned rows without requesting access to personal music. */
class MediaStoreInventoryTest {
    @Test fun pendingPublishedAndDeletedAudioOnThePrimaryVolume() = runBlocking {
        checkInventory("Music/JupiterTests", true)
    }

    @Test fun musicRootIsIncluded() = runBlocking {
        checkInventory("Music", true)
    }

    @Test fun excludesPodcastsEvenWithNestedMusicDirectory() = runBlocking {
        checkInventory("Podcasts/JupiterTests/Music", false)
    }

    @Test fun excludesRecordings() = runBlocking {
        if (Build.VERSION.SDK_INT >= 31) checkInventory("Recordings/JupiterTests", false)
    }

    @Test fun notificationOnlyAudioIsNotMusic() = runBlocking {
        checkInventory("Notifications/JupiterTests", false)
    }

    private suspend fun checkInventory(folder: String, expectedMusic: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val provider = AndroidScanProvider(context)
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        val name = "Jupiter-${UUID.randomUUID()}.wav"
        val uri = checkNotNull(resolver.insert(Media.getContentUri(volume), ContentValues().apply {
            put(Media.DISPLAY_NAME, name)
            put(Media.MIME_TYPE, "audio/wav")
            put(Media.RELATIVE_PATH, folder)
            put(Media.IS_PENDING, 1)
        }))
        suspend fun ownRow(): AudioFile? {
            val generation = if (Build.VERSION.SDK_INT >= 30) MediaStore.getGeneration(context, volume) else null
            val root = ScanRootRow(volume, volume, generation = generation)
            val files = mutableListOf<AudioFile>()
            provider.readVolume(root, files)
            return files.singleOrNull { it.uri == uri.toString() }
        }
        try {
            assertNull(ownRow())
            val bytes = 32_000
            val wav = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray())
                .putInt(16).putShort(1).putShort(1).putInt(8000).putInt(16000).putShort(2).putShort(16)
                .put("data".toByteArray()).putInt(bytes).array()
            checkNotNull(resolver.openOutputStream(uri)).use { it.write(wav) }
            assertEquals(1, resolver.update(uri, ContentValues().apply { put(Media.IS_PENDING, 0) }, null, null))
            if (!expectedMusic) {
                assertNull(ownRow())
                return
            }
            val file = requireNotNull(ownRow())
            assertEquals(name, file.name)
            assertEquals(folder, file.folder)
            val reader = AndroidAudioFiles(resolver)
            assertNotNull(reader.evidence(file.uri))
            assertEquals(2_000L, requireNotNull(reader.metadata(file)).durationMs)
        } finally {
            // Only the newly inserted URI is ever removed.
            resolver.delete(uri, null, null)
        }
        assertNull(ownRow())
    }
}
