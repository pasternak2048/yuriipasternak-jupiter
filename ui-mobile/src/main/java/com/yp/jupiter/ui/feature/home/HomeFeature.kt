package com.yp.jupiter.ui.feature.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.controlFeedback
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.components.playbackTitle
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterMotion
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.accentOutline
import com.yp.jupiter.ui.designsystem.theme.isLight
import com.yp.jupiter.ui.shared.Artwork
import com.yp.jupiter.ui.shared.CoverPalette
import com.yp.jupiter.ui.shared.artistLabel
import com.yp.jupiter.ui.shared.timeLabel

@Composable
internal fun HomeFeature(model: MobileModel, track: Track, wide: Boolean, onOpen: () -> Unit) {
    val playback = model.playback.state.collectAsStateWithLifecycle()
    val playing by remember(playback) {
        derivedStateOf { playback.value.playing || playback.value.playWhenReady }
    }
    val colors = MaterialTheme.colorScheme
    var palette by remember(track.id, track.artworkRevision) { mutableStateOf<CoverPalette?>(null) }
    val tint = remember(palette, colors.isLight) { palette?.colors(colors.isLight)?.firstOrNull() }
    val ambient = animateColorAsState(tint ?: colors.primary, tween(JupiterMotion.ambient), label = "Home artwork tint")
    val cover: @Composable (Dp) -> Unit = { edge ->
        Artwork(
            model.artwork, track,
            Modifier.size(edge).focusOutline().clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClick = onOpen),
            description = stringResource(R.string.open_player),
            onCoverPalette = { palette = it },
        )
    }
    BoxWithConstraints(
        (if (wide) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .clip(MaterialTheme.shapes.small)
            .background(colors.surfaceContainer)
            .drawWithCache {
                val wash = Brush.linearGradient(listOf(
                    ambient.value.copy(alpha = if (colors.isLight) .16f else .25f),
                    ambient.value.copy(alpha = .025f),
                ))
                onDrawBehind { drawRect(wash) }
            }
            .padding(12.dp),
    ) {
        val fontScale = LocalDensity.current.fontScale
        val stacked = wide && maxHeight >= 154.dp + 72.dp * fontScale
        val details: @Composable () -> Unit = {
            Column(horizontalAlignment = if (stacked) Alignment.CenterHorizontally else Alignment.Start) {
                Text(
                    track.title, modifier = Modifier.playbackTitle(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    track.artistLabel(), modifier = Modifier.playbackTitle(artist = true), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (track.durationMs > 0) {
                    val seconds by remember(playback) { derivedStateOf { playback.value.positionMs / 1000 } }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.related),
                    ) {
                        Spacer(
                            Modifier.weight(1f).height(4.dp).background(colors.onSurface.copy(alpha = .16f), CircleShape)
                                .drawBehind {
                                    val fraction = (playback.value.positionMs.toFloat() / track.durationMs).coerceIn(0f, 1f)
                                    drawRoundRect(colors.primary, size = size.copy(width = size.width * fraction),
                                        cornerRadius = CornerRadius(size.height / 2))
                                },
                        )
                        Text(timeLabel(seconds * 1000), style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                        ), color = colors.onSurfaceVariant)
                    }
                }
                Row(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ActionIcon(JupiterIcons.SkipBack, stringResource(R.string.previous)) {
                        model.playback.send(PlaybackCommand.Previous)
                    }
                    Icon(
                        if (playing) JupiterIcons.Pause else JupiterIcons.Play,
                        stringResource(if (playing) R.string.pause else R.string.play),
                        Modifier.size(48.dp).focusOutline().clip(CircleShape)
                            .background(colors.primaryContainer).accentOutline(colors)
                            .clickable(role = Role.Button) { model.playback.send(PlaybackCommand.Toggle) }
                            .padding(12.dp).controlFeedback(playing),
                        tint = colors.onPrimaryContainer,
                    )
                    ActionIcon(JupiterIcons.SkipForward, stringResource(R.string.next)) {
                        model.playback.send(PlaybackCommand.Next)
                    }
                }
            }
        }
        if (stacked) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.weight(1f).padding(bottom = 8.dp)) {
                    cover(minOf(maxWidth, maxHeight))
                }
                details()
            }
        } else {
            val edge = (maxWidth - 156.dp).coerceIn(48.dp, 120.dp)
            Row(
                Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card),
            ) {
                cover(edge)
                details()
            }
        }
    }
}
