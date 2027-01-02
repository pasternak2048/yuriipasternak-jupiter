package com.yp.jupiter.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.withTransaction
import com.yp.jupiter.core.ChallengePlay
import com.yp.jupiter.core.Checkpoint
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.ListeningEvent
import com.yp.jupiter.core.PlayId
import com.yp.jupiter.core.PlaybackStore
import com.yp.jupiter.core.ListeningBucket
import com.yp.jupiter.core.QueueEntry
import com.yp.jupiter.core.QueueState
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.core.TrackStats
import com.yp.jupiter.core.qualifies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

@Entity(
    tableName = "session",
    foreignKeys = [
        // A queue edit can temporarily remove the cursor's row inside the transaction.
        ForeignKey(QueueRow::class, ["entryId"], ["currentEntryId"], deferred = true),
        ForeignKey(PlayRow::class, ["playId"], ["playId"]),
    ],
    indices = [Index("currentEntryId"), Index("playId")],
)
internal data class SessionRow(
    @PrimaryKey val id: Int = 1,
    val sequence: Long,
    val revision: Long,
    val currentEntryId: String?,
    val shuffle: Boolean,
    val repeat: Boolean,
    @ColumnInfo(defaultValue = "0") val repeatOne: Boolean,
    val positionMs: Long,
    val playId: String?,
)

@Entity(
    tableName = "queue_entries",
    foreignKeys = [ForeignKey(TrackRow::class, ["trackId"], ["trackId"])],
    indices = [Index("trackId"), Index("baseOrder", unique = true), Index("playOrder", unique = true)],
)
internal data class QueueRow(
    @PrimaryKey val entryId: String,
    val trackId: Long,
    val baseOrder: Int,
    val playOrder: Int,
)

@Entity(
    tableName = "play_events",
    foreignKeys = [ForeignKey(TrackRow::class, ["trackId"], ["trackId"])],
    indices = [Index("trackId", "startedAtMs"), Index("startedAtMs")],
)
internal data class PlayRow(
    @PrimaryKey val playId: String,
    // Historical occurrences outlive the editable queue.
    val entryId: String,
    val trackId: Long,
    val startedAtMs: Long,
    val listenedMs: Long,
    val durationMs: Long,
    val qualified: Boolean,
    val positionMs: Long,
    @ColumnInfo(defaultValue = "0") val finished: Boolean = false,
    @ColumnInfo(defaultValue = "0") val shuffled: Boolean = false,
    @ColumnInfo(defaultValue = "1") val interrupted: Boolean = true,
) {
    fun event() = ListeningEvent(PlayId(playId), TrackId(trackId), startedAtMs, listenedMs, durationMs, qualified)
}

internal data class StatsRow(
    val trackId: Long,
    val lastStartMs: Long,
    val starts: Long,
    val qualifiedPlays: Long,
    val listenedMs: Long,
) {
    fun stats() = TrackStats(TrackId(trackId), lastStartMs, starts, qualifiedPlays, listenedMs)
}

@Dao
internal interface PlaybackDao {
    @Query("SELECT * FROM session WHERE id = 1")
    suspend fun session(): SessionRow?

    @Upsert
    suspend fun putSession(row: SessionRow)

    @Query("UPDATE session SET sequence = :sequence, positionMs = :position WHERE id = 1")
    suspend fun advanceSession(sequence: Long, position: Long)

    @Query("SELECT * FROM queue_entries ORDER BY baseOrder")
    suspend fun entries(): List<QueueRow>

    @Query("DELETE FROM queue_entries")
    suspend fun clearEntries()

    @Insert
    suspend fun insertEntries(rows: List<QueueRow>)

    @Query("SELECT * FROM play_events WHERE playId = :id")
    suspend fun play(id: String): PlayRow?

    @Upsert
    suspend fun putPlay(row: PlayRow)

    @Query("""UPDATE play_events SET listenedMs = :listened, durationMs = :duration,
        qualified = :qualified, positionMs = :position, finished = :finished,
        interrupted = :interrupted WHERE playId = :id""")
    suspend fun advancePlay(id: String, listened: Long, duration: Long, qualified: Boolean, position: Long,
                            finished: Boolean, interrupted: Boolean)

    @Query("SELECT * FROM play_events ORDER BY startedAtMs, rowid")
    fun challengePlays(): Flow<List<PlayRow>>

    @Query("""
        SELECT trackId, MAX(startedAtMs) AS lastStartMs, COUNT(*) AS starts,
               SUM(CASE WHEN qualified THEN 1 ELSE 0 END) AS qualifiedPlays,
               SUM(listenedMs) AS listenedMs
        FROM play_events GROUP BY trackId ORDER BY lastStartMs DESC, trackId
    """)
    fun statistics(): Flow<List<StatsRow>>

    @Query("""
        SELECT trackId, MAX(startedAtMs) AS lastStartMs, COUNT(*) AS starts,
               SUM(CASE WHEN qualified THEN 1 ELSE 0 END) AS qualifiedPlays,
               SUM(listenedMs) AS listenedMs
        FROM play_events
        GROUP BY trackId, strftime('%Y-%m-%d-%H', startedAtMs / 1000, 'unixepoch', 'localtime')
    """)
    fun history(): Flow<List<StatsRow>>
}

/** Validate the permutation by consuming each occurrence exactly once, including repeated tracks. */
internal fun QueueState.rows(): List<QueueRow>? {
    if (order.size != entries.size) return null
    val positions = HashMap<EntryId, Int>(order.size)
    order.forEachIndexed { index, id -> positions[id] = index }
    if (current != null && current !in positions) return null
    return entries.mapIndexed { index, entry ->
        QueueRow(entry.id.value, entry.track.value, index, positions.remove(entry.id) ?: return null)
    }
}

internal fun ListeningEvent.row(entry: EntryId, checkpoint: Checkpoint, prior: PlayRow?): PlayRow? {
    if (listenedMs < 0L) return null
    if (prior != null) {
        if (prior.trackId != track.value || prior.entryId != entry.value) return null
        if (prior.startedAtMs != startedAtMs || prior.listenedMs > listenedMs) return null
    }
    return PlayRow(
        id.value, entry.value, track.value, startedAtMs, listenedMs, durationMs,
        qualified = qualified || prior?.qualified == true || qualifies(listenedMs, durationMs),
        positionMs = checkpoint.positionMs,
        finished = prior?.finished == true || checkpoint.naturalEnd,
        shuffled = prior?.shuffled ?: checkpoint.queue.shuffle,
        interrupted = prior?.interrupted == true || checkpoint.interruption,
    )
}

internal class RoomPlaybackStore(private val database: JupiterDatabase) : PlaybackStore {
    private val dao = database.playback()
    @Volatile private var committed: Checkpoint? = null

    override val challengePlays = dao.challengePlays().map { rows ->
        rows.map { ChallengePlay(it.event(), it.finished, it.shuffled, it.interrupted) }
    }.flowOn(Dispatchers.Default)

    override val history = dao.history().map { rows ->
        rows.map { ListeningBucket(TrackId(it.trackId), it.lastStartMs, it.starts, it.qualifiedPlays, it.listenedMs) }
    }.flowOn(Dispatchers.Default)

    override val statistics: Flow<List<TrackStats>> = dao.statistics()
        .map { rows -> rows.map(StatsRow::stats) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    override suspend fun restore(): Checkpoint = database.withTransaction {
        val saved = dao.session() ?: return@withTransaction Checkpoint()
        val rows = dao.entries()
        val queue = QueueState(
            entries = rows.map { QueueEntry(EntryId(it.entryId), TrackId(it.trackId)) },
            order = rows.sortedBy { it.playOrder }.map { EntryId(it.entryId) },
            current = saved.currentEntryId?.let(::EntryId),
            shuffle = saved.shuffle,
            repeat = saved.repeat,
            repeatOne = saved.repeat && saved.repeatOne,
            revision = saved.revision,
        )
        Checkpoint(
            sequence = saved.sequence,
            queue = queue,
            positionMs = saved.positionMs,
            event = saved.playId?.let { dao.play(it)?.event() },
        )
    }.also { committed = it }

    override suspend fun save(checkpoint: Checkpoint): Boolean = database.withTransaction {
        val saved = dao.session()
        val queue = checkpoint.queue
        if (checkpoint.sequence <= (saved?.sequence ?: 0L) || checkpoint.positionMs < 0 ||
            queue.revision < (saved?.revision ?: 0L)
        ) {
            return@withTransaction false
        }
        val prior = checkpoint.event?.let { dao.play(it.id.value) }
        val play = checkpoint.event?.let { event ->
            val current = queue.current ?: return@withTransaction false
            if (event.track != queue.currentTrack) return@withTransaction false
            event.row(current, checkpoint, prior) ?: return@withTransaction false
        }

        if (saved?.revision == queue.revision) {
            // Ticks reuse immutable core lists. Another writer invalidates this shortcut by sequence.
            val cached = committed?.takeIf { it.sequence == saved.sequence }?.queue
            if (cached != null && cached.entries === queue.entries && cached.order === queue.order) {
                if (queue.current != cached.current && queue.current != null && queue.currentTrack == null) {
                    return@withTransaction false
                }
            } else if (queue.rows() != dao.entries()) {
                return@withTransaction false
            }
        } else {
            val rows = queue.rows() ?: return@withTransaction false
            dao.clearEntries()
            dao.insertEntries(rows)
        }
        // The transaction validated the immutable event and queue above. Avoid
        // upsert conflicts and rewriting indexed keys for position checkpoints.
        if (play != null && play != prior) {
            if (prior == null) dao.putPlay(play)
            else dao.advancePlay(play.playId, play.listenedMs, play.durationMs, play.qualified,
                play.positionMs, play.finished, play.interrupted)
        }
        val session = SessionRow(
            sequence = checkpoint.sequence, revision = queue.revision,
            currentEntryId = queue.current?.value, shuffle = queue.shuffle, repeat = queue.repeat,
            repeatOne = queue.repeatOne,
            positionMs = checkpoint.positionMs, playId = play?.playId,
        )
        if (saved?.copy(sequence = session.sequence, positionMs = session.positionMs) == session) {
            dao.advanceSession(session.sequence, session.positionMs)
        } else dao.putSession(session)
        true
    }.also { if (it) committed = checkpoint }
}
