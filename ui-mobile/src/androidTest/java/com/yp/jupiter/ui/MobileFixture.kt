package com.yp.jupiter.ui

import com.yp.jupiter.core.*
import com.yp.jupiter.core.Collections
import com.yp.jupiter.ui.feature.collection.validName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal class MobileFixture : Catalog, Collections, Preferences, Indexer {
    override val tracks = MutableStateFlow(emptyList<Track>())
    val savedEdit = MutableStateFlow<TagEdit?>(null)
    override suspend fun editTags(edit: TagEdit): TagResult {
        savedEdit.value = edit
        return TagResult.Saved
    }
    override val duplicateCandidates = MutableStateFlow(emptyList<List<TrackId>>())
    override val favorites = MutableStateFlow(emptyList<TrackId>())
    override val playlists = MutableStateFlow(emptyList<Playlist>())
    override val settings = MutableStateFlow(UserSettings())
    override val folders = MutableStateFlow(emptyList<ScanRoot>())
    override val state = MutableStateFlow<ScanState>(ScanState.Idle)
    val statistics = MutableStateFlow(emptyList<TrackStats>())
    val playbackState = MutableStateFlow(PlaybackState())
    val bands = MutableStateFlow(listOf(.69f, .51f, .81f, .42f, .6f, .28f, .44f, .26f))
    var lyricsDelay = 0
    override suspend fun setLyricsDelay(id: TrackId, delayMs: Int): Boolean {
        lyricsDelay = delayMs
        return true
    }
    var sampleLyrics: Lyrics? = null
    override suspend fun lyrics(id: TrackId) = sampleLyrics ?: Lyrics(
        listOf(LyricLine(0L, "Opening cue"), LyricLine(2000L, "Next cue")) +
            (2..40).map { LyricLine(2000L * it, "Line $it") }, delayMs = lyricsDelay)
    val commands = mutableListOf<PlaybackCommand>()
    var starts = 0
    private val policy = QueuePolicy()
    var previewMs: Int? = null
    val sync = MutableStateFlow<BluetoothSync?>(null)
    private val playback = object : Playback {
        override suspend fun replaceHistory(replace: suspend () -> Unit) = replace()
        override val sound = MutableStateFlow(SoundSettings())
        override fun setSound(settings: SoundSettings) { sound.value = settings }
        override val bluetoothSync = sync
        override fun previewBluetoothOffset(deviceKey: String, offsetMs: Int?) { previewMs = offsetMs }
        override fun setBluetoothOffset(deviceKey: String, offsetMs: Int) {
            sync.value = sync.value?.copy(offsetMs = offsetMs)
        }
        override val spectrum = bands
        override val state = playbackState
        override fun connect() = Unit
        override fun disconnect() = Unit

        override fun send(command: PlaybackCommand) {
            commands += command
            val before = state.value
            val queue = policy.edit(before.queue, command) ?: before.queue
            val current = tracks.value.firstOrNull { it.id == queue.currentTrack }
            state.value = before.copy(
                track = current, queue = queue,
                playing = current != null && when (command) {
                    is PlaybackCommand.Start, is PlaybackCommand.Select -> true
                    PlaybackCommand.Toggle -> !before.playing
                    PlaybackCommand.Clear -> false
                    else -> before.playing
                },
                positionMs = if (command is PlaybackCommand.Seek) command.positionMs else before.positionMs,
                failure = null,
            )
        }
    }
    var restores = 0
    private val backups = object : LibraryBackup {
        private lateinit var saved: BackupExtras
        override suspend fun export(output: java.io.OutputStream, extras: BackupExtras) {
            saved = extras
            output.write(42)
        }
        override suspend fun preview(input: java.io.InputStream): BackupPreview {
            check(input.read() == 42)
            return object : BackupPreview {
                override val matched = 2
                override val missing = 1
                override val playlists = 1
                override val favorites = 1
                override val extras = saved
            }
        }
        override suspend fun restore(preview: BackupPreview) { restores++ }
    }
    private val owner = object : androidx.lifecycle.ViewModelStoreOwner {
        override val viewModelStore = androidx.lifecycle.ViewModelStore()
    }
    fun clear() = owner.viewModelStore.clear()

    val challengeEvents = MutableStateFlow(emptyList<ChallengePlay>())
    private val journal = object : ChallengeStorage {
        private var active = false
        private var snapshot = ChallengeJournal()
        override val enabled get() = active
        override fun setEnabled(enabled: Boolean) { active = enabled }
        override suspend fun read() = snapshot
        override suspend fun save(journal: ChallengeJournal) { snapshot = journal }
        override fun favoritesAdded() = emptyMap<Long, Long>()
        override fun playlistsCreated() = 0
    }
    val model = createModel()
    fun createModel(store: androidx.lifecycle.ViewModelStoreOwner = owner) = MobileModel(store, this, this, this, playback, statistics, this, backups, statistics.map { rows ->
        rows.map { ListeningBucket(it.track, it.lastStartMs, it.starts, it.qualifiedPlays, it.listenedMs) }
    }, journal, challengeEvents)

    override suspend fun track(id: TrackId) = tracks.value.firstOrNull { it.id == id }
    var covers: Map<TrackId, ByteArray> = emptyMap()
    val artworkReads = java.util.concurrent.atomic.AtomicInteger()
    override suspend fun artwork(id: TrackId, maxPixels: Int): ByteArray? {
        artworkReads.incrementAndGet()
        return covers[id]
    }
    override suspend fun toggleFavorite(id: TrackId) {
        favorites.value = if (id in favorites.value) favorites.value - id else favorites.value + id
    }

    override suspend fun deletePlaylist(playlist: PlaylistId): Boolean {
        val old = playlists.value
        playlists.value = old.filterNot { it.id == playlist }
        return playlists.value.size < old.size
    }

    override suspend fun renamePlaylist(playlist: PlaylistId, name: String): Boolean {
        if (playlists.value.none { it.id == playlist }) return false
        playlists.value = playlists.value.map { if (it.id == playlist) it.copy(name = name.trim()) else it }
        return true
    }

    override suspend fun createPlaylist(name: String, tracks: List<TrackId>): Boolean {
        if (!validName(name, playlists.value)) return false
        playlists.value += Playlist(PlaylistId((playlists.value.maxOfOrNull { it.id.value } ?: 0L) + 1L), name.trim(), tracks.distinct())
        return true
    }

    override suspend fun replaceTracks(id: PlaylistId, expected: List<TrackId>, tracks: List<TrackId>): Boolean {
        if (playlists.value.none { it.id == id && it.tracks == expected }) return false
        playlists.value = playlists.value.map { if (it.id == id) it.copy(tracks = tracks) else it }
        return true
    }

    override suspend fun addToPlaylist(playlist: PlaylistId, track: TrackId): Boolean {
        val item = playlists.value.firstOrNull { it.id == playlist } ?: return false
        if (track in item.tracks) return false
        playlists.value = playlists.value.map {
            if (it.id == playlist) it.copy(tracks = it.tracks + track) else it
        }
        return true
    }

    override suspend fun saveSettings(settings: UserSettings) {
        this.settings.value = settings
    }

    override fun scan() {
        starts++
        state.value = ScanState.Running(0, 10)
    }
    override fun cancel() { state.value = ScanState.Cancelled }
    override suspend fun addFolder(treeUri: String): Boolean {
        folders.value += ScanRoot(ScanRootId(treeUri), "Music", true)
        return true
    }
    override suspend fun removeFolder(id: ScanRootId) {
        folders.value = folders.value.filterNot { it.id == id }
    }
}
