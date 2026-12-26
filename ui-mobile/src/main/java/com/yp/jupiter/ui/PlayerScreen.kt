package com.yp.jupiter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.PlaybackState
import com.yp.jupiter.core.Track
import kotlin.math.abs
import kotlin.math.roundToLong

// Observe the original touch without taking a drag away from the scroll container.
@Composable
private fun Modifier.onSwipe(distance: Dp, enabled: () -> Boolean = { true }, action: () -> Unit): Modifier {
    val latestAction by rememberUpdatedState(action)
    val isEnabled by rememberUpdatedState(enabled)
    return pointerInput(distance) {
        awaitEachGesture {
            val start = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val allowed = isEnabled()
            var multiTouch = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size > 1) multiTouch = true
                val finger = event.changes.firstOrNull { it.id == start.id } ?: break
                if (!finger.pressed && allowed && !multiTouch) {
                    val delta = finger.position - start.position
                    if (delta.y / distance.toPx() > 1 && abs(delta.y) > abs(delta.x)) latestAction()
                }
            } while (finger.pressed)
        }
    }
}

@Composable
internal fun MiniPlayer(model: MobileModel, onOpen: () -> Unit) {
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
            .border(1.dp, if (colors.isLight) colors.outline else Color(0xFF33383E), shape)
            .drawBehind {
                val y = size.height - 1.dp.toPx()
                val duration = song.durationMs
                if (duration > 0) {
                    val progress = (playback.value.positionMs.toFloat() / duration).coerceIn(0f, 1f)
                    drawLine(colors.primary, Offset(0f, y), Offset(size.width * progress, y), 2.dp.toPx())
                }
            }
            .onSwipe((-55).dp, action = onOpen)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Artwork(model.catalog, song, Modifier.size(44.dp), thumbnail = true)
        TrackText(song.title, song.artistLabel(), Modifier.weight(1f))
        ActionIcon(
            if (playing) JupiterIcons.Pause else JupiterIcons.Play,
            stringResource(if (playing) R.string.pause else R.string.play),
        ) { model.playback.send(PlaybackCommand.Toggle) }
    }
}

@Composable
internal fun PlayerScreen(model: MobileModel, onBack: () -> Unit, onQueue: () -> Unit) {
    val state by model.playback.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BackAction(onBack = onBack)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                ActionIcon(JupiterIcons.ListIcon, stringResource(R.string.queue), onClick = onQueue)
            }
        }
        val track = state.track ?: return@Column
        val settings by model.settings.collectAsStateWithLifecycle()
        val showSpectrum = settings.visualizationEnabled
        var palette by remember(track.id, track.artworkRevision, showSpectrum) {
            mutableStateOf<CoverPalette?>(null)
        }
        val onPalette: ((CoverPalette?) -> Unit)? = if (showSpectrum) { colors -> palette = colors } else null
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val wide = maxWidth >= 560.dp && (maxWidth > maxHeight || maxWidth >= 800.dp)
            if (wide) {
                val compact = maxHeight < 300.dp
                val edge = minOf(maxHeight, (maxWidth - 32.dp) * .46f, 440.dp)
                Row(
                    Modifier.widthIn(max = 960.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerCover(model, track, edge, onBack, onPalette)
                    Column(
                        Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                    ) {
                        TrackDetails(model, track)
                        if (showSpectrum) PlayerVisualization(model.playback, state, if (compact) 36.dp else 64.dp, palette)
                        SeekControl(state, model.playback::send)
                        Transport(state, model.playback::send, compact = compact)
                    }
                }
            } else {
                // Keep the controls within reach on short screens. Large text can still scroll.
                val scroll = rememberScrollState()
                val visualHeight = if (!showSpectrum) 0.dp else (maxHeight * .11f).coerceIn(40.dp, 86.dp)
                val edge = minOf(maxWidth, (maxHeight - 260.dp - visualHeight).coerceAtLeast(144.dp), 560.dp)
                Column(
                    Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(scroll).padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!showSpectrum) Spacer(Modifier.weight(1f))
                    PlayerCover(model, track, edge, onBack, onPalette) { scroll.value == 0 }
                    Spacer(Modifier.height(18.dp))
                    TrackDetails(model, track)
                    Spacer(Modifier.weight(if (!showSpectrum) .5f else 1f))
                    if (showSpectrum) PlayerVisualization(model.playback, state, visualHeight, palette)
                    SeekControl(state, model.playback::send)
                    Transport(state, model.playback::send)
                }
            }
        }
    }
}

@Composable
private fun PlayerCover(
    model: MobileModel, track: Track, edge: Dp, onBack: () -> Unit, onPalette: ((CoverPalette?) -> Unit)?,
    canDismiss: () -> Boolean = { true },
) {
    Artwork(
        model.catalog, track,
        Modifier.size(edge).onSwipe(75.dp, enabled = canDismiss, action = onBack),
        description = stringResource(R.string.album_art),
        onCoverPalette = onPalette,
    )
}

@Composable
private fun TrackDetails(model: MobileModel, track: Track) {
    val favorites by model.favorites.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                track.title, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
            )
            Text(
                track.artistLabel(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        val liked = track.id in favorites
        ActionIcon(if (liked) JupiterIcons.HeartFilled else JupiterIcons.Heart, stringResource(R.string.favorite), active = liked) {
            model.favorite(track.id)
        }
    }
}

@Composable
private fun Transport(state: PlaybackState, send: (PlaybackCommand) -> Unit, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = if (compact) 6.dp else 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionIcon(JupiterIcons.Shuffle, stringResource(R.string.shuffle), active = state.queue.shuffle) {
            send(PlaybackCommand.ToggleShuffle)
        }
        ActionIcon(JupiterIcons.SkipBack, stringResource(R.string.previous)) { send(PlaybackCommand.Previous) }
        val canPause = state.playing || state.playWhenReady
        Icon(
            if (canPause) JupiterIcons.Pause else JupiterIcons.Play,
            stringResource(if (canPause) R.string.pause else R.string.play),
            modifier = Modifier.size(64.dp).focusOutline()
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(colors.primaryContainer.copy(alpha = .24f), Color.Transparent),
                            radius = size.width * .78f,
                        ),
                        radius = size.width * .78f,
                    )
                }.clip(CircleShape).background(colors.primaryContainer).accentOutline(colors)
                .clickable(role = Role.Button) { send(PlaybackCommand.Toggle) }.padding(17.dp).controlFeedback(canPause),
            tint = colors.onPrimaryContainer,
        )
        ActionIcon(JupiterIcons.SkipForward, stringResource(R.string.next)) { send(PlaybackCommand.Next) }
        ActionIcon(JupiterIcons.Repeat, stringResource(R.string.repeat), active = state.queue.repeat) {
            send(PlaybackCommand.ToggleRepeat)
        }
    }
}

internal fun timeLabel(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

@Composable
private fun SeekControl(state: PlaybackState, send: (PlaybackCommand) -> Unit) {
    val entry = state.queue.current
    val duration = state.track?.durationMs ?: 0L
    var dragging by remember(entry) { mutableStateOf<Float?>(null) }
    val position = dragging?.let { (it * duration).roundToLong() } ?: state.positionMs
    val fraction = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    JupiterSlider(
        value = dragging ?: fraction,
        range = 0f..1f,
        enabled = duration > 0 && entry != null,
        label = stringResource(R.string.seek),
        description = timeLabel(position),
        onChange = { dragging = it },
        onFinish = {
            val final = dragging
            if (entry != null && final != null) send(PlaybackCommand.Seek(entry, (final * duration).roundToLong()))
            dragging = null
        },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(timeLabel(position), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(timeLabel(duration), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JupiterSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    label: String,
    description: String,
    steps: Int = 0,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    Slider(
        value = value, valueRange = range, enabled = enabled, steps = steps,
        onValueChange = onChange, onValueChangeFinished = onFinish,
        modifier = Modifier.fillMaxWidth().focusOutline().semantics {
            contentDescription = label
            stateDescription = description
        },
        thumb = { Box(Modifier.size(16.dp).background(colors.primary, CircleShape)) },
        track = {
            Box(Modifier.fillMaxWidth().height(5.dp).background(colors.onSurfaceVariant.copy(alpha = 0.5f), CircleShape)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.primary, CircleShape))
            }
        },
    )
}
