package com.yp.jupiter.ui.feature.maintenance

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.Track
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.Pill
import com.yp.jupiter.ui.designsystem.components.SectionTitle
import com.yp.jupiter.ui.designsystem.components.slowMarquee
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.feature.track.TrackInfo
import com.yp.jupiter.ui.shared.Artwork
import com.yp.jupiter.ui.shared.TrackText
import com.yp.jupiter.ui.shared.artistLabel
import com.yp.jupiter.ui.shared.timeLabel
import com.yp.jupiter.ui.shared.trackCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*

internal fun Track.missingTags() = buildList {
    if (titleMissing || title.isBlank()) add(R.string.maintenance_title)
    if (artist.isBlank()) add(R.string.artist)
    if (album.isBlank()) add(R.string.album)
    if (genre.isBlank()) add(R.string.genre)
    if (year <= 0 && !tagsPending) add(R.string.maintenance_year)
    if (trackNumber <= 0) add(R.string.track_number)
}

private class Report(val library: LibraryView, candidates: List<List<TrackId>>) {
    val groups = candidates.map { ids -> library.ordered(ids.distinct()).filter { it.available } }
        .filter { it.size > 1 }
    val pending = library.tracks.any { it.tagsPending }
    val missing = library.tracks.mapNotNull { track ->
        track.missingTags().takeIf { it.isNotEmpty() }?.let { track to it }
    }
}

@Composable
internal fun MaintenanceScreen(model: MobileModel) {
    val result by remember(model) {
        combine(model.library.filterNot { it.loading }, model.catalog.duplicateCandidates, ::Report)
            .flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(initialValue = null)
    val report = result
    if (report == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    var tags by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    val duplicatesState = rememberLazyListState()
    val missingState = rememberLazyListState()
    val wide = LocalWideLayout.current
    val filters: @Composable () -> Unit = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(stringResource(R.string.maintenance_duplicates), !tags) { tags = false }
            Pill(stringResource(R.string.maintenance_tags), tags) { tags = true }
        }
        if (tags && report.pending) Caption(stringResource(R.string.maintenance_pending))
        if (!tags && report.groups.isNotEmpty()) Caption(stringResource(R.string.maintenance_hint))
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.section)) {
        if (wide) Column(Modifier.weight(.35f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) { filters() }
        Column(Modifier.weight(.65f)) {
            if (!wide) filters()
            LazyColumn(state = if (tags) missingState else duplicatesState,
                contentPadding = PaddingValues(vertical = 12.dp)) {
                if (tags) {
                    if (report.missing.isEmpty() && !report.pending) item { Caption(stringResource(R.string.maintenance_complete)) }
                    if (report.missing.isNotEmpty()) item { Caption(trackCount(report.missing.size)) }
                    items(report.missing, key = { it.first.id.value }) { (track, fields) ->
                        val labels = fields.map { stringResource(it) }.joinToString()
                        ReviewTrack(model, track, stringResource(R.string.maintenance_missing, labels)) { selected = track.id.value }
                    }
                } else {
                    if (report.groups.isEmpty()) item { Caption(stringResource(R.string.maintenance_unique)) }
                    else item { Caption(stringResource(R.string.matching_groups) + " · " + report.groups.size) }
                    report.groups.forEachIndexed { index, group ->
                        item { SectionTitle(stringResource(R.string.maintenance_group, index + 1) + " · " + trackCount(group.size)) }
                        items(group, key = { "group-$index-" + it.id.value }) { track ->
                            ReviewTrack(model, track, timeLabel(track.durationMs), grouped = true) { selected = track.id.value }
                        }
                    }
                }
            }
        }
    }
    selected?.let { report.library.byId[TrackId(it)] }?.let { track ->
        TrackInfo(model, track) { selected = null }
    }
}

@Composable
private fun ReviewTrack(model: MobileModel, track: Track, detail: String, grouped: Boolean = false, open: () -> Unit) {
    Surface(onClick = open, modifier = Modifier.padding(vertical = 1.dp), shape = MaterialTheme.shapes.small,
        color = if (grouped) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(horizontal = if (grouped) 10.dp else 0.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Artwork(model.artwork, track, Modifier.size(42.dp), thumbnail = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                TrackText(track.title, track.artistLabel())
                val path = listOf(track.folder.trimEnd('/'), track.fileName).filter { it.isNotEmpty() }.joinToString("/")
                if (path.isNotBlank()) Text(path, Modifier.slowMarquee(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Icon(JupiterIcons.ChevronRight, null, Modifier.size(18.dp))
        }
    }
}
