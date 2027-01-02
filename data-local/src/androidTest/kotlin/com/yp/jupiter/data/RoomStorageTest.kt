package com.yp.jupiter.data

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.Checkpoint
import com.yp.jupiter.core.BackupExtras
import com.yp.jupiter.core.SoundSettings
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.ListeningEvent
import com.yp.jupiter.core.PlayId
import com.yp.jupiter.core.PlaylistId
import com.yp.jupiter.core.QueueEntry
import com.yp.jupiter.core.QueueState
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.core.TrackStats
import com.yp.jupiter.core.TransitionSettings
import com.yp.jupiter.core.UserSettings
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "storage-test-${UUID.randomUUID()}.db"
    private lateinit var db: JupiterDatabase

    private fun open() = Room.databaseBuilder(context, JupiterDatabase::class.java, name)
        .addMigrations(migration1To2, migration2To3, migration3To4, migration4To5, migration5To6, migration6To7).build()

    @Before
    fun setUp() {
        db = open()
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(name)
    }

    private suspend fun seed(title: String = "Music"): TrackId =
        TrackId(db.catalog().insertTrack(TrackRow(title = title, addedAtMs = 10)))

    private val extras = BackupExtras(SoundSettings(equalizer = true, bands = listOf(-1, 0, 1, 2, 3)),
        "uk", true, setOf("Music/Pop"), mapOf("Tracks" to "Oldest"))

    private suspend fun exportSample(): ByteArray {
        val tracks = listOf(seed("First"), seed("Second"))
        db.catalog().putRoot(ScanRootRow("source", "Music"))
        db.catalog().putSources(tracks.mapIndexed { i, track ->
            SourceRow("source", "song$i", track.value, identityEvidence = "audio$i")
        })
        val library = RoomCollections(db)
        library.toggleFavorite(tracks.first())
        library.createPlaylist("Road", tracks.reversed())
        library.createPlaylist("Empty", emptyList())
        RoomPreferences(db.library()).saveSettings(UserSettings(lightTheme = true))
        db.playback().putPlay(PlayRow("listen", "entry", tracks.first().value, 10, 40_000, 80_000, true, 50_000,
            finished = true, shuffled = true, interrupted = false))
        val bytes = java.io.ByteArrayOutputStream()
        RoomBackup(db).export(bytes, extras)
        return bytes.toByteArray()
    }

    @Test fun hourlyHistory() = runBlocking {
        val id = seed()
        for ((i, time) in listOf(10L, 100L, 3_600_010L).withIndex()) {
            db.playback().putPlay(PlayRow("listen$i", "entry$i", id.value, time, 40_000, 80_000, true, time + 40_000))
        }
        val rows = RoomPlaybackStore(db).history.first()
        check(rows.map { it.starts }.sorted() == listOf(1L, 2L))
        check(rows.sumOf { it.qualifiedPlays } == 3L && rows.sumOf { it.listenedMs } == 120_000L)
    }

    @Test fun backupRoundTrip() = runBlocking {
        val bytes = exportSample()
        val backup = RoomBackup(db)
        val library = RoomCollections(db)
        val player = RoomPlaybackStore(db)
        val local = backup.preview(bytes.inputStream())
        assertEquals(2, local.matched)
        assertEquals(extras, local.extras)
        backup.restore(local)
        val evidence = player.challengePlays.first().single()
        assertTrue(evidence.finished && evidence.shuffled && !evidence.interrupted)
        assertEquals(listOf(TrackId(2), TrackId(1)), library.playlists.first().first().tracks)
        val queue = QueueState(listOf(QueueEntry(EntryId("active"), TrackId(1))), revision = 1)
        assertTrue(player.save(Checkpoint(1, queue, 100, ListeningEvent(PlayId("active"), TrackId(1), 5))))
        // Simulate a new scan under different IDs with only one of the songs.
        val newId = seed("Renamed")
        db.catalog().putSources(listOf(
            SourceRow("source", "song0", newId.value, identityEvidence = "audio0"),
            SourceRow("source", "song1", 2, identityEvidence = "different"),
        ))
        RoomPreferences(db.library()).saveSettings(UserSettings())
        val partial = backup.preview(bytes.inputStream())
        assertEquals(1, partial.missing)
        assertEquals(1, partial.matched)
        backup.restore(partial)
        assertEquals(listOf(newId), library.favorites.first())
        assertEquals(listOf(listOf(newId), emptyList()), library.playlists.first().map { it.tracks })
        assertEquals(TrackStats(newId, 10, 1, 1, 40_000), player.statistics.first().single())
        assertTrue(RoomPreferences(db.library()).settings.first().lightTheme)
        assertEquals(queue, player.restore().queue)
        assertEquals(100L, player.restore().positionMs)
    }

    @Test fun backupRejectsInvalidAndStale() = runBlocking {
        val bytes = exportSample()
        val backup = RoomBackup(db)
        val preview = backup.preview(bytes.inputStream())
        assertTrue(runCatching { backup.preview(bytes.copyOf(bytes.size - 3).inputStream()) }.isFailure)
        assertTrue(runCatching { backup.preview(String(bytes).replace("\"jupiter\":2", "\"jupiter\":8").byteInputStream()) }.isFailure)
        db.catalog().putSources(listOf(SourceRow("source", "song0", 1, identityEvidence = "different")))
        assertTrue(runCatching { backup.restore(preview) }.isFailure)
        assertEquals(listOf(TrackId(1)), RoomCollections(db).favorites.first())
        assertEquals(2, RoomCollections(db).playlists.first().size)
    }

    @Test fun legacyBackupRetainsPlaysWithoutInferringChallengeEvidence() = runBlocking {
        val legacy = String(exportSample()).replace("\"jupiter\":2", "\"jupiter\":1")
            .replace("50000,true,true,false]", "50000]")
        val backup = RoomBackup(db)
        backup.restore(backup.preview(legacy.byteInputStream()))
        val play = RoomPlaybackStore(db).challengePlays.first().single()
        assertTrue(play.event.qualified && play.interrupted)
        assertFalse(play.finished || play.shuffled)
    }

    @Test fun duplicateCandidatesIgnoreAliasesAndUnavailableSources() = runBlocking {
        val dao = db.catalog()
        val catalog = RoomCatalog(dao, AndroidAudioFiles(context.contentResolver)) { _, _ -> byteArrayOf() }
        val first = seed()
        val second = seed()
        val other = seed()
        dao.putRoot(ScanRootRow("a", "Music"))
        dao.putRoot(ScanRootRow("b", "Folder"))
        dao.putSources(listOf(
            SourceRow("a", "1", first.value, identityEvidence = "sample"),
            SourceRow("b", "1", first.value, identityEvidence = "sample"),
            SourceRow("b", "2", second.value, identityEvidence = "sample"),
            SourceRow("a", "3", other.value, identityEvidence = "sample", available = false),
            SourceRow("a", "4", other.value),
            SourceRow("a", "5", seed().value),
        ))
        assertEquals(listOf(listOf(first, second)), catalog.duplicateCandidates.first())
        dao.putRoot(ScanRootRow("b", "Folder", available = false))
        assertTrue(catalog.duplicateCandidates.first().isEmpty())
    }

    @Test fun upgradesV1WithoutChangingTrackIdsOrTagTitles() = runBlocking {
        db.close()
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val schema = assets.open("com.yp.jupiter.data.JupiterDatabase/1.json")
            .bufferedReader().use { org.json.JSONObject(it.readText()) }
        val tables = schema.getJSONObject("database").getJSONArray("entities")
        context.openOrCreateDatabase(name, 0, null).use { old ->
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                val tableName = table.getString("tableName")
                fun create(item: org.json.JSONObject) {
                    old.execSQL(item.getString("createSql").replace("\${TABLE_NAME}", tableName))
                }
                create(table)
                val indices = table.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) create(indices.getJSONObject(j))
            }
            old.execSQL("INSERT INTO tracks VALUES (42,'Title','title','','','','Music/Set',10000,5,1,0,0,'','')")
            old.execSQL("INSERT INTO scan_roots VALUES ('primary','Phone',NULL,1,NULL,NULL)")
            old.execSQL("INSERT INTO sources VALUES ('primary','content://42',42,'primary:Music/Set/03 Intro.mp3',1,20,1,NULL,'e',0)")
            old.execSQL("INSERT INTO settings VALUES (1,1,-1,0,1,9)")
            old.execSQL("INSERT INTO session VALUES (1,1,0,NULL,0,1,0,NULL)")
            old.execSQL("INSERT INTO play_events VALUES ('old','entry',42,10,10000,10000,1,10000)")
            old.version = 1
        }
        db = open()
        val track = requireNotNull(db.catalog().track(42)).track()
        val queue = RoomPlaybackStore(db).restore().queue
        val oldPlay = RoomPlaybackStore(db).challengePlays.first().single()
        assertTrue(oldPlay.event.qualified && oldPlay.interrupted)
        assertFalse(oldPlay.finished || oldPlay.shuffled)
        assertTrue(queue.repeat)
        assertFalse(queue.repeatOne)
        assertEquals("Title", track.title)
        assertEquals("03 Intro.mp3", track.fileName)
        assertEquals(0, track.year)
        assertEquals(-1, db.catalog().track(42)?.row?.year)
        assertTrue(track.tagsPending)
        assertEquals("Music/Set", track.folder)
        assertEquals(UserSettings(true, -1, TransitionSettings(false, true, 9)), RoomPreferences(db.library()).settings.first())
    }

    @Test
    fun challengeEvidenceSurvivesCheckpointsAndDoesNotLeakBetweenListens() = runBlocking {
        val id = seed()
        val store = RoomPlaybackStore(db)
        val queue = QueueState(listOf(QueueEntry(EntryId("one"), id)), shuffle = true, revision = 1)
        val first = ListeningEvent(PlayId("z"), id, 1, 1000, 4000)
        val next = queue.copy(shuffle = false, revision = 2)
        assertTrue(store.save(Checkpoint(1, queue, 1000, first)))
        assertTrue(store.save(Checkpoint(2, next, 1000, first, interruption = true)))
        assertTrue(store.save(Checkpoint(3, next, 4000, first.advance(3000), naturalEnd = true)))
        assertTrue(store.save(Checkpoint(4, next, 4000, first.advance(3000))))
        assertTrue(store.save(Checkpoint(5, next, 1000, first.copy(id = PlayId("a"), startedAtMs = 20))))
        db.close()
        db = open()
        val plays = RoomPlaybackStore(db).challengePlays.first()
        assertEquals(listOf("z", "a"), plays.map { it.event.id.value })
        assertTrue(plays.first().run { finished && interrupted && shuffled })
        assertFalse(plays.last().run { finished || interrupted || shuffled })
    }

    @Test
    fun reopenRestoresRepeatedTracksBothOrdersCursorAndListeningTotals() = runBlocking {
        val track = seed()
        val player = RoomPlaybackStore(db)
        val entries = listOf(QueueEntry(EntryId("1"), track), QueueEntry(EntryId("2"), track))
        val queue = QueueState(
            entries, order = entries.map { it.id }.reversed(), shuffle = true, repeat = true, repeatOne = true, revision = 1,
        )
        val start = ListeningEvent(PlayId("a"), track, startedAtMs = 10, durationMs = 40_000)
        assertEquals(Checkpoint(), player.restore())
        assertTrue(player.save(Checkpoint(1, queue, 0, start)))
        assertTrue(player.save(Checkpoint(2, queue, 38_000, start.advance(19_999))))
        assertEquals(TrackStats(track, 10, 1, 0, 19_999), player.statistics.first().single())
        val saved = Checkpoint(3, queue, 100, start.advance(20_000))
        assertTrue(player.save(saved))
        assertFalse(player.save(saved))
        assertFalse(player.save(saved.copy(sequence = 4, event = start)))
        db.close()
        db = open()
        val resumed = RoomPlaybackStore(db)
        assertEquals(saved, resumed.restore())
        assertEquals(TrackStats(track, 10, 1, 1, 20_000), resumed.statistics.first().single())

        val next = ListeningEvent(PlayId("b"), track, startedAtMs = 20, listenedMs = 1_000)
        assertTrue(resumed.save(Checkpoint(4, queue.copy(current = entries.first().id), 1_000, next)))
        val cleared = Checkpoint(5, QueueState(revision = 2))
        assertTrue(resumed.save(cleared))
        assertFalse(resumed.save(saved))
        assertEquals(cleared, resumed.restore())
        assertEquals(TrackStats(track, 20, 2, 1, 21_000), resumed.statistics.first().single())
    }

    @Test
    fun newerSequenceCannotRollBackRevisionOrChangeStructureAtTheSameRevision() = runBlocking {
        val store = RoomPlaybackStore(db)
        val track = seed()
        val entries = listOf(QueueEntry(EntryId("1"), track), QueueEntry(EntryId("2"), track))
        val queue = QueueState(entries, revision = 2)
        val saved = Checkpoint(1, queue)
        assertTrue(store.save(saved))
        assertFalse(store.save(Checkpoint(2, queue.copy(revision = 1))))
        assertFalse(store.save(Checkpoint(2, queue.copy(order = queue.order.reversed()))))
        assertFalse(store.save(Checkpoint(2, queue.copy(entries = entries.reversed()))))
        assertFalse(store.save(Checkpoint(2, QueueState(revision = 2))))
        assertFalse(store.save(Checkpoint(2, queue.copy(current = EntryId("missing")))))
        assertEquals(saved, store.restore())
        val next = Checkpoint(2, queue.copy(entries = entries.toList(), current = entries.last().id), 15)
        assertTrue(store.save(next))
        assertTrue(store.save(next.copy(sequence = 3, positionMs = 20)))
        assertEquals(next.copy(sequence = 3, positionMs = 20), store.restore())
    }

    @Test
    fun interruptedTransactionPreservesPreviousQueueAndHistory() = runBlocking {
        val player = RoomPlaybackStore(db)
        val track = seed()
        val queue = QueueState(listOf(QueueEntry(EntryId("1"), track)), revision = 1)
        val original = Checkpoint(1, queue, 2_000, ListeningEvent(PlayId("p"), track, 5, 2_000))
        assertTrue(player.save(original))
        try {
            db.withTransaction {
                val next = QueueState(listOf(QueueEntry(EntryId("2"), track)), revision = 2)
                val event = ListeningEvent(PlayId("q"), track, 9, 45_000)
                assertTrue(player.save(Checkpoint(2, next, 45_000, event)))
                throw CancellationException("Interrupted before commit")
            }
        } catch (_: CancellationException) {
            // The outer transaction must roll back every write, including the new play.
        }
        assertEquals(original, player.restore())
        assertEquals(TrackStats(track, 5, 1, 0, 2_000), player.statistics.first().single())
    }

    @Test
    fun concurrentWritersCannotOverwriteANewerCheckpoint() = runBlocking {
        val track = seed()
        val queue = QueueState(listOf(QueueEntry(EntryId("current"), track)), revision = 1)
        val snapshots = (1L..30L).map { Checkpoint(it, queue, it * 100) }
        snapshots.reversed().map { async { RoomPlaybackStore(db).save(it) } }.awaitAll()
        assertEquals(snapshots.last(), RoomPlaybackStore(db).restore())
    }

    @Test
    fun playlistsFavoritesSettingsAndMetadataSurviveLastSourceLoss() = runBlocking {
        val first = seed("Zulu")
        val second = seed("Alpha")
        val library = RoomCollections(db)
        val preferences = RoomPreferences(db.library())
        assertEquals(UserSettings(), preferences.settings.first())
        val settings = UserSettings(
            true, 0xFF1199EE.toInt(), TransitionSettings(false, true, 11),
            visualizationEnabled = false,
        )
        preferences.saveSettings(settings)
        assertFalse(library.createPlaylist("Улюблені"))
        assertTrue(library.createPlaylist("  Київ   "))
        assertFalse(library.createPlaylist("КИЇВ"))
        val list = library.playlists.first().single()
        assertEquals("Київ", list.name)
        assertEquals(emptyList<TrackId>(), list.tracks)
        assertTrue(library.addToPlaylist(list.id, second))
        assertTrue(library.addToPlaylist(list.id, first))
        assertFalse(library.addToPlaylist(list.id, first))
        assertFalse(library.addToPlaylist(PlaylistId(404), first))
        val order = listOf(second, first)
        assertTrue(library.createPlaylist("Copy", order))
        val copy = library.playlists.first().single { it.name == "Copy" }
        assertEquals(order, copy.tracks)
        assertTrue(library.replaceTracks(copy.id, order, order.reversed()))
        assertFalse(library.replaceTracks(copy.id, order, emptyList()))
        assertTrue(library.replaceTracks(copy.id, order.reversed(), emptyList()))
        assertTrue(library.replaceTracks(copy.id, emptyList(), order.reversed()))
        assertEquals(order.reversed(), library.playlists.first().single { it.id == copy.id }.tracks)
        assertTrue(library.deletePlaylist(copy.id))
        library.toggleFavorite(second)
        library.toggleFavorite(first)
        library.toggleFavorite(first)

        val dao = db.catalog()
        val catalog = RoomCatalog(dao, AndroidAudioFiles(context.contentResolver)) { _, _ -> byteArrayOf(1) }
        val media = ScanRootRow("media", "Phone")
        val folder = ScanRootRow("tree", "Folder", treeUri = "content://test/tree/music")
        dao.putRoot(media)
        dao.putRoot(folder)
        dao.putSources(
            listOf(
                SourceRow(media.rootId, "content://test/audio/5", second.value),
                SourceRow(folder.rootId, "content://test/tree/music/document/5", second.value),
            ),
        )
        assertEquals(listOf(second, first), catalog.tracks.first().map { it.id })
        dao.putRoot(media.copy(available = false))
        assertTrue(checkNotNull(catalog.track(second)).available)
        dao.removeRoot(folder.rootId)
        assertFalse(checkNotNull(catalog.track(second)).available)
        assertNull(catalog.localUri(second))
        db.close()
        db = open()
        val restored = RoomCollections(db)
        assertEquals(listOf(second), restored.favorites.first())
        assertEquals(list.copy(tracks = listOf(second, first)), restored.playlists.first().single())
        assertEquals(settings, RoomPreferences(db.library()).settings.first())
        assertEquals("Alpha", db.catalog().track(second.value)?.row?.title)
    }
}
