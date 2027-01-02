package com.yp.jupiter.ui

import com.yp.jupiter.core.Playlist
import com.yp.jupiter.core.PlaylistId
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.core.TrackStats
import com.yp.jupiter.ui.feature.collection.validName
import com.yp.jupiter.ui.feature.library.Category
import com.yp.jupiter.ui.feature.library.LibraryOrder
import com.yp.jupiter.ui.feature.library.favoriteFolders
import com.yp.jupiter.ui.feature.library.folderContents
import com.yp.jupiter.ui.feature.library.groupBy
import com.yp.jupiter.ui.feature.library.playlistTracks
import com.yp.jupiter.ui.feature.library.sortedTracks
import com.yp.jupiter.ui.feature.search.recentQueries
import com.yp.jupiter.ui.feature.settings.parseColor
import com.yp.jupiter.ui.feature.statistics.listeningSummary
import com.yp.jupiter.ui.shared.timeLabel
import org.junit.Assert.*
import org.junit.Test

class LibraryViewTest {
    @Test fun missingYearsStayLastAndUnplayedTracksCountAsZero() {
        val songs = listOf(track(1), track(2).copy(year = 2020), track(3).copy(year = 1990))
        val counts = mapOf(TrackId(1) to 3L, TrackId(3) to 8L)
        fun ids(order: LibraryOrder) = songs.sortedTracks(order, counts).map { it.id.value }
        assertEquals(listOf(3L, 2L, 1L), ids(LibraryOrder.YearAscending))
        assertEquals(listOf(2L, 3L, 1L), ids(LibraryOrder.YearDescending))
        assertEquals(listOf(2L, 1L, 3L), ids(LibraryOrder.LeastPlayed))
        assertEquals(listOf(3L, 1L, 2L), ids(LibraryOrder.MostPlayed))
    }

    @Test fun statisticsSeparateStartsTimeAndQualifiedPlays() {
        val songs = (1L..3).map { track(it).copy(artist = "Atlas", album = "North") }
        val summary = listeningSummary(LibraryView(songs), listOf(
            TrackStats(TrackId(1), 80, 4, 3, 150_000),
            TrackStats(TrackId(2), 90, 1, 1, 40_000),
            TrackStats(TrackId(3), 95, 1, 0, 900),
        ))
        assertEquals(190_900L, summary.listenedMs)
        assertEquals(6L, summary.starts)
        assertEquals(4L, summary.plays)
        assertEquals(listOf(3L, 1L), summary.tracks.map { it.plays })
        assertEquals(4L, summary.artists.single().plays)
        assertEquals(4L, summary.albums.single().plays)
    }

    @Test fun naturalOrderHandlesCasePaddingAndLargeNumbers() {
        val names = listOf("Vol. 10", "Vol. 002", "vol. 2", "Vol. 1", "Vol. 99999999999999999999999")
        val songs = names.mapIndexed { index, title ->
            track(index.toLong() + 1).copy(title = title, album = title, folder = "Music", fileName = "$title.flac")
        }
        val expected = listOf(names[3], names[1], names[2], names[0], names[4])
        assertEquals(expected, songs.sortedTracks(LibraryOrder.Default).map { it.title })
        assertEquals(expected, LibraryView(songs).groupBy(Category.Albums).map { it.tracks.first().title })
        assertEquals(expected, LibraryView(songs).folderContents("Music/").songs.map { it.title })
        assertEquals(names.last(), songs.sortedTracks(LibraryOrder.Descending).first().title)
    }

    @Test fun groupSearchIncludesNestedPathsAndExcludesMissingTracks() {
        val view = LibraryView(listOf(track(1).copy(folder = "Music/Live/Set"),
            track(2).copy(folder = "SD/Live"), track(3).copy(folder = "Live", available = false)))
        val folders = view.searchResults(" LiVE ")
        assertFalse(folders.isEmptyFor(" LiVE "))
        assertEquals(setOf("Music/Live/", "SD/Live/"), folders.groups.getValue(Category.Folders).map { it.key }.toSet())
        val groups = view.searchResults("a").groups
        assertEquals(listOf(Category.Artists, Category.Albums, Category.Genres), groups.keys.toList())
        assertEquals(2, groups.getValue(Category.Artists).single().count)
        assertTrue(view.searchResults(" ").groups.isEmpty())
    }

    @Test fun recentTermsAreTrimmedDeduplicatedAndBounded() {
        val terms = (1..12).fold(emptyList<String>()) { list, i -> recentQueries(list, "Track $i") }
        assertEquals(10, terms.size)
        assertEquals("Track 3", terms.last())
        val reordered = recentQueries(terms, " TRACK 3 ")
        assertEquals("TRACK 3", reordered.first())
        assertEquals(10, reordered.size)
        assertEquals(reordered, recentQueries(reordered, "   "))
    }

    private fun track(id: Long) = Track(
        id = TrackId(id), title = "Track $id", artist = "Artist", album = "Album", genre = "Ambient",
        folder = "Music", durationMs = 180_000, addedAtMs = 100, artworkRevision = 0,
    )

    private fun stats(id: Long, start: Long, plays: Long) =
        TrackStats(TrackId(id), start, starts = plays + 1, qualifiedPlays = plays, listenedMs = plays * 45_000)

    @Test
    fun eightThousandTracksUseLiteralSubstringsAndKeepUnavailableItemsForExistingReferences() {
        val tracks = (1L..8_000).map(::track) + listOf(
            track(8001).copy(title = "Ранковий дощ 100%"),
            track(8002).copy(artist = "Білі_Хмари"),
            track(8003).copy(artist = "Білі_Хмари", available = false),
        )
        val view = LibraryView(tracks)
        assertEquals(8002, view.search("   ").size)
        assertEquals(listOf(tracks[8000]), view.search("НКОВИЙ дощ"))
        assertEquals(listOf(tracks[8000]), view.search("%"))
        assertEquals(listOf(tracks[8001]), view.search(" _хМа "))
        assertEquals(listOf(tracks[7999]), view.search("CK 8000"))
        assertTrue(view.search("200%").isEmpty())
        assertEquals(listOf(tracks.last()), view.ordered(listOf(TrackId(8003))))
    }

    @Test
    fun searchSpansTitleAndArtistAndHidesRowsUntilQueryMatches() {
        val song = track(1).copy(title = "Ранковий дощ", artist = "Білі Хмари")
        val query = "ДОщ бІЛІ"
        val results = SearchResults(query, LibraryView(listOf(song, track(2))).search(query))
        assertEquals(listOf(song), results.forQuery(query))
        assertTrue(results.forQuery("Track").isEmpty())
        assertTrue(results.forQuery("").isEmpty())
    }

    @Test
    fun shelvesKeepCurrentDistinctAndUseStartsForRecencyAndQualifiedPlaysForPopularity() {
        val view = LibraryView((1L..5).map(::track) + track(6).copy(available = false))
        val history = listOf(
            stats(4, 200, 2), stats(3, 300, 2), stats(1, 400, 0),
            stats(2, 200, 8), stats(6, 500, 9),
        )
        val shelves = view.shelves(history, TrackId(3), now = 30L * 86_400_000 + 300)
        fun List<Track>.ids() = map { it.id.value.toInt() }
        assertEquals(listOf(1, 2, 4), shelves.recent.ids())
        assertEquals(listOf(5, 4, 3, 2, 1), shelves.added.ids())
        assertEquals(listOf(2, 3, 4), shelves.popular.ids())
        assertEquals(listOf(4, 2, 3), shelves.forgotten.ids())
        assertEquals(listOf(5), shelves.neverPlayed.ids())
        assertTrue(view.shelves(emptyList(), null).recent.isEmpty())
    }

    @Test fun releasesGroupByArtistAndAlbumAndKeepUntaggedSinglesSeparate() {
        val view = LibraryView(listOf(track(1), track(2), track(3).copy(artist = "Other"),
            track(4).copy(album = ""), track(5).copy(album = "")))
        assertEquals(listOf(1, 1, 1, 2), view.shelves(emptyList(), null).releases.map { it.size })
    }

    @Test
    fun foldersPreserveVolumeAndAlbumsRespectAlbumArtistDiscAndTrackOrder() {
        val first = track(1).copy(folder = "drive/Music", albumArtist = "One", discNumber = 2, trackNumber = 1)
        val second = track(2).copy(albumArtist = "One", discNumber = 1, trackNumber = 3)
        val third = track(3).copy(albumArtist = "One", discNumber = 1, trackNumber = 2)
        val other = track(4).copy(albumArtist = "Two")
        val view = LibraryView(listOf(first, second, third, other))
        val folders = view.groupBy(Category.Folders)
        assertEquals(setOf("Music", "drive"), folders.map { it.name }.toSet())
        assertEquals("drive/Music/", view.folderContents("drive/").folders.single().key)
        val albums = view.groupBy(Category.Albums)
        assertEquals(2, albums.size)
        assertEquals(listOf(third, second, first), albums.first().tracks)
        assertEquals(listOf(other), albums.last().tracks)
        assertEquals(1, view.groupBy(Category.Artists).size)
        assertEquals(1, view.groupBy(Category.Genres).size)
    }

    @Test
    fun favoriteFoldersAndPlaylistScopeUseWholePaths() {
        val view = LibraryView(listOf(track(1).copy(folder = "Music/Live", fileName = "b"),
            track(2).copy(folder = "Music/Live", fileName = "a"),
            track(3).copy(folder = "Music/Live/Extra"), track(4).copy(folder = "Music/Lively"),
            track(5).copy(folder = "Music/Live", available = false)))
        val path = "Music/Live/"
        assertEquals(listOf(2L, 1L), view.playlistTracks(path, false).map { it.value })
        assertEquals(listOf(2L, 1L, 3L), view.playlistTracks(path, true).map { it.value })
        assertEquals(3, view.favoriteFolders(setOf(path)).single().tracks.size)
    }

    @Test
    fun folderQueueUsesDirectFilesOnlyAndIgnoresTagOrder() {
        val first = track(1).copy(title = "Zulu", fileName = "a.mp3")
        val second = track(2).copy(title = "Alpha", fileName = "B.flac")
        val view = LibraryView(listOf(second, first, track(3).copy(folder = "Music/Live/Disc"),
            track(4).copy(folder = "Musical"), track(5).copy(available = false)))
        val page = view.folderContents("Music/")
        assertEquals(listOf(first, second), page.songs)
        assertEquals("Music/Live/", page.folders.single().key)
        assertEquals("Music/Live/Disc/", view.folderContents("Music/Live/").folders.single().key)
    }

    @Test
    fun namesMatchReservedAndNormalizedLocalCollectionKeys() {
        val existing = listOf(Playlist(PlaylistId(1), "Café", emptyList()))
        listOf("", "  ", " Улюблені ", "Favorites", "FAVORITES", " café ", "CAFE\u0301").forEach {
            assertFalse(it, validName(it, existing))
        }
        assertTrue(validName(" Дорога ", existing))
    }

    @Test
    fun customColorMustBeAnOpaqueRgbTripletAndSeekTimesFollowThePrototype() {
        assertEquals(0xFF43E879.toInt(), parseColor("#43e879"))
        assertEquals(0xFF000000.toInt(), parseColor("000000"))
        assertEquals(0xFFFFFFFF.toInt(), parseColor("FFFFFF"))
        listOf("123", "00000000", "+12345", "#12xyz3").forEach { assertNull(it, parseColor(it)) }
        assertEquals("0:00", timeLabel(-2))
        assertEquals("4:28", timeLabel(268_999))
        assertEquals("61:04", timeLabel(3_664_000))
    }
}
