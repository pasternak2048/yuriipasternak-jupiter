package com.yp.jupiter.data

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yp.jupiter.core.Checkpoint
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
        .addMigrations(migration1To2, migration2To3, migration3To4).build()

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
            old.version = 1
        }
        db = open()
        val track = requireNotNull(db.catalog().track(42)).track()
        val queue = RoomPlaybackStore(db).restore().queue
        assertTrue(queue.repeat)
        assertFalse(queue.repeatOne)
        assertEquals("Title", track.title)
        assertEquals("03 Intro.mp3", track.fileName)
        assertEquals("Music/Set", track.folder)
        assertEquals(UserSettings(true, -1, TransitionSettings(false, true, 9)), RoomPreferences(db.library()).settings.first())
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
