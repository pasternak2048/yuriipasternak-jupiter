package com.yp.jupiter.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

@JvmInline value class TrackId(val value: Long)
@JvmInline value class PlaylistId(val value: Long)
@JvmInline value class ScanRootId(val value: String)

data class Track(
    val id: TrackId,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val folder: String,
    val durationMs: Long,
    val addedAtMs: Long,
    val artworkRevision: Long,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
    val albumArtist: String = "",
    val mimeType: String = "",
    val available: Boolean = true,
    val fileName: String = "",
    val year: Int = 0,
    val titleMissing: Boolean = false,
    val tagsPending: Boolean = false,
)

fun interface MissingArtwork {
    fun render(track: Track, maxPixels: Int): ByteArray
}

/** Source audio stream. Bitrate in bits per second, sample rate in Hz. */
data class AudioQuality(
    val format: String,
    val bitrate: Int?,
    val sampleRate: Int?,
    val bitDepth: Int?,
    val channels: Int?,
)

/** Null keeps embedded pictures, empty removes them, otherwise replace the cover with JPEG. */
data class TagEdit(val track: Track, val artwork: ByteArray? = null)

sealed interface TagResult {
    data object Saved : TagResult
    data object Failed : TagResult
    data object Changed : TagResult
    data object RecoveryNeeded : TagResult
    data class NeedPermission(val uri: String) : TagResult
}

interface Catalog {
    suspend fun editTags(edit: TagEdit): TagResult = TagResult.Failed
    suspend fun hasOriginal(id: TrackId): Boolean = false
    suspend fun restoreOriginal(id: TrackId): TagResult = TagResult.Failed
    suspend fun lyrics(id: TrackId): Lyrics = Lyrics(emptyList())
    suspend fun setLyricsDelay(id: TrackId, delayMs: Int): Boolean = false
    suspend fun setLyricsFile(id: TrackId, uri: String?): Boolean = false
    suspend fun audioQuality(id: TrackId): AudioQuality? = null
    /** Distinct available tracks matching sampled file content. Not proof of identical files. */
    val duplicateCandidates: Flow<List<List<TrackId>>> get() = kotlinx.coroutines.flow.flowOf(emptyList())
    /** Lightweight metadata only. Open artwork lazily for visible items. */
    val tracks: Flow<List<Track>>
    suspend fun track(id: TrackId): Track?
    suspend fun artwork(id: TrackId, maxPixels: Int): ByteArray?
}

/** Used by the service only. Callers cannot supply an arbitrary file to the player. */
interface SourceResolver {
    suspend fun localUri(id: TrackId): String?
}

data class ScanRoot(val id: ScanRootId, val label: String, val available: Boolean)

sealed interface ScanState {
    data object Idle : ScanState
    data object PermissionRequired : ScanState
    data class Running(val processed: Int, val total: Int) : ScanState
    data class Complete(val count: Int, val skipped: Int) : ScanState
    data object Cancelled : ScanState
    data object Failed : ScanState
}

interface Indexer {
    val state: StateFlow<ScanState>
    val folders: Flow<List<ScanRoot>>
    fun scan()
    fun cancel()
    /** A persisted Android document-tree grant, selected by the user. */
    suspend fun addFolder(treeUri: String): Boolean
    suspend fun removeFolder(id: ScanRootId)
}

data class Playlist(val id: PlaylistId, val name: String, val tracks: List<TrackId>)

interface Collections {
    val favorites: Flow<List<TrackId>>
    val playlists: Flow<List<Playlist>>
    suspend fun toggleFavorite(id: TrackId)
    suspend fun deletePlaylist(playlist: PlaylistId): Boolean
    suspend fun renamePlaylist(playlist: PlaylistId, name: String): Boolean
    suspend fun createPlaylist(name: String, tracks: List<TrackId> = emptyList()): Boolean
    suspend fun replaceTracks(id: PlaylistId, expected: List<TrackId>, tracks: List<TrackId>): Boolean
    suspend fun addToPlaylist(playlist: PlaylistId, track: TrackId): Boolean
}


const val DEFAULT_ACCENT: Int = 0xFFFFFFFF.toInt()

data class UserSettings(
    val lightTheme: Boolean = false,
    val accent: Int = DEFAULT_ACCENT,
    val transitions: TransitionSettings = TransitionSettings(),
    val visualizationEnabled: Boolean = true,
)

interface Preferences {
    val settings: Flow<UserSettings>
    suspend fun saveSettings(settings: UserSettings)
}
