package com.yp.jupiter.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ScanPlanTest {
    private val root = ScanRootRow("external_primary", "Phone", providerVersion = "v1", generation = 1)
    private val tree = ScanRootRow("tree:one", "Music", treeUri = "content://docs/tree/one")
    private val empty = ScanSnapshot(emptyList(), emptyList(), emptyList())
    private fun file(n: Int) = AudioFile(
        root.rootId, "content://media/audio/$n", "primary:Music/$n.wav", "$n.wav", "Music",
        "audio/wav", 100, 1000, 1, title = "Track $n",
    )

    private class Reader : AudioFiles {
        var tagReads = 0
        var evidenceReads = 0
        var unavailable = false
        var identity: String? = null
        override suspend fun evidence(uri: String): String? {
            evidenceReads++
            return if (unavailable) null else identity ?: uri.substringAfterLast("/")
        }
        override suspend fun metadata(file: AudioFile): TrackRow {
            tagReads++
            return TrackRow(title = file.title, addedAtMs = 0)
        }
        override suspend fun cover(uri: String, edge: Int) = null
    }

    private suspend fun delta(
        view: Inventory, from: ScanSnapshot = empty, reader: Reader = Reader(),
    ): ScanDelta {
        val plan = ScanPlan(from, view)
        return plan.reconcile(view.files.map { plan.inspect(it, reader) }, 30)
    }

    private fun ScanDelta.initial() = ScanSnapshot(roots, tracks, sources)

    @Test fun migratedTitlePresenceInspectsTagsOnceAndKeepsTrackId() = runBlocking {
        val view = Inventory(listOf(root), listOf(file(1)))
        val before = delta(view).initial()
        val legacy = before.copy(tracks = before.tracks.map { it.copy(titleMissing = null) })
        val reader = Reader()
        val refreshed = delta(view, legacy, reader)
        assertEquals(before.tracks.single().trackId, refreshed.tracks.single().trackId)
        assertEquals(false, refreshed.tracks.single().titleMissing)
        assertTrue(delta(view, before.copy(tracks = refreshed.tracks), reader).tracks.isEmpty())
        assertEquals(1, reader.tagReads)
    }

    @Test fun migratedYearBackfillsOnceWithoutReplacingTrackIds() = runBlocking {
        assertEquals(1997, tagYear("1997-04-28"))
        assertNull(tagYear("0000"))
        assertNull(tagYear("unknown"))
        val view = Inventory(listOf(root), listOf(file(1).copy(year = 2001), file(2)))
        val before = delta(view).initial()
        val legacy = before.copy(tracks = before.tracks.map { it.copy(year = -1) })
        val reader = Reader()
        val refreshed = delta(view, legacy, reader)
        assertEquals(listOf(2001, 0), refreshed.tracks.map { it.year })
        assertEquals(before.tracks.map { it.trackId }, refreshed.tracks.map { it.trackId })
        assertTrue(delta(view, before.copy(tracks = refreshed.tracks), reader).tracks.isEmpty())
        assertEquals(1, reader.tagReads)
    }

    @Test fun opaqueProviderRenameUpdatesFileAndNestedPathWithoutRetagging() = runBlocking {
        val item = file(1).copy(rootId = tree.rootId, locator = "provider:opaque", generation = null)
        val reader = Reader()
        val before = delta(Inventory(listOf(tree), listOf(item)), reader = reader).initial()
        val moved = item.copy(name = "02 Intro.wav", folder = "Music/Album/Set")
        val track = delta(Inventory(listOf(tree), listOf(moved)), before, reader).tracks.single()
        assertEquals(before.tracks.single().trackId, track.trackId)
        assertEquals("Track 1", track.title)
        assertEquals(moved.name, track.fileName)
        assertEquals(moved.folder, track.folder)
        assertEquals(1, reader.tagReads)
    }

    @Test fun eightThousandTracksSkipUnchangedMetadataAndApplyOnlyTheDelta() = runBlocking {
        val original = Inventory(listOf(root), List(8001, ::file))
        val reader = Reader()
        val saved = delta(original, reader = reader).initial()
        assertEquals(8001, saved.tracks.size)
        assertEquals(8001, reader.tagReads)
        val unchanged = delta(original, saved, reader)
        assertTrue(unchanged.tracks.isEmpty() && unchanged.sources.isEmpty())
        assertEquals(8001, reader.evidenceReads)
        val revised = original.files.dropLast(1).mapIndexed { index, item ->
            if (index < 80) item.copy(title = "New $index", generation = 2) else item
        } + file(9000).copy(generation = 2)
        val update = delta(Inventory(listOf(root.copy(generation = 2)), revised), saved, reader)
        assertEquals(8001, update.availableCount)
        assertEquals(81, update.tracks.size)
        assertEquals(8082, reader.tagReads)
        assertEquals(saved.tracks[0].trackId, update.tracks.first().trackId)
        assertEquals("New 0", update.tracks.first().title)
        assertEquals(1, update.sources.count { !it.available })
        assertEquals(8002L, update.tracks.last().trackId)
    }

    @Test fun mixedScanRetriesOnlyPresentFilesAndKeepsOfflineRowsAtScale() = runBlocking {
        val local = List(8001, ::file)
        val external = file(9000).copy(rootId = tree.rootId, generation = null)
        val saved = delta(Inventory(listOf(root, tree), local + external)).initial()
        val updated = local.mapIndexed { index, item ->
            if (index < 2) item.copy(generation = 2) else item
        }
        val offline = Inventory(listOf(root.copy(generation = 2), tree.copy(available = false)), updated)
        val reader = Reader().apply { unavailable = true }
        val failed = delta(offline, saved, reader)
        assertEquals(2, reader.evidenceReads)
        assertEquals(0, reader.tagReads)
        assertEquals(7999, failed.availableCount)
        assertEquals(2, failed.skipped)
        assertEquals(2, failed.sources.size)
        assertTrue(failed.sources.all { it.needsRetry && !it.available })

        val pending = saved.copy(
            roots = failed.roots,
            sources = (saved.sources + failed.sources).associateBy { it.uri }.values.toList(),
        )
        reader.unavailable = false
        val recovered = delta(offline.copy(files = updated.drop(1)), pending, reader)
        assertEquals(8000, recovered.availableCount)
        assertEquals(0, recovered.skipped)
        assertEquals(1, reader.tagReads)
        assertEquals(saved.tracks[1].trackId, recovered.tracks.single().trackId)
        assertEquals(2, recovered.sources.size)
        assertTrue(recovered.sources.single { it.uri == local[1].uri }.available)
        val deleted = recovered.sources.single { it.uri == local[0].uri }
        assertFalse(deleted.available)
        assertFalse(deleted.needsRetry)
    }

    @Test fun sameFileInTwoRootsSurvivesLossOfOneAndRemount() = runBlocking {
        val media = file(1)
        val doc = media.copy(rootId = tree.rootId, uri = "content://docs/1", generation = null)
        val saved = delta(Inventory(listOf(root, tree), listOf(media, doc))).initial()
        assertEquals(1, saved.tracks.size)
        assertEquals(1, saved.sources.map { it.trackId }.distinct().size)
        val offline = root.copy(available = false)
        val detached = delta(Inventory(listOf(offline, tree), listOf(doc)), saved)
        assertEquals(1, detached.availableCount)
        assertTrue(detached.sources.isEmpty())
        val reads = Reader()
        val remount = delta(Inventory(listOf(root, tree), listOf(media, doc)),
            saved.copy(roots = listOf(offline, tree)), reads)
        assertEquals(2, reads.evidenceReads)
        assertEquals(saved.tracks.single().trackId, remount.tracks.single().trackId)
    }

    @Test fun reusedIdGetsNewIdentityAndTemporarilyUnreadableContentRetries() = runBlocking {
        val item = file(9)
        val initial = Inventory(listOf(root), listOf(item))
        val saved = delta(initial).initial()
        val changed = Inventory(listOf(root.copy(generation = 2)), listOf(item.copy(generation = 2)))
        val failed = delta(changed, saved, Reader().apply { unavailable = true })
        assertTrue(failed.sources.single().needsRetry)
        assertFalse(failed.sources.single().available)
        val retried = delta(changed, saved.copy(roots = failed.roots, sources = failed.sources))
        assertEquals(saved.tracks.first().trackId, retried.sources.single().trackId)
        val replacement = delta(changed, saved, Reader().apply { identity = "different" })
        assertNotEquals(saved.tracks.first().trackId, replacement.tracks.single().trackId)
    }

    @Test fun renamePreservesVerifiedIdentityWithoutMergingCopiesOrReplacements() = runBlocking {
        val before = delta(Inventory(listOf(root), listOf(file(1)))).initial()
        val renamed = file(1).copy(locator = "primary:Music/renamed.wav", name = "renamed.wav", generation = 2)
        val current = Inventory(listOf(root.copy(generation = 2)), listOf(renamed, file(2)))
        val update = delta(current, before, Reader().apply { identity = "1" })
        val original = before.tracks.single().trackId
        assertEquals(original, update.sources.single { it.uri == renamed.uri }.trackId)
        assertNotEquals(original, update.sources.single { it.uri == file(2).uri }.trackId)
        val replacement = delta(current.copy(files = listOf(renamed)), before, Reader().apply { identity = "other" })
        assertNotEquals(original, replacement.sources.single().trackId)
    }

    @Test fun restoredCopyAtOldLocatorDoesNotStealTheMovedTrack() = runBlocking {
        val saved = delta(Inventory(listOf(root), listOf(file(1)))).initial()
        val sameAudio = Reader().apply { identity = "1" }
        val moved = delta(Inventory(listOf(root), listOf(file(2))), saved, sameAudio)
        val afterMove = saved.copy(tracks = moved.tracks, sources = moved.sources)
        val fresh = file(1).copy(uri = file(3).uri)
        val both = Inventory(listOf(root), listOf(fresh, file(2)))
        val blocked = ScanPlan(afterMove, both)
        val partial = blocked.reconcile(listOf(blocked.inspect(fresh, sameAudio), null), 31)
        val interim = afterMove.copy(
            tracks = afterMove.tracks + partial.tracks,
            sources = (afterMove.sources + partial.sources).associateBy { it.uri }.values.toList(),
        )
        val retry = delta(both, interim, sameAudio)
        val originalId = saved.tracks.single().trackId
        assertNotEquals(originalId, partial.sources.single { it.uri == fresh.uri }.trackId)
        assertEquals(originalId, retry.sources.single { it.uri == file(2).uri }.trackId)
        for (order in listOf(listOf(file(1), file(2)), listOf(file(2), file(1)), listOf(fresh, file(2)))) {
            val copies = delta(Inventory(listOf(root), order), afterMove, sameAudio)
            val all = (afterMove.sources + copies.sources).associateBy { it.uri }
            assertEquals(saved.tracks.single().trackId, all.getValue(file(2).uri).trackId)
            assertEquals(2, all.values.filter { it.available }.map { it.trackId }.toSet().size)
            assertEquals(2, copies.availableCount)
            val snapshot = afterMove.copy(tracks = afterMove.tracks + copies.tracks, sources = all.values.toList())
            val unchanged = delta(Inventory(listOf(root), order), snapshot, sameAudio)
            assertTrue(unchanged.tracks.isEmpty() && unchanged.sources.isEmpty())
        }
    }

    @Test fun unrelatedVolumeChangesCanCommitWhileAudioRacesRequireRetry() {
        val original = Inventory(listOf(root), listOf(file(1)))
        assertTrue(original.matches(original.copy(roots = listOf(root.copy(generation = 2)))))
        assertFalse(original.matches(original.copy(files = listOf(file(2)))))
        assertFalse(original.matches(original.copy(roots = listOf(root.copy(providerVersion = "new")))))
        assertFalse(original.matches(original.copy(roots = listOf(root.copy(generation = 0)))))
    }
}
