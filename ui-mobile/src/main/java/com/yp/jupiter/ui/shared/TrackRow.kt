package com.yp.jupiter.ui.shared

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.playbackTitle
import com.yp.jupiter.ui.designsystem.components.slowMarquee
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout

@Composable
internal fun trackCount(count: Int): String =
    androidx.compose.ui.res.pluralStringResource(R.plurals.track_count, count, count)

@Composable
internal fun trackRowPadding() = if (LocalWideLayout.current) 6.dp else 11.dp

@Composable
internal fun TrackText(title: String, secondary: String, modifier: Modifier = Modifier, active: Boolean = false, scrollTitle: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(JupiterSpacing.subtitle)) {
        Text(
            title, modifier = if (scrollTitle) Modifier.playbackTitle() else Modifier.slowMarquee(),
            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            secondary, modifier = if (scrollTitle) Modifier.playbackTitle(artist = true) else Modifier.slowMarquee(),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun Track.artistLabel(): String = artist.ifBlank { stringResource(R.string.unknown_artist) }

internal fun timeLabel(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

@Composable
internal fun TrackHeader(model: MobileModel, track: Track) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Artwork(model.artwork, track, Modifier.size(56.dp), thumbnail = true)
        TrackText(track.title, track.artistLabel(), Modifier.weight(1f).semantics { heading() })
    }
}
