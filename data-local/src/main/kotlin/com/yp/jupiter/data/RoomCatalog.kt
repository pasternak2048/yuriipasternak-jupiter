package com.yp.jupiter.data

import android.util.LruCache
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.yp.jupiter.core.MissingArtwork
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.SourceResolver
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TagEdit
import com.yp.jupiter.core.TagResult
import com.yp.jupiter.core.TrackId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

@Entity(tableName = "tracks", indices = [Index("titleKey", "trackId")])
internal data class TrackRow(
    @PrimaryKey(autoGenerate = true) val trackId: Long = 0,
    val title: String,
    val titleKey: String = title.lowercase(),
    val artist: String = "",
    val album: String = "",
    val genre: String = "",
    val folder: String = "",
    val durationMs: Long = 0,
    val addedAtMs: Long,
    val artworkRevision: Long = 0,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
    val albumArtist: String = "",
    val mimeType: String = "",
    @androidx.room.ColumnInfo(defaultValue = "''") val fileName: String = "",
    // -1 only on pre-v5 rows awaiting their first year lookup. Zero means untagged.
    @androidx.room.ColumnInfo(defaultValue = "-1") val year: Int = 0,
    // Null until the next manual scan of a pre-v6 track.
    val titleMissing: Boolean? = false,
)

/** Null treeUri denotes a MediaStore volume. Each root has an independent checkpoint. */
@Entity(tableName = "scan_roots")
internal data class ScanRootRow(
    @PrimaryKey val rootId: String,
    val label: String,
    val treeUri: String? = null,
    val available: Boolean = true,
    val providerVersion: String? = null,
    val generation: Long? = null,
)

/** A single track may be visible through both MediaStore and one or more granted trees. */
@Entity(
    tableName = "sources",
    primaryKeys = ["rootId", "uri"],
    foreignKeys = [
        ForeignKey(ScanRootRow::class, ["rootId"], ["rootId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TrackRow::class, ["trackId"], ["trackId"]),
    ],
    indices = [Index("trackId", "available")],
)
internal data class SourceRow(
    val rootId: String,
    val uri: String,
    // A failed first read reserves a retry without inventing a catalog track.
    val trackId: Long?,
    val locator: String = uri,
    val available: Boolean = true,
    val sizeBytes: Long = 0,
    val modifiedAtMs: Long = 0,
    val generation: Long? = null,
    val identityEvidence: String = "",
    val needsRetry: Boolean = false,
)

internal data class CatalogRow(@Embedded val row: TrackRow, val available: Boolean) {
    fun track() = with(row) {
        Track(
            id = TrackId(trackId), title = title, artist = artist, album = album, genre = genre,
            folder = folder, durationMs = durationMs, addedAtMs = addedAtMs,
            artworkRevision = artworkRevision, trackNumber = trackNumber, discNumber = discNumber,
            albumArtist = albumArtist, mimeType = mimeType, available = available, fileName = fileName,
            year = year.coerceAtLeast(0),
            titleMissing = titleMissing == true,
            tagsPending = titleMissing == null,
        )
    }
}

private const val CATALOG_QUERY = """
    SELECT t.*, EXISTS (
        SELECT 1 FROM sources s JOIN scan_roots r ON s.rootId = r.rootId
        WHERE s.trackId = t.trackId AND s.available AND r.available
    ) AS available FROM tracks t
"""

internal data class TrackSample(val trackId: Long, val identityEvidence: String)

@Dao
internal interface CatalogDao {
    @Query("""
        SELECT DISTINCT s.trackId, s.identityEvidence
        FROM sources s JOIN scan_roots r ON s.rootId = r.rootId
        WHERE s.trackId IS NOT NULL AND s.available AND r.available AND trim(s.identityEvidence) != ''
        ORDER BY s.trackId
    """)
    fun samples(): Flow<List<TrackSample>>

    @Query(CATALOG_QUERY + " ORDER BY t.titleKey, t.trackId")
    fun tracks(): Flow<List<CatalogRow>>

    @Query(CATALOG_QUERY + " WHERE t.trackId = :id")
    suspend fun track(id: Long): CatalogRow?

    @Query("""
        SELECT s.* FROM sources s JOIN scan_roots r ON s.rootId = r.rootId
        WHERE s.trackId = :id AND s.available AND r.available
        ORDER BY r.treeUri IS NOT NULL, s.rootId, s.uri
    """)
    suspend fun candidates(id: Long): List<SourceRow>

    @Query("SELECT * FROM tracks")
    suspend fun allTracks(): List<TrackRow>

    @Query("SELECT * FROM sources")
    suspend fun allSources(): List<SourceRow>

    @Query("SELECT * FROM scan_roots ORDER BY rootId")
    suspend fun roots(): List<ScanRootRow>

    @Query("SELECT * FROM scan_roots WHERE treeUri IS NOT NULL ORDER BY label, rootId")
    fun folders(): Flow<List<ScanRootRow>>

    @Insert
    suspend fun insertTrack(track: TrackRow): Long

    @Upsert
    suspend fun putRoot(root: ScanRootRow)

    @Upsert
    suspend fun putTracks(tracks: List<TrackRow>)

    @Upsert
    suspend fun putSources(sources: List<SourceRow>)

    @Query("DELETE FROM scan_roots WHERE rootId = :rootId")
    suspend fun removeRoot(rootId: String)
}

internal class RoomCatalog(
    private val dao: CatalogDao,
    private val audio: AudioFiles,
    private val lyricsStore: LocalLyrics? = null,
    private val editor: TagEditor? = null,
    private val fallback: MissingArtwork,
) : Catalog, SourceResolver {
    private data class CoverKey(val id: TrackId, val revision: Long, val edge: Int)
    private val covers = object : LruCache<CoverKey, ByteArray>(8 * 1024 * 1024) {
        override fun sizeOf(key: CoverKey, value: ByteArray): Int = value.size.coerceAtLeast(256)
    }
    private val coverReads = Semaphore(2)

    override val duplicateCandidates: Flow<List<List<TrackId>>> = dao.samples()
        .map { rows ->
            rows.groupBy({ it.identityEvidence }, { TrackId(it.trackId) }).values.filter { it.size > 1 }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    override val tracks: Flow<List<Track>> = dao.tracks()
        .map { rows -> rows.map(CatalogRow::track) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    override suspend fun editTags(edit: TagEdit) = editor?.edit(edit) ?: TagResult.Failed
    override suspend fun restoreOriginal(id: TrackId) = editor?.restore(id) ?: TagResult.Failed
    override suspend fun hasOriginal(id: TrackId) = editor?.hasOriginal(id) == true

    override suspend fun track(id: TrackId): Track? = dao.track(id.value)?.track()

    override suspend fun lyrics(id: TrackId) = withContext(Dispatchers.IO) {
        val name = track(id)?.fileName.orEmpty()
        lyricsStore?.load(id, name, dao.candidates(id.value).filter {
            it.identityEvidence.isNotEmpty() && audio.evidence(it.uri) == it.identityEvidence
        }.map { it.uri }) ?: com.yp.jupiter.core.Lyrics(emptyList())
    }

    override suspend fun setLyricsDelay(id: TrackId, delayMs: Int) = withContext(Dispatchers.IO) {
        lyricsStore?.saveDelay(id, delayMs) == true
    }

    override suspend fun setLyricsFile(id: TrackId, uri: String?) = withContext(Dispatchers.IO) {
        lyricsStore?.save(id, uri) == true
    }

    override suspend fun audioQuality(id: TrackId) = withContext(Dispatchers.IO) {
        localUri(id)?.let { audio.quality(it) }
    }

    override suspend fun localUri(id: TrackId): String? = withContext(Dispatchers.IO) {
        dao.candidates(id.value).firstOrNull { source ->
            source.identityEvidence.isNotEmpty() && audio.evidence(source.uri) == source.identityEvidence
        }?.uri
    }

    override suspend fun artwork(id: TrackId, maxPixels: Int): ByteArray? = withContext(Dispatchers.IO) {
        if (maxPixels <= 0) return@withContext null
        val track = dao.track(id.value) ?: return@withContext null
        val key = CoverKey(id, track.row.artworkRevision, maxPixels.coerceAtMost(1_024))
        coverReads.withPermit {
            val bytes = covers[key] ?: run {
                val uri = if (track.available) localUri(id) else null
                if (uri == null) return@withPermit fallback.render(track.track(), key.edge)
                val cover = audio.cover(uri, key.edge) ?: ByteArray(0)
                covers.put(key, cover)
                cover
            }
            if (bytes.isEmpty()) fallback.render(track.track(), key.edge) else bytes.copyOf()
        }
    }
}
