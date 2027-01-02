package com.yp.jupiter.ui.feature.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackStats
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.Pill
import com.yp.jupiter.ui.designsystem.components.SectionTitle
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.components.slowMarquee
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.feature.library.Category
import com.yp.jupiter.ui.shared.Artwork
import com.yp.jupiter.ui.shared.TrackText
import com.yp.jupiter.ui.shared.artistLabel
import com.yp.jupiter.ui.shared.timeLabel
import java.time.ZonedDateTime
import java.time.format.TextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

internal data class RankedTrack(val track: Track, val plays: Long)

internal data class ListeningSummary(
    val listenedMs: Long,
    val starts: Long,
    val plays: Long,
    val unique: Int,
    val tracks: List<RankedTrack>,
    val artists: List<RankedTrack>,
    val albums: List<RankedTrack>,
    val genres: List<RankedTrack>,
    val genreTime: Map<String, Long>,
)

internal fun listeningSummary(library: LibraryView, stats: List<TrackStats>): ListeningSummary {
    // Totals retain history even when its metadata is no longer in the library.
    val played = stats.mapNotNull { row ->
        if (row.qualifiedPlays == 0L) null
        else library.byId[row.track]?.let { RankedTrack(it, row.qualifiedPlays) }
    }
    fun List<RankedTrack>.top(score: (RankedTrack) -> Long = { it.plays }) = sortedWith(
        compareByDescending(score).thenBy { it.track.id.value },
    ).take(5)

    fun <K : Any> grouped(score: (RankedTrack) -> Long = { it.plays }, key: (Track) -> K?): List<RankedTrack> {
        val groups = mutableMapOf<K, RankedTrack>()
        for (entry in played) {
            val id = key(entry.track) ?: continue
            val previous = groups[id]
            groups[id] = if (previous == null) entry else previous.copy(plays = previous.plays + entry.plays)
        }
        return groups.values.toList().top(score)
    }
    val genreTime = mutableMapOf<String, Long>()
    for (row in stats) {
        val name = library.byId[row.track]?.genre ?: continue
        genreTime[name] = genreTime.getOrDefault(name, 0L) + row.listenedMs
    }
    return ListeningSummary(
        stats.sumOf { it.listenedMs }, stats.sumOf { it.starts }, stats.sumOf { it.qualifiedPlays },
        stats.count { it.qualifiedPlays > 0 }, played.top(),
        grouped { it.artist.takeIf(String::isNotBlank) },
        grouped { if (it.album.isBlank()) null else it.album to it.albumArtist.ifBlank { it.artist } },
        grouped({ genreTime.getValue(it.track.genre) }) { it.genre.takeIf(String::isNotBlank) },
        genreTime,
    )
}

@Composable
internal fun ListeningStatistics(model: MobileModel, browse: (Track, Category) -> Unit) {
    var period by rememberSaveable { mutableStateOf(ListeningPeriod.All) }
    val report by remember(model) {
        val selection = androidx.compose.runtime.snapshotFlow { period }
        val clock = flow {
            while (true) {
                emit(Unit)
                delay(60_000)
            }
        }
        combine(model.library.filterNot { it.loading }, model.statistics.history, clock, selection) { library, history, _, selected ->
            listeningReport(library, history, selected, ZonedDateTime.now())
        }.flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(initialValue = null)
    val current = report
    if (current == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    var rankings by rememberSaveable { mutableStateOf(false) }
    val overviewScroll = rememberScrollState()
    val rankingScroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            for (id in listOf(R.string.stat_overview, R.string.stat_rankings)) {
                val selected = rankings == (id == R.string.stat_rankings)
                val colors = MaterialTheme.colorScheme
                Box(Modifier.weight(1f).heightIn(min = 48.dp)
                    .selectable(selected, role = Role.Tab) { rankings = id == R.string.stat_rankings },
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(id), Modifier.padding(vertical = 10.dp),
                        color = if (selected) colors.primary else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.titleSmall)
                    if (selected) Box(Modifier.align(Alignment.BottomCenter).width(40.dp).height(3.dp)
                        .background(colors.primary, MaterialTheme.shapes.small))
                }
            }
        }
        StatisticsContent(model, current, rankings, if (rankings) rankingScroll else overviewScroll,
            period, { period = it }, browse)
    }
}

@Composable
private fun StatisticsContent(model: MobileModel, report: ListeningReport, rankings: Boolean,
    scroll: androidx.compose.foundation.ScrollState, period: ListeningPeriod,
    select: (ListeningPeriod) -> Unit, browse: (Track, Category) -> Unit) {
    val data = report.summary
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(top = 8.dp, bottom = 24.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in ListeningPeriod.entries.reversed()) {
                    Pill(stringResource(option.title), option == period) { select(option) }
                }
            }
            if (rankings && data.tracks.isEmpty()) {
                Text(stringResource(R.string.stat_empty), Modifier.padding(vertical = 24.dp))
                return@Column
            }
            val primary: @Composable () -> Unit = {
                if (rankings) {
                    Rankings(model, R.string.stat_tracks, data.tracks, browse)
                    Rankings(model, R.string.stat_artists, data.artists, browse)
                } else {
                    Totals(data)
                    if (wide && data.listenedMs > 0) Records(report)
                }
            }
            val groups: @Composable () -> Unit = {
                if (rankings) {
                    Rankings(model, R.string.stat_albums, data.albums, browse)
                    GenreRankings(model, report, browse)
                } else if (data.listenedMs > 0) {
                    if (!wide && report.period != ListeningPeriod.Today) Spacer(Modifier.height(JupiterSpacing.section - 16.dp))
                    ActivityChart(report)
                    if (!wide) Records(report)
                }
            }
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.section)) {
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
private fun listeningDuration(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        minutes >= 60 -> stringResource(R.string.stat_hours, minutes / 60, minutes % 60)
        minutes > 0 -> stringResource(R.string.timer_minutes, minutes)
        else -> stringResource(R.string.stat_seconds, ms / 1000)
    }
}

@Composable
private fun Totals(data: ListeningSummary) {
    Spacer(Modifier.height(16.dp))
    val duration = listeningDuration(data.listenedMs)
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
            .padding(horizontal = JupiterSpacing.inset, vertical = JupiterSpacing.cardVertical),
    ) {
        Text(stringResource(R.string.stat_time), style = MaterialTheme.typography.bodyMedium)
        Text(duration, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric(R.string.stat_plays, data.plays.toString(), Modifier.weight(1f))
            Metric(R.string.stat_unique, data.unique.toString(), Modifier.weight(1f))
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
        entries.forEach { (track, count) ->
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

@Composable
private fun ActivityChart(report: ListeningReport) {
    var hourly by rememberSaveable { mutableStateOf(false) }
    val today = report.period == ListeningPeriod.Today
    if (today) SectionTitle(stringResource(R.string.stat_clock))
    else Row(Modifier.padding(top = 16.dp, bottom = 12.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(stringResource(R.string.stat_activity), !hourly) { hourly = false }
        Pill(stringResource(R.string.stat_clock), hourly) { hourly = true }
    }
    val locale = LocalConfiguration.current.locales[0]
    fun label(i: Int) = when (report.period) {
        ListeningPeriod.Today -> "$i:00"
        ListeningPeriod.Week -> report.start.plusDays(i.toLong()).dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        ListeningPeriod.Month -> (i + 1).toString()
        ListeningPeriod.Year -> report.start.plusMonths(i.toLong()).month.getDisplayName(TextStyle.SHORT, locale)
        ListeningPeriod.All -> if (report.monthly)
            report.start.plusMonths(i.toLong()).month.getDisplayName(TextStyle.SHORT, locale)
        else (report.start.year + i).toString()
    }
    if (today || hourly) {
        Bars(report.hours) { "$it:00" }
        Peak(report.hours)
    } else Bars(report.activity, ::label)
    report.previousMs?.let { previous ->
        val delta = report.summary.listenedMs - previous
        val sign = if (delta < 0) "−" else if (delta > 0) "+" else ""
        Text(stringResource(R.string.stat_comparison, sign + listeningDuration(kotlin.math.abs(delta))),
            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
    }
    Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Metric(R.string.stat_current_streak, report.current.toString(), Modifier.weight(1f))
        Metric(R.string.stat_best_streak, report.best.toString(), Modifier.weight(1f))
    }
}

@Composable
private fun Bars(values: List<Long>, label: (Int) -> String) {
    val peak = values.maxOrNull() ?: 0
    val description = values.mapIndexedNotNull { i, value ->
        if (value > 0) label(i) + " · " + timeLabel(value) else null
    }.joinToString()
    Row(
        Modifier.fillMaxWidth().height(64.dp).semantics { contentDescription = description },
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        values.forEach { value ->
            Box(Modifier.weight(1f).height((64.dp * (value.toFloat() / peak.coerceAtLeast(1))).coerceAtLeast(2.dp))
                .background(if (value > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                    MaterialTheme.shapes.small))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val end = values.lastIndex
        for (i in listOf(0, if (end == 23) 12 else end / 2, end).distinct()) {
            Text(label(i), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Peak(hours: List<Long>) {
    val peak = hours.indices.maxBy { hours[it] }
    if (hours[peak] > 0) Text(stringResource(R.string.stat_peak, peak, listeningDuration(hours[peak])),
        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Records(report: ListeningReport) {
    val locale = LocalConfiguration.current.locales[0]
    SectionTitle(stringResource(R.string.stat_records))
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer,
        MaterialTheme.shapes.small).padding(horizontal = JupiterSpacing.inset, vertical = JupiterSpacing.cardVertical), verticalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
        report.longestDay?.let { (day, ms) ->
            val date = day.format(java.time.format.DateTimeFormatter.ofLocalizedDate(
                java.time.format.FormatStyle.MEDIUM).withLocale(locale))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TrackText(stringResource(R.string.stat_longest), date, Modifier.weight(1f))
                Text(listeningDuration(ms), style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        report.summary.tracks.firstOrNull()?.let { (track, count) ->
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TrackText(stringResource(R.string.stat_most), "${track.title} · ${track.artistLabel()}", Modifier.weight(1f))
                Text(count.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun GenreRankings(model: MobileModel, report: ListeningReport, browse: (Track, Category) -> Unit) {
    val total = report.summary.listenedMs
    if (total <= 0 || report.genreTimes.isEmpty()) return
    SectionTitle(stringResource(R.string.stat_distribution))
    val locale = LocalConfiguration.current.locales[0]
    val percent = remember(locale) { java.text.NumberFormat.getPercentInstance(locale) }
    val other = total - report.genreTimes.sumOf { it.second }
    val rows = if (other > 0) report.genreTimes + (stringResource(R.string.stat_other) to other)
        else report.genreTimes
    rows.forEachIndexed { index, (name, ms) ->
        val entry = report.summary.genres.getOrNull(index)
        val share = ms.toFloat() / total
        val click = if (entry != null) Modifier.focusOutline().clip(MaterialTheme.shapes.small)
            .clickable(enabled = entry.track.available, role = Role.Button) { browse(entry.track, Category.Genres) }
        else Modifier
        Row(Modifier.fillMaxWidth().then(click).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (entry != null) {
                val plays = stringResource(R.string.stat_plays) + " " + entry.plays
                Artwork(model.artwork, entry.track, Modifier.size(42.dp).semantics { contentDescription = plays }, thumbnail = true)
            } else Spacer(Modifier.size(42.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(name, Modifier.slowMarquee(), maxLines = 1, style = MaterialTheme.typography.titleSmall)
                        Text(listeningDuration(ms), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(if (share < .01f) "<1%" else percent.format(share),
                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp).clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainer)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(share).background(MaterialTheme.colorScheme.primary))
                }
            }
        }
    }
}
