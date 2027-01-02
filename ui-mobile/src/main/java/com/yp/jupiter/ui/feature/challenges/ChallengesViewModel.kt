package com.yp.jupiter.ui.feature.challenges

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yp.jupiter.core.*
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.UiFeedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

internal class ChallengesViewModel(
    private val storage: ChallengeStorage,
    library: StateFlow<LibraryView>,
    plays: Flow<List<ChallengePlay>>,
    playlists: Flow<List<Playlist>>,
    favorites: Flow<List<TrackId>>,
    feedback: UiFeedback,
) : ViewModel() {
    private val active = MutableStateFlow(storage.enabled)
    val enabled = active.asStateFlow()
    private val refreshes = MutableStateFlow(0)

    fun setEnabled(value: Boolean) {
        storage.setEnabled(value)
        active.value = value
    }

    fun refresh() { refreshes.value++ }

    // One boundary wake-up, scoped to visible UI. No background timer or polling.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val rotation = refreshes.flatMapLatest {
        flow {
            while (true) {
                val now = ZonedDateTime.now()
                emit(now.toLocalDate())
                val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
                delay((midnight.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1))
            }
        }
    }

    // Only observe detailed history while the board is visible. Playback already persists
    // the evidence needed to catch up after leaving the screen or restarting the phone.
    @OptIn(ExperimentalCoroutinesApi::class)
    val board: StateFlow<ChallengeBoard?> = active.flatMapLatest { enabled ->
        if (!enabled) flowOf(null) else flow<ChallengeBoard?> {
            var journal = storage.read()
            combine(library.filterNot { it.loading }, plays, playlists, favorites, rotation) { lib, events, lists, likes, _ ->
                val engine = ChallengeEngine(lib.tracks, events, likes, lists, storage.favoritesAdded(), storage.playlistsCreated())
                val (board, next) = engine.evaluate(journal)
                if (next != journal) {
                    storage.save(next)
                    journal = next
                }
                board
            }.collect { emit(it) }
        }.catch {
            feedback.notifyUser(R.string.save_error)
            emit(null)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(0, 0), null)
}

@Composable
internal fun challengeProgress(card: ChallengeCard): String {
    val id = card.id
    val timed = id in "A09".."A20" || id == "A38" || id in "D47".."D49" ||
        id == "W16" || id == "W33" || id == "W41" || id == "W46" || id == "W57"
    @Composable fun amount(value: Long): String = when {
        timed && value >= 3600000 -> stringResource(R.string.stat_hours, value / 3600000, value / 60000 % 60)
        timed -> stringResource(R.string.timer_minutes, value / 60000)
        id in "A28".."A31" || id == "A39" -> "$value%"
        else -> value.toString()
    }
    return "${amount(card.progress)} / ${amount(card.target)}"
}
