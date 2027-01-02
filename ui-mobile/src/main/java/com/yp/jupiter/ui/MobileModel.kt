package com.yp.jupiter.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.savedstate.SavedStateRegistryOwner
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.ChallengePlay
import com.yp.jupiter.core.ChallengeStorage
import com.yp.jupiter.ui.feature.challenges.ChallengesViewModel
import com.yp.jupiter.core.Collections
import com.yp.jupiter.core.Indexer
import com.yp.jupiter.core.LibraryBackup
import com.yp.jupiter.core.ListeningBucket
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.Preferences
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.core.TrackStats
import com.yp.jupiter.ui.feature.collection.CollectionViewModel
import com.yp.jupiter.ui.feature.home.HomeViewModel
import com.yp.jupiter.ui.feature.library.LibraryViewModel
import com.yp.jupiter.ui.feature.scan.ScanViewModel
import com.yp.jupiter.ui.feature.search.SearchViewModel
import com.yp.jupiter.ui.feature.settings.SettingsViewModel
import com.yp.jupiter.ui.feature.statistics.StatisticsViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted

internal val sharing = SharingStarted.WhileSubscribed(5_000)

private inline fun <reified T : ViewModel> ViewModelStoreOwner.retained(
    noinline create: CreationExtras.() -> T,
): T = ViewModelProvider(this, viewModelFactory { initializer(create) })[T::class.java]

/** Activity wiring and a shared playback entry point. The store retains each feature independently. */
class MobileModel(
    owner: ViewModelStoreOwner,
    internal val catalog: Catalog,
    collections: Collections,
    indexer: Indexer,
    internal val playback: Playback,
    trackStats: Flow<List<TrackStats>>,
    store: Preferences,
    backup: LibraryBackup,
    history: Flow<List<ListeningBucket>>,
    challengeStorage: ChallengeStorage,
    challengePlays: Flow<List<ChallengePlay>>,
) {
    private val source = owner.retained { LibraryViewModel(catalog) }
    internal val library = source.library
    internal val artwork get() = source.artwork
    internal val feedback = source.feedback
    internal val statistics = owner.retained { StatisticsViewModel(trackStats, history) }
    internal val home = owner.retained { HomeViewModel(library, statistics.stats, playback) }
    internal val search = owner.retained {
        SearchViewModel(library, if (owner is SavedStateRegistryOwner) createSavedStateHandle() else null)
    }
    internal val scan = owner.retained { ScanViewModel(indexer, feedback) }
    internal val collection = owner.retained { CollectionViewModel(collections, catalog, feedback) }
    internal val challenges = owner.retained {
        ChallengesViewModel(challengeStorage, library, challengePlays, collections.playlists, collections.favorites, feedback)
    }
    internal val preferences = owner.retained { SettingsViewModel(store, backup, playback, indexer, feedback) }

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
}
