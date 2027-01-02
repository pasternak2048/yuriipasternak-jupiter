package com.yp.jupiter.ui.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.TrackStats
import com.yp.jupiter.ui.HomeShelves
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.sharing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*

internal class HomeViewModel(
    library: StateFlow<LibraryView>,
    stats: Flow<List<TrackStats>>,
    playback: Playback,
) : ViewModel() {
    internal val shelves = combine(
        library, stats, playback.state.map { it.track?.id }.distinctUntilChanged(),
    ) { items, history, current -> items.shelves(history, current) }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, sharing, HomeShelves())
}
