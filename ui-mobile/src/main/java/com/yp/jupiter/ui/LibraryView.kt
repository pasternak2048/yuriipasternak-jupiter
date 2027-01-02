package com.yp.jupiter.ui

import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.core.TrackStats
import com.yp.jupiter.ui.feature.library.Category
import com.yp.jupiter.ui.feature.library.groupBy
import com.yp.jupiter.ui.feature.search.SearchGroup
import com.yp.jupiter.ui.feature.search.buildSearchGroups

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
