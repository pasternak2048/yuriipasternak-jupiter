package com.yp.jupiter.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.withTransaction
import com.yp.jupiter.core.Collections
import com.yp.jupiter.core.Playlist
import com.yp.jupiter.core.PlaylistId
import com.yp.jupiter.core.Preferences
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.core.TransitionSettings
import com.yp.jupiter.core.UserSettings
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

@Entity(
    tableName = "favorites",
    foreignKeys = [ForeignKey(TrackRow::class, ["trackId"], ["trackId"])],
)
internal data class FavoriteRow(@PrimaryKey val trackId: Long, val addedAtMs: Long)

@Entity(tableName = "playlists", indices = [Index("nameKey", unique = true)])
internal data class PlaylistRow(
    @PrimaryKey(autoGenerate = true) val playlistId: Long = 0,
    val name: String,
    val nameKey: String,
    val createdAtMs: Long,
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(PlaylistRow::class, ["playlistId"], ["playlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TrackRow::class, ["trackId"], ["trackId"]),
    ],
    indices = [Index("trackId"), Index("playlistId", "ordinal", unique = true)],
)
internal data class PlaylistItemRow(val playlistId: Long, val trackId: Long, val ordinal: Int)

internal data class PlaylistMember(val playlistId: Long, val name: String, val trackId: Long?)

@Entity(tableName = "settings")
internal data class SettingsRow(
    @PrimaryKey val id: Int = 1,
    val lightTheme: Boolean,
    val accent: Int,
    val gapless: Boolean,
    val crossfade: Boolean,
    val seconds: Int,
    @ColumnInfo(defaultValue = "1") val visualizationEnabled: Boolean,
    @ColumnInfo(defaultValue = "'Aurora'") val visualizationType: String,
) {
    fun settings() = UserSettings(
        lightTheme, accent, TransitionSettings(gapless, crossfade, seconds),
        visualizationEnabled,
    )
}

@Dao
internal interface LibraryDao {
    @Query("SELECT trackId FROM favorites ORDER BY addedAtMs DESC, trackId DESC")
    fun favorites(): Flow<List<Long>>

    @Query("DELETE FROM favorites WHERE trackId = :id")
    suspend fun removeFavorite(id: Long): Int

    @Query("INSERT INTO favorites SELECT trackId, :now FROM tracks WHERE trackId = :id")
    suspend fun addFavorite(id: Long, now: Long)

    @Query("""
        SELECT p.playlistId, p.name, i.trackId FROM playlists p
        LEFT JOIN playlist_items i ON p.playlistId = i.playlistId
        ORDER BY p.playlistId, i.ordinal
    """)
    fun playlists(): Flow<List<PlaylistMember>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylist(row: PlaylistRow): Long

    @Query("SELECT EXISTS(SELECT 1 FROM playlists WHERE playlistId = :id)")
    suspend fun exists(id: Long): Boolean

    @Query("SELECT trackId FROM playlist_items WHERE playlistId = :id ORDER BY ordinal")
    suspend fun members(id: Long): List<Long>

    @Query("DELETE FROM playlist_items WHERE playlistId = :id")
    suspend fun clearMembers(id: Long)

    @Insert
    suspend fun insertMembers(rows: List<PlaylistItemRow>)

    @Query("DELETE FROM playlists WHERE playlistId = :id")
    suspend fun deletePlaylist(id: Long): Int

    @Query("UPDATE OR IGNORE playlists SET name = :name, nameKey = :key WHERE playlistId = :id")
    suspend fun renamePlaylist(id: Long, name: String, key: String): Int

    @Query("""
        INSERT OR IGNORE INTO playlist_items(playlistId, trackId, ordinal)
        SELECT p.playlistId, t.trackId, (
            SELECT IFNULL(MAX(ordinal), -1) + 1 FROM playlist_items WHERE playlistId = :list
        )
        FROM playlists p, tracks t WHERE p.playlistId = :list AND t.trackId = :track
    """)
    suspend fun addMember(list: Long, track: Long): Long

    @Query("SELECT * FROM settings WHERE id = 1")
    fun settings(): Flow<SettingsRow?>

    @Upsert
    suspend fun saveSettings(row: SettingsRow)
}

internal fun playlistNameKey(name: String): String? =
    Normalizer.normalize(name.trim(), Normalizer.Form.NFC).lowercase().takeUnless {
        it.isBlank() || it == "улюблені" || it == "favorites"
    }

internal class RoomCollections(
    private val database: JupiterDatabase,
    private val challenges: LocalChallenges? = null,
) : Collections {
    private val dao = database.library()

    override val favorites: Flow<List<TrackId>> = dao.favorites()
        .map { ids -> ids.map(::TrackId) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    // Favorites has a dedicated flow and no writable playlist ID. Preserve empty user playlists.
    override val playlists: Flow<List<Playlist>> = dao.playlists()
        .map { rows ->
            rows.groupBy { it.playlistId }.map { (id, members) ->
                Playlist(
                    PlaylistId(id),
                    members.first().name,
                    members.mapNotNull { it.trackId?.let(::TrackId) },
                )
            }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    override suspend fun toggleFavorite(id: TrackId) {
        val at = System.currentTimeMillis()
        val added = database.withTransaction {
            val add = dao.removeFavorite(id.value) == 0
            if (add) dao.addFavorite(id.value, at)
            add
        }
        if (added) challenges?.liked(id.value, at)
    }

    override suspend fun deletePlaylist(playlist: PlaylistId): Boolean =
        dao.deletePlaylist(playlist.value) == 1

    override suspend fun renamePlaylist(playlist: PlaylistId, name: String): Boolean {
        val key = playlistNameKey(name) ?: return false
        return dao.renamePlaylist(playlist.value, name.trim(), key) == 1
    }

    override suspend fun createPlaylist(name: String, tracks: List<TrackId>): Boolean {
        val key = playlistNameKey(name) ?: return false
        val playlist = PlaylistRow(name = name.trim(), nameKey = key, createdAtMs = System.currentTimeMillis())
        return database.withTransaction {
            val id = dao.insertPlaylist(playlist)
            if (id == -1L) return@withTransaction false
            dao.insertMembers(tracks.distinct().mapIndexed { i, track -> PlaylistItemRow(id, track.value, i) })
            true
        }.also { if (it) challenges?.created() }
    }

    override suspend fun replaceTracks(id: PlaylistId, expected: List<TrackId>, tracks: List<TrackId>) =
        database.withTransaction {
            if (!dao.exists(id.value) || dao.members(id.value) != expected.map { it.value }) return@withTransaction false
            dao.clearMembers(id.value)
            dao.insertMembers(tracks.mapIndexed { i, track -> PlaylistItemRow(id.value, track.value, i) })
            true
        }

    override suspend fun addToPlaylist(playlist: PlaylistId, track: TrackId): Boolean =
        dao.addMember(playlist.value, track.value) != -1L
}

internal class RoomPreferences(private val dao: LibraryDao) : Preferences {
    override val settings: Flow<UserSettings> = dao.settings()
        .map { it?.settings() ?: UserSettings() }
        .distinctUntilChanged()

    override suspend fun saveSettings(settings: UserSettings) {
        val transitions = settings.transitions
        dao.saveSettings(
            SettingsRow(
                lightTheme = settings.lightTheme,
                accent = settings.accent,
                gapless = transitions.gapless,
                crossfade = transitions.crossfade,
                seconds = transitions.seconds,
                visualizationEnabled = settings.visualizationEnabled,
                visualizationType = "Aurora", // Legacy v3 column retained for existing installs.
            ),
        )
    }
}
