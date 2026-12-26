package com.yp.jupiter.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 18.dp, bottom = 12.dp).semantics { heading() },
    )
}

@Composable
internal fun trackCount(count: Int): String =
    androidx.compose.ui.res.pluralStringResource(R.plurals.track_count, count, count)


@Composable
internal fun TrackText(title: String, secondary: String, modifier: Modifier = Modifier, active: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            secondary, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.67.sp,
            lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun Track.artistLabel(): String = artist.ifBlank { stringResource(R.string.unknown_artist) }

@Composable
internal fun Artwork(
    catalog: Catalog,
    track: Track,
    modifier: Modifier = Modifier,
    thumbnail: Boolean = false,
    description: String? = null,
    onCoverPalette: ((CoverPalette?) -> Unit)? = null,
) {
    var edge by remember { mutableIntStateOf(0) }
    val image by produceState<ImageBitmap?>(null, track.id, track.artworkRevision, edge, track.available) {
        // Keep the outgoing full-size cover visible until the next decode completes.
        // Reused list cells must never show the previous track's thumbnail.
        if (description == null) value = null
        if (edge > 0) {
            value = withContext(Dispatchers.IO) {
                val bytes = catalog.artwork(track.id, edge) ?: return@withContext null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }
    }
    if (onCoverPalette != null) {
        val cover = image
        LaunchedEffect(cover, track.id, track.artworkRevision) {
            onCoverPalette(cover?.let { withContext(Dispatchers.Default) { coverPalette(it) } })
        }
    }
    Box(
        modifier.aspectRatio(1f)
            .onSizeChanged { edge = it.width.coerceAtMost(1024) }
            .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })
            .clip(if (thumbnail) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        if (description != null) {
            Crossfade(image, animationSpec = tween(220), label = "Player artwork") { cover ->
                cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        } else {
            image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
    }
}

@Composable
internal fun TrackList(
    model: MobileModel,
    tracks: List<Track>,
    beforeTracks: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {},
    header: @Composable () -> Unit = {},
) {
    var menuTrack by rememberSaveable { mutableStateOf<Long?>(null) }
    val wide = LocalWideLayout.current
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 18.dp)) {
        item(key = "header") { header() }
        beforeTracks()
        itemsIndexed(tracks, key = { _, track -> track.id.value }) { index, track ->
            Row(
                Modifier.fillMaxWidth().focusOutline()
                    .clickable(enabled = track.available, role = Role.Button, onClickLabel = stringResource(R.string.play)) {
                        model.play(tracks, index)
                    }
                    .padding(vertical = if (wide) 6.dp else 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Artwork(model.catalog, track, Modifier.size(48.dp), thumbnail = true)
                TrackText(
                    track.title, if (track.available) track.artistLabel() else stringResource(R.string.no_access),
                    Modifier.weight(1f),
                )
                if (wide) {
                    val muted = MaterialTheme.colorScheme.onSurfaceVariant
                    Text(
                        track.album.ifBlank { stringResource(R.string.unknown_album) },
                        Modifier.weight(.68f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = muted, style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        if (track.durationMs > 0) timeLabel(track.durationMs) else "—",
                        maxLines = 1, color = muted, style = MaterialTheme.typography.bodySmall,
                    )
                }
                ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.track_actions, track.title)) {
                    menuTrack = track.id.value
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
    }
    menuTrack?.let { id ->
        tracks.firstOrNull { it.id.value == id }?.let { TrackActions(model, it) { menuTrack = null } }
    }
}
