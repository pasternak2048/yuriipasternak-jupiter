package com.yp.jupiter.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

@JvmInline value class EntryId(val value: String)
@JvmInline value class PlayId(val value: String)

data class QueueEntry(val id: EntryId, val track: TrackId)

/** Persisted order is independent of the engine's short physical timeline. */
data class QueueState(
    val entries: List<QueueEntry> = emptyList(),
    val order: List<EntryId> = entries.map { it.id },
    val current: EntryId? = order.firstOrNull(),
    val shuffle: Boolean = false,
    val repeat: Boolean = false,
    val revision: Long = 0,
    /** Repeat is enabled for both All and One. Only automatic transitions honor One. */
    val repeatOne: Boolean = false,
) {
    val currentTrack: TrackId? get() = entries.firstOrNull { it.id == current }?.track
}

data class ListeningEvent(
    val id: PlayId,
    val track: TrackId,
    val startedAtMs: Long,
    val listenedMs: Long = 0,
    val durationMs: Long = 0,
    val qualified: Boolean = qualifies(listenedMs, durationMs),
) {
    fun advance(elapsedMs: Long, duration: Long = durationMs): ListeningEvent {
        require(elapsedMs >= 0)
        val total = listenedMs + elapsedMs
        return copy(listenedMs = total, durationMs = duration, qualified = qualified || qualifies(total, duration))
    }
}

/** One occurrence, with evidence that cannot be inferred from hourly listening totals. */
data class ChallengePlay(
    val event: ListeningEvent,
    val finished: Boolean = false,
    val shuffled: Boolean = false,
    val interrupted: Boolean = false,
)

data class TrackStats(
    val track: TrackId,
    val lastStartMs: Long,
    val starts: Long,
    val qualifiedPlays: Long,
    val listenedMs: Long,
)

data class Checkpoint(
    val sequence: Long = 0,
    val queue: QueueState = QueueState(),
    val positionMs: Long = 0,
    val event: ListeningEvent? = null,
    /** One-way evidence for this write. Once recorded it belongs to the occurrence. */
    val naturalEnd: Boolean = false,
    val interruption: Boolean = false,
)

/** One track in a local calendar hour, attributed to the start of each listen. */
data class ListeningBucket(
    val track: TrackId,
    val startedAtMs: Long,
    val starts: Long,
    val qualifiedPlays: Long,
    val listenedMs: Long,
)

interface PlaybackStore {
    val challengePlays: Flow<List<ChallengePlay>> get() = kotlinx.coroutines.flow.flowOf(emptyList())
    val history: Flow<List<ListeningBucket>>
    val statistics: Flow<List<TrackStats>>
    suspend fun restore(): Checkpoint
    /** Commit queue, cursor and listening event atomically. Reject stale sequence numbers. */
    suspend fun save(checkpoint: Checkpoint): Boolean
}

enum class PlaybackFailure { UNAVAILABLE, UNSUPPORTED, STORAGE, FOCUS, CONFLICT, ENGINE }

data class PlaybackState(
    val queue: QueueState = QueueState(),
    val track: Track? = null,
    val positionMs: Long = 0,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val failure: PlaybackFailure? = null,
    /** Intent also stays true while waiting for the decoder. Only playing advances listening time. */
    val playWhenReady: Boolean = false,
    val remote: Boolean = false,
    /** Session only. Elapsed realtime deadline, zero for end of track, null when off. */
    val sleepDeadlineMs: Long? = null,
) {
    companion object {
        fun restored(saved: Checkpoint, track: Track?) = PlaybackState(
            queue = saved.queue,
            track = track,
            positionMs = saved.positionMs.coerceIn(0L, track?.durationMs?.takeIf { it > 0 } ?: Long.MAX_VALUE),
        )
    }
}

sealed interface PlaybackCommand {
    /** An in-process snapshot of the displayed order. Never send this list via Binder. */
    data class Start(val tracks: List<TrackId>, val index: Int = 0, val shuffled: Boolean = false) : PlaybackCommand
    data object Toggle : PlaybackCommand
    /** Null cancels, zero finishes the current track, 1–1440 schedules a timed pause. */
    data class SetSleepTimer(val minutes: Int?) : PlaybackCommand
    data object Next : PlaybackCommand
    data object Previous : PlaybackCommand
    data class Seek(val entry: EntryId, val positionMs: Long) : PlaybackCommand
    data class Select(val entry: EntryId) : PlaybackCommand
    data class Enqueue(val track: TrackId, val next: Boolean) : PlaybackCommand
    data class AppendAll(val tracks: List<TrackId>) : PlaybackCommand
    data class Move(val entry: EntryId, val toIndex: Int, val revision: Long) : PlaybackCommand
    data class Remove(val entry: EntryId, val revision: Long) : PlaybackCommand
    /** Undo one removal at the resulting revision. Shuffle has a separate canonical index. */
    data class RestoreRemoved(
        val entry: QueueEntry,
        val index: Int,
        val revision: Long,
        val baseIndex: Int = index,
    ) : PlaybackCommand
    data object Clear : PlaybackCommand
    data object ShuffleQueue : PlaybackCommand
    data object ToggleShuffle : PlaybackCommand
    data object ToggleRepeat : PlaybackCommand
}

data class BluetoothSync(val deviceKey: String, val name: String, val offsetMs: Int)

enum class ReplayGainMode { OFF, TRACK, ALBUM }

data class SoundSettings(
    val replayGain: ReplayGainMode = ReplayGainMode.OFF,
    val preventClipping: Boolean = true,
    val equalizer: Boolean = false,
    val bands: List<Int> = listOf(0, 0, 0, 0, 0),
)

interface Playback {
    /** Serialize history replacement with checkpoints while paused. */
    suspend fun replaceHistory(replace: suspend () -> Unit)
    val sound: StateFlow<SoundSettings>
    fun setSound(settings: SoundSettings)
    val bluetoothSync: Flow<BluetoothSync?> get() = kotlinx.coroutines.flow.flowOf(null)
    fun previewBluetoothOffset(deviceKey: String, offsetMs: Int?) = Unit
    fun setBluetoothOffset(deviceKey: String, offsetMs: Int) = Unit
    /** Eight normalized frequency bands from bass to treble, independent of queue updates. */
    val spectrum: Flow<List<Float>> get() = kotlinx.coroutines.flow.emptyFlow()
    val state: StateFlow<PlaybackState>
    /** The widget host requests second-by-second progress only for layouts displaying it. */
    fun setWidgetProgressNeeded(needed: Boolean) = Unit
    fun connect()
    fun disconnect()
    fun send(command: PlaybackCommand)
}
