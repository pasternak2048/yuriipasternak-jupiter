package com.yp.jupiter.ui.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.designsystem.theme.isLight

@Composable
internal fun MiniPlayer(model: MobileModel, expanded: Boolean, onOpen: () -> Unit) {
    val playback = model.playback.state.collectAsStateWithLifecycle()
    val track by remember(playback) { derivedStateOf { playback.value.track } }
    val playing by remember(playback) {
        derivedStateOf { playback.value.playing || playback.value.playWhenReady }
    }
    val song = track ?: return
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val description = stringResource(R.string.open_player)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp).focusOutline().clip(shape)
            .background(if (colors.isLight) Color.White else colors.surfaceContainer)
            .background(colors.primary.copy(alpha = if (colors.isLight) .025f else .05f))
            .border(1.dp, if (colors.isLight) colors.outline else Color(0xFF33383E), shape)
            .drawBehind {
                val y = size.height - 2.dp.toPx()
                val duration = song.durationMs
                if (duration > 0) {
                    val progress = (playback.value.positionMs.toFloat() / duration).coerceIn(0f, 1f)
                    drawLine(colors.primary, Offset(0f, y), Offset(size.width * progress, y), 3.dp.toPx())
                }
            }
            .onSwipe(model, (-55).dp, action = onOpen)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 8.dp, vertical = if (LocalWideLayout.current) 2.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (expanded) JupiterSpacing.subtitle else JupiterSpacing.related),
    ) {
        Artwork(model.artwork, song, Modifier.size(44.dp), thumbnail = true, animateCover = true)
        if (expanded) Spacer(Modifier.width(5.dp))
        TrackText(song.title, song.artistLabel(), Modifier.weight(1f), scrollTitle = true)
        if (expanded) PlayingBars(playing)
        if (expanded) ActionIcon(JupiterIcons.SkipBack, stringResource(R.string.previous)) {
            model.playback.send(PlaybackCommand.Previous)
        }
        ActionIcon(
            if (playing) JupiterIcons.Pause else JupiterIcons.Play,
            stringResource(if (playing) R.string.pause else R.string.play),
        ) { model.playback.send(PlaybackCommand.Toggle) }
        if (expanded) ActionIcon(JupiterIcons.SkipForward, stringResource(R.string.next)) {
            model.playback.send(PlaybackCommand.Next)
        }
    }
}
