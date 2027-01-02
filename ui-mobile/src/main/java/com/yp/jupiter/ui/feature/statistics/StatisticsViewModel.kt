package com.yp.jupiter.ui.feature.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yp.jupiter.core.ListeningBucket
import com.yp.jupiter.core.TrackStats
import com.yp.jupiter.ui.sharing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*

internal class StatisticsViewModel(
    statistics: Flow<List<TrackStats>>,
    val history: Flow<List<ListeningBucket>>,
) : ViewModel() {
    // Wait for Room before classifying the entire library as never played.
    internal val stats = statistics.shareIn(viewModelScope, sharing, replay = 1)
    internal val playCounts = stats.map { rows ->
        rows.filter { it.qualifiedPlays > 0 }.associate { it.track to it.qualifiedPlays }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)
}
