package com.yp.jupiter.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.Collections
import com.yp.jupiter.core.Indexer
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.Playlist
import com.yp.jupiter.core.PlaylistId
import com.yp.jupiter.core.Preferences
import com.yp.jupiter.core.ScanRootId
import com.yp.jupiter.core.ScanState
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.core.LibraryBackup
import com.yp.jupiter.core.TrackStats
import com.yp.jupiter.core.ListeningBucket
import com.yp.jupiter.core.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class SearchResults(
    val query: String,
    private val rows: List<Track>,
    val groups: Map<Category, List<SearchGroup>> = emptyMap(),
) {
    fun isEmptyFor(current: String) = current.isNotBlank() && current == query && rows.isEmpty() && groups.isEmpty()
    fun forQuery(current: String): List<Track> = if (query == current) rows else emptyList()
}

internal data class HomeShelves(
    val recent: List<Track> = emptyList(),
    val added: List<Track> = emptyList(),
    val releases: List<List<Track>> = emptyList(),
    val popular: List<Track> = emptyList(),
    val forgotten: List<Track> = emptyList(),
    val neverPlayed: List<Track> = emptyList(),
)

internal class LibraryView(raw: List<Track>, val loading: Boolean = false) {
    val tracks = raw.filter { it.available }
    val byId = raw.associateBy { it.id }

    fun ordered(ids: List<TrackId>) = ids.mapNotNull { byId[it] }

    private val searchGroups by lazy { buildSearchGroups() }

    fun searchResults(text: String): SearchResults {
        val term = text.trim()
        if (term.isEmpty()) return SearchResults(text, tracks)
        val groups = searchGroups.mapValues { (_, items) ->
            items.filter { it.name.contains(term, ignoreCase = true) }
        }.filterValues { it.isNotEmpty() }
        return SearchResults(text, search(term), groups)
    }

    private val searchText by lazy { tracks.map { "${it.title} ${it.artist}" } }

    fun search(text: String): List<Track> {
        val key = text.trim()
        if (key.isEmpty()) return tracks
        val labels = searchText
        return tracks.filterIndexed { index, _ ->
            labels[index].contains(key, ignoreCase = true)
        }
    }

    // Compute once per library snapshot, off the main thread. Missing album tags stay singles.
    private val added by lazy {
        tracks.sortedWith(compareByDescending<Track> { it.addedAtMs }.thenByDescending { it.id.value })
    }
    private val releases by lazy {
        added.groupBy {
            if (it.album.isBlank()) it.id else it.album to it.albumArtist.ifBlank { it.artist }
        }.values.map { album ->
            if (album.size == 1) album
            else album.sortedWith(compareBy(Track::discNumber, Track::trackNumber, Track::fileName))
        }
    }

    fun shelves(stats: List<TrackStats>, current: TrackId?, now: Long = System.currentTimeMillis()): HomeShelves {
        val lastStarts = stats.associate { it.track to it.lastStartMs }
        val cutoff = now - 30L * 86_400_000
        val recent = ordered(stats.sortedWith(
            compareByDescending<TrackStats> { it.lastStartMs }.thenBy { it.track.value },
        ).map { it.track }).filter { it.available }
        val popular = stats.filter { it.qualifiedPlays > 0 }
            .sortedWith(compareByDescending<TrackStats> { it.qualifiedPlays }
                .thenByDescending { it.lastStartMs }.thenBy { it.track.value })
        return HomeShelves(
            recent.filterNot { it.id == current }.distinctBy { it.id }, added, releases,
            ordered(popular.map { it.track }).filter { it.available },
            recent.asReversed().filter { lastStarts.getValue(it.id) <= cutoff },
            added.filterNot { it.id in lastStarts },
        )
    }
}

/** Only explicit actions start work. Lifecycle changes reattach to the existing streams. */
class MobileModel(
    internal val catalog: Catalog,
    private val collections: Collections,
    internal val indexer: Indexer,
    internal val playback: Playback,
    statistics: Flow<List<TrackStats>>,
    private val preferences: Preferences,
    backup: LibraryBackup,
    internal val history: Flow<List<ListeningBucket>>,
) : ViewModel() {
    companion object {
        fun factory(
            catalog: Catalog, collections: Collections, indexer: Indexer,
            playback: Playback, statistics: Flow<List<TrackStats>>, preferences: Preferences,
            backup: LibraryBackup,
            history: Flow<List<ListeningBucket>>,
        ) = viewModelFactory {
            initializer { MobileModel(catalog, collections, indexer, playback, statistics, preferences, backup, history) }
        }
    }

    internal val artwork by lazy { ArtworkCache(catalog) }
    private val sharing = SharingStarted.WhileSubscribed(5_000)
    private val settingsWriter = Mutex()
    internal val playlistFiles = PlaylistFiles(viewModelScope, catalog, ::notifyUser)
    internal val backups = BackupController(viewModelScope, backup, playback, indexer, settingsWriter)
    internal val settings = preferences.settings.stateIn(viewModelScope, sharing, UserSettings())
    internal val favorites = collections.favorites.stateIn(viewModelScope, sharing, emptyList())
    internal val playlists = collections.playlists.stateIn(viewModelScope, sharing, emptyList())
    internal val folders = indexer.folders.stateIn(viewModelScope, sharing, emptyList())
    internal val audioGranted = MutableStateFlow<Boolean?>(null)
    internal val denied = combine(audioGranted, folders, indexer.state) { granted, roots, scan ->
        (granted == false || (granted == null && scan == ScanState.PermissionRequired)) && roots.none { it.available }
    }.stateIn(viewModelScope, sharing, false)
    internal val permissionRequested = MutableStateFlow(false)
    internal val folderRejected = MutableStateFlow(false)
    internal val scanAcknowledged = MutableStateFlow(false)
    private val notices = MutableSharedFlow<Int>(
        extraBufferCapacity = 1, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    internal val messages = notices.asSharedFlow()
    internal fun notifyUser(@androidx.annotation.StringRes message: Int) {
        notices.tryEmit(message)
    }

    internal val writeFailed = MutableStateFlow(false)
    // Wait for Room before classifying the entire library as never played.
    internal val stats = statistics.shareIn(viewModelScope, sharing, replay = 1)
    internal val playCounts = stats.map { rows ->
        rows.filter { it.qualifiedPlays > 0 }.associate { it.track to it.qualifiedPlays }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)
    internal val library = catalog.tracks.map { LibraryView(it) }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, sharing, LibraryView(emptyList(), loading = true))
    internal val query = MutableStateFlow("")
    @OptIn(ExperimentalCoroutinesApi::class)
    internal val results = combine(library, query, ::Pair).mapLatest { (items, search) ->
        items.searchResults(search)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, sharing, SearchResults("", emptyList()))
    internal val shelves = combine(
        library, stats, playback.state.map { it.track?.id }.distinctUntilChanged(),
    ) { items, history, current -> items.shelves(history, current) }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, sharing, HomeShelves())

    internal fun play(tracks: List<Track>, index: Int = 0, shuffled: Boolean = false) {
        if (tracks.getOrNull(index)?.available != true) return
        val ids = ArrayList<TrackId>(tracks.size)
        var start = 0
        tracks.forEachIndexed { i, track ->
            if (i == index) start = ids.size
            if (track.available) ids.add(track.id)
        }
        playback.send(PlaybackCommand.Start(ids, start, shuffled))
    }

    private fun write(action: suspend () -> Unit) = viewModelScope.launch {
        try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            writeFailed.value = true
        }
    }

    internal fun favorite(id: TrackId) = write { collections.toggleFavorite(id) }
    internal fun replaceTracks(list: Playlist, tracks: List<TrackId>, done: () -> Unit = {}) = write {
        if (collections.replaceTracks(list.id, list.tracks, tracks)) done() else writeFailed.value = true
    }
    internal fun addToList(playlist: PlaylistId, id: TrackId, done: () -> Unit = {}) =
        write { if (collections.addToPlaylist(playlist, id)) done() else writeFailed.value = true }
    internal fun deletePlaylist(id: PlaylistId) = write {
        if (!collections.deletePlaylist(id)) writeFailed.value = true
    }
    internal fun renamePlaylist(id: PlaylistId, name: String) = write {
        if (!collections.renamePlaylist(id, name)) writeFailed.value = true
    }
    internal fun createPlaylist(name: String, tracks: List<TrackId> = emptyList(), done: () -> Unit = {}) = write {
        if (collections.createPlaylist(name, tracks)) done() else writeFailed.value = true
    }
    internal val pendingRemoval = MutableStateFlow<ScanRootId?>(null)
    private val sourceWriter = Mutex()

    // Keep the persisted document grant until Undo expires. A new scan or picker
    // selection commits first so the indexer always receives the visible roots.
    private suspend fun commitRemoval() {
        val id = pendingRemoval.value ?: return
        pendingRemoval.value = null
        indexer.removeFolder(id)
        scanAcknowledged.value = true
    }

    internal fun addFolder(uri: String) = write {
        sourceWriter.withLock {
            commitRemoval()
            folderRejected.value = !indexer.addFolder(uri)
            scanAcknowledged.value = true
        }
    }

    private var removalDelay: Job? = null
    internal fun removeFolder(id: ScanRootId, timeoutMs: Long) {
        if (pendingRemoval.value != null) return
        pendingRemoval.value = id
        removalDelay = write {
            delay(timeoutMs)
            val timer = kotlinx.coroutines.currentCoroutineContext()[Job]
            sourceWriter.withLock { if (timer === removalDelay) commitRemoval() }
        }
    }

    internal fun undoRemoval() {
        if (pendingRemoval.value == null) return
        removalDelay?.cancel()
        pendingRemoval.value = null
    }

    internal fun startScan() = write {
        sourceWriter.withLock {
            commitRemoval()
            scanAcknowledged.value = false
            folderRejected.value = false
            indexer.scan()
        }
    }

    internal fun update(change: (UserSettings) -> UserSettings) = write {
        settingsWriter.withLock { preferences.saveSettings(change(preferences.settings.first())) }
    }
}
