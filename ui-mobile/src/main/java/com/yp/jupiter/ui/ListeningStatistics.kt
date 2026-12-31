package com.yp.jupiter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flowOn

internal data class RankedTrack(val track: Track, val plays: Long)

internal data class ListeningSummary(
    val listenedMs: Long,
    val starts: Long,
    val plays: Long,
    val tracks: List<RankedTrack>,
    val artists: List<RankedTrack>,
    val albums: List<RankedTrack>,
)

internal fun listeningSummary(library: LibraryView, stats: List<TrackStats>): ListeningSummary {
    // Totals retain history even when its metadata is no longer in the library.
    val played = stats.mapNotNull { row ->
        if (row.qualifiedPlays == 0L) null
        else library.byId[row.track]?.let { RankedTrack(it, row.qualifiedPlays) }
    }
    fun List<RankedTrack>.top() = sortedWith(
        compareByDescending<RankedTrack> { it.plays }.thenBy { it.track.id.value },
    ).take(5)

    fun <K : Any> grouped(key: (Track) -> K?): List<RankedTrack> {
        val groups = mutableMapOf<K, RankedTrack>()
        for (entry in played) {
            val id = key(entry.track) ?: continue
            val previous = groups[id]
            groups[id] = if (previous == null) entry else previous.copy(plays = previous.plays + entry.plays)
        }
        return groups.values.toList().top()
    }
    return ListeningSummary(
        stats.sumOf { it.listenedMs }, stats.sumOf { it.starts }, stats.sumOf { it.qualifiedPlays },
        played.top(),
        grouped { it.artist.takeIf(String::isNotBlank) },
        grouped { if (it.album.isBlank()) null else it.album to it.albumArtist.ifBlank { it.artist } },
    )
}

@Composable
internal fun ListeningStatistics(model: MobileModel, browse: (Track, Category) -> Unit) {
    val summary by remember(model) {
        combine(model.library.filterNot { it.loading }, model.stats, ::listeningSummary)
            .flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(initialValue = null)
    val data = summary
    if (data == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            val primary: @Composable () -> Unit = {
                Totals(data)
                Rankings(model, R.string.stat_tracks, data.tracks, browse)
            }
            val groups: @Composable () -> Unit = {
                Rankings(model, R.string.stat_artists, data.artists, browse)
                Rankings(model, R.string.stat_albums, data.albums, browse)
            }
            if (wide && (data.artists.isNotEmpty() || data.albums.isNotEmpty())) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(1f)) { primary() }
                    Column(Modifier.weight(1f)) { groups() }
                }
            } else {
                primary()
                groups()
            }
        }
    }
}

@Composable
private fun Totals(data: ListeningSummary) {
    SectionTitle(stringResource(R.string.stat_all_time))
    val minutes = data.listenedMs / 60_000
    val duration = when {
        minutes >= 60 -> stringResource(R.string.stat_hours, minutes / 60, minutes % 60)
        minutes > 0 -> stringResource(R.string.timer_minutes, minutes)
        else -> stringResource(R.string.stat_seconds, data.listenedMs / 1000)
    }
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.stat_time), style = MaterialTheme.typography.bodyMedium)
        Text(duration, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric(R.string.stat_plays, data.plays.toString(), Modifier.weight(1.2f))
            Metric(R.string.stat_starts, data.starts.toString(), Modifier.weight(1f))
        }
    }
    if (data.tracks.isEmpty()) Text(stringResource(R.string.stat_empty), Modifier.padding(vertical = 24.dp))
}

@Composable
private fun Metric(label: Int, value: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Rankings(model: MobileModel, title: Int, entries: List<RankedTrack>, browse: (Track, Category) -> Unit) {
    if (entries.isEmpty()) return
    Column {
        SectionTitle(stringResource(title))
        entries.forEachIndexed { index, (track, count) ->
            Row(
                Modifier.fillMaxWidth().focusOutline().clip(MaterialTheme.shapes.small)
                    .clickable(
                        enabled = track.available, role = Role.Button,
                        onClickLabel = if (title == R.string.stat_tracks) stringResource(R.string.play) else null,
                    ) {
                        when (title) {
                            R.string.stat_tracks -> {
                                val queue = entries.map { it.track }.filter { it.available }
                                model.play(queue, queue.indexOf(track))
                            }
                            R.string.stat_albums -> browse(track, Category.Albums)
                            else -> browse(track, Category.Artists)
                        }
                    }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text((index + 1).toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Artwork(model.artwork, track, Modifier.size(42.dp), thumbnail = true)
                when (title) {
                    R.string.stat_tracks -> TrackText(track.title, track.artistLabel(), Modifier.weight(1f))
                    R.string.stat_albums -> TrackText(track.album, track.albumArtist.ifBlank { track.artistLabel() }, Modifier.weight(1f))
                    else -> Text(track.artist, Modifier.weight(1f).slowMarquee(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall)
                }
                Text(count.toString(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
