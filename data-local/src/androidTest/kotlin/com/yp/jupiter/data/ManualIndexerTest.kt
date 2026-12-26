package com.yp.jupiter.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.ScanState
import com.yp.jupiter.core.TrackId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Isolated from shared storage. Real Android Room, deterministic provider revisions. */
@RunWith(AndroidJUnit4::class)
class ManualIndexerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, JupiterDatabase::class.java
    ).build()
    private val root = ScanRootRow("primary", "Music", providerVersion = "v", generation = 1)
    private val reads = AtomicInteger()
    private val entered = CompletableDeferred<Unit>()
    @Volatile private var hold = false
    @Volatile private var view = Inventory(listOf(root), emptyList())
    @Volatile private var replaced = false
    @Volatile private var denied = false
    private val provider = object : ScanProvider {
        override fun accessible(root: ScanRootRow) = true
        override suspend fun retain(treeUri: String) = null
        override fun release(treeUri: String) = Unit
        override suspend fun inventory(known: List<ScanRootRow>): Inventory {
            if (denied) throw SecurityException()
            return view
        }
    }
    private val audio = object : AudioFiles {
        override suspend fun cover(uri: String, edge: Int) = null
        override suspend fun evidence(uri: String): String {
            if (hold) {
                entered.complete(Unit)
                awaitCancellation()
            }
            return if (replaced && uri.startsWith("content://media/")) "new" else uri.substringAfterLast("/")
        }
        override suspend fun metadata(file: AudioFile): TrackRow {
            reads.incrementAndGet()
            return TrackRow(title = file.name, addedAtMs = 0)
        }
    }
    private val catalog = RoomCatalog(db.catalog(), audio) { _, _ -> byteArrayOf(1) }
    private val indexer = ManualIndexer(db, provider, audio, scope)

    @After fun close() {
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
        db.close()
    }

    private fun file(i: Int) = AudioFile("primary", "content://media/$i", "music/$i",
        "Track $i", "Music", "audio/wav", 15000, 5000, 1)

    private suspend fun scan(): ScanState {
        indexer.scan()
        return withTimeout(120_000) { indexer.state.first { it !is ScanState.Running } }
    }

    @Test fun missingArtworkUsesFallback() = runBlocking {
        view = view.copy(files = listOf(file(1)))
        assertEquals(ScanState.Complete(1, 0), scan())
        assertArrayEquals(byteArrayOf(1), catalog.artwork(catalog.tracks.first().single().id, 512))
    }

    @Test fun eightThousandAndOneTracksRescanAndDelete() = runBlocking {
        view = Inventory(listOf(root), List(8001, ::file))
        assertEquals(ScanState.Complete(8001, 0), scan())
        assertEquals(8001, catalog.tracks.first().count { it.available })
        assertEquals(ScanState.Complete(8001, 0), scan())
        assertEquals(8001, reads.get())
        view = view.copy(files = view.files.drop(1))
        assertEquals(ScanState.Complete(8000, 0), scan())
        assertFalse(catalog.track(TrackId(1))!!.available)
        assertEquals(8001, reads.get())
    }

    @Test fun cancellationAndRevocationDoNotPublishPartialResults() = runBlocking {
        view = view.copy(files = listOf(file(1)))
        assertEquals(ScanState.Complete(1, 0), scan())
        val old = db.catalog().allSources()
        hold = true
        view = view.copy(files = listOf(file(2)))
        indexer.scan()
        withTimeout(5000) { entered.await() }
        indexer.cancel()
        withTimeout(5000) { indexer.state.first { it == ScanState.Cancelled } }
        assertEquals(old, db.catalog().allSources())
        denied = true
        assertEquals(ScanState.PermissionRequired, scan())
        assertEquals(old, db.catalog().allSources())
    }

    @Test fun replacementCannotPlayUnderOldIdentityAndVerifiedSecondRootStillWorks() = runBlocking {
        val tree = ScanRootRow("tree", "Music", "content://tree/root")
        val document = file(1).copy(rootId = "tree", uri = "content://docs/1", generation = null)
        view = Inventory(listOf(root, tree), listOf(file(1), document))
        assertEquals(ScanState.Complete(1, 0), scan())
        val id = catalog.tracks.first().single().id
        assertEquals(file(1).uri, catalog.localUri(id))
        replaced = true
        assertEquals(document.uri, catalog.localUri(id))
        db.catalog().removeRoot(tree.rootId)
        assertNull(catalog.localUri(id))
    }
}
