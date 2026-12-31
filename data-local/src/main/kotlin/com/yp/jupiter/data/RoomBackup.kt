package com.yp.jupiter.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.withTransaction
import com.yp.jupiter.core.BackupExtras
import com.yp.jupiter.core.BackupPreview
import com.yp.jupiter.core.LibraryBackup
import com.yp.jupiter.core.UserSettings
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Dao
internal interface BackupDao {
    // Unavailable tracks can still be referenced by a playlist or historical play.
    @Query("""
        SELECT t.trackId, t.folder, t.fileName, t.title, t.artist, t.album, t.durationMs,
        COALESCE((SELECT identityEvidence FROM sources s
            WHERE s.trackId = t.trackId AND s.identityEvidence != ''
            ORDER BY s.available DESC, s.rootId, s.uri LIMIT 1), '') AS sample
        FROM tracks t
    """)
    suspend fun references(): List<TrackReference>

    @Query("SELECT * FROM favorites ORDER BY addedAtMs DESC, trackId DESC")
    suspend fun favorites(): List<FavoriteRow>

    @Query("SELECT * FROM playlists ORDER BY playlistId")
    suspend fun playlists(): List<PlaylistRow>

    @Query("SELECT * FROM playlist_items ORDER BY playlistId, ordinal")
    suspend fun items(): List<PlaylistItemRow>

    @Query("SELECT * FROM play_events")
    suspend fun events(): List<PlayRow>

    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun settings(): SettingsRow?

    @Query("DELETE FROM playlists")
    suspend fun clearPlaylists()

    @Query("DELETE FROM favorites")
    suspend fun clearFavorites()

    @Query("DELETE FROM play_events")
    suspend fun clearEvents()

    @Insert suspend fun addFavorites(rows: List<FavoriteRow>)
    @Insert suspend fun addEvents(rows: List<PlayRow>)
}

internal data class TrackReference(
    val trackId: Long, val folder: String, val fileName: String, val title: String,
    val artist: String, val album: String, val durationMs: Long, val sample: String,
)

internal data class SavedPlaylist(val row: PlaylistRow, val tracks: List<Long>)

internal class BackupData(
    val tracks: List<TrackReference>,
    val favorites: List<FavoriteRow>,
    val lists: List<SavedPlaylist>,
    val events: List<PlayRow>,
    val settings: UserSettings,
    val extras: BackupExtras,
) {
    fun referencedIds() = buildSet {
        favorites.forEach { add(it.trackId) }
        lists.forEach { addAll(it.tracks) }
        events.forEach { add(it.trackId) }
    }

    // A local ID has no meaning on another device. Disambiguate copies by exact path.
    fun matches(local: List<TrackReference>): Map<Long, Long> {
        val samples = local.filter { it.sample.isNotBlank() }.groupBy { it.sample }
        val paths = local.filter { it.fileName.isNotBlank() }.groupBy { it.folder to it.fileName }
        val mapped = mutableMapOf<Long, Long>()
        val used = mutableSetOf<Long>()
        val ambiguous = mutableSetOf<Long>()
        for (source in tracks) {
            val copies = samples[source.sample].orEmpty()
            val match = copies.singleOrNull() ?: paths[source.folder to source.fileName]?.singleOrNull()?.takeIf {
                if (source.sample.isNotBlank() && it.sample.isNotBlank()) source.sample == it.sample
                else it.durationMs > 0 && it.durationMs == source.durationMs && it.title == source.title &&
                    it.album == source.album && it.artist == source.artist
            } ?: continue
            if (!used.add(match.trackId)) ambiguous.add(match.trackId)
            mapped[source.trackId] = match.trackId
        }
        return mapped.filterValues { it !in ambiguous }
    }
}

private class Plan(val data: BackupData, val ids: Map<Long, Long>) : BackupPreview {
    override val matched = ids.size
    override val missing = data.tracks.size - matched
    override val playlists = data.lists.size
    override val favorites = data.favorites.size
    override val extras = data.extras
}

internal class RoomBackup(private val db: JupiterDatabase) : LibraryBackup {
    private val dao = db.backup()

    override suspend fun export(output: OutputStream, extras: BackupExtras) = withContext(Dispatchers.IO) {
        val snapshot = db.withTransaction {
            val items = dao.items().groupBy({ it.playlistId }, { it.trackId })
            BackupData(
                dao.references(), dao.favorites(),
                dao.playlists().map { SavedPlaylist(it, items[it.playlistId].orEmpty()) },
                dao.events(), dao.settings()?.settings() ?: UserSettings(), extras,
            )
        }
        writeBackup(output, snapshot)
    }

    override suspend fun preview(input: InputStream): BackupPreview = withContext(Dispatchers.IO) {
        val data = readBackup(input)
        Plan(data, data.matches(dao.references()))
    }

    override suspend fun restore(preview: BackupPreview) {
        require(preview is Plan && (preview.matched > 0 || preview.missing == 0))
        val data = preview.data
        val ids = preview.ids
        db.withTransaction {
            check(data.matches(dao.references()) == ids)
            val library = db.library()
            dao.clearPlaylists()
            dao.clearFavorites()
            dao.addFavorites(data.favorites.mapNotNull { row -> ids[row.trackId]?.let { row.copy(trackId = it) } })
            for (list in data.lists) {
                val id = library.insertPlaylist(list.row)
                check(id > 0)
                library.insertMembers(list.tracks.mapNotNull { ids[it] }.mapIndexed { i, track ->
                    PlaylistItemRow(id, track, i)
                })
            }

            // The session has a foreign key to history. Preserve the queue and position,
            // reattaching only a corresponding play for the same occurrence.
            val playback = db.playback()
            val session = playback.session()
            val current = session?.playId?.let { playback.play(it) }
            if (session?.playId != null) playback.putSession(session.copy(playId = null))
            dao.clearEvents()
            dao.addEvents(data.events.mapNotNull { event ->
                ids[event.trackId]?.let { event.copy(trackId = it) }
            })
            if (current != null) {
                val restored = playback.play(current.playId)
                if (restored != null) {
                    check(restored.trackId == current.trackId && restored.entryId == current.entryId &&
                        restored.startedAtMs == current.startedAtMs)
                    playback.putSession(session)
                }
            }
            RoomPreferences(library).saveSettings(data.settings)
        }
    }
}
