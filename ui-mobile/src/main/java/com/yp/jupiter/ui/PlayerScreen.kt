package com.yp.jupiter.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.PlaybackState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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
    val state by remember(model) {
        model.playback.state.map { it.track to (it.playing || it.playWhenReady) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val track = state?.first ?: return
    val playing = state?.second == true
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val description = stringResource(R.string.open_player)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp).focusOutline().clip(shape)
            .background(if (colors.isLight) Color.White else colors.surfaceContainer)
            .border(1.dp, if (colors.isLight) colors.outline else Color(0xFF33383E), shape)
            .drawBehind {
                val y = size.height - 1.dp.toPx()
                drawLine(colors.primaryContainer, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
            }
            .onSwipe((-55).dp, action = onOpen)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Artwork(model.catalog, track, Modifier.size(44.dp), thumbnail = true)
        TrackText(track.title, track.artistLabel(), Modifier.weight(1f))
        ActionIcon(
            if (playing) JupiterIcons.Pause else JupiterIcons.Play,
            stringResource(if (playing) R.string.pause else R.string.play),
        ) { model.playback.send(PlaybackCommand.Toggle) }
    }
}

@Composable
internal fun PlayerScreen(model: MobileModel, onBack: () -> Unit, onQueue: () -> Unit) {
    val state by model.playback.state.collectAsStateWithLifecycle()
    val favorites by model.favorites.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    val colors = MaterialTheme.colorScheme
    val track = state.track
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BackAction(onBack = onBack)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                ActionIcon(JupiterIcons.ListIcon, stringResource(R.string.queue), onClick = onQueue)
            }
        }
        if (track != null) {
            Artwork(
                model.catalog, track,
                Modifier.fillMaxWidth().onSwipe(75.dp, enabled = { scroll.value == 0 }, action = onBack),
                description = stringResource(R.string.album_art),
            )
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        track.title, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        track.artistLabel(), color = colors.onSurfaceVariant, fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                ActionIcon(JupiterIcons.Heart, stringResource(R.string.favorite), active = track.id in favorites) {
                    model.favorite(track.id)
                }
            }
            Spacer(Modifier.weight(1f))
            SeekControl(state, model.playback::send)
            Transport(state, model.playback::send)
        }
    }
}

@Composable
private fun Transport(state: PlaybackState, send: (PlaybackCommand) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 18.dp),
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
            modifier = Modifier.size(64.dp).focusOutline().clip(CircleShape).background(colors.primaryContainer)
                .clickable(role = Role.Button) { send(PlaybackCommand.Toggle) }.padding(17.dp),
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

@Composable
private fun Waveform(playing: Boolean) {
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    val phase = remember { mutableFloatStateOf(0f) }
    if (playing && resumed) {
        LaunchedEffect(Unit) {
            var previous = withInfiniteAnimationFrameNanos { it }
            while (true) {
                val now = withInfiniteAnimationFrameNanos { it }
                phase.floatValue = (phase.floatValue + (now - previous) / 2_000_000_000f) % 2f
                previous = now
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val wave = remember { Path() }
    Canvas(Modifier.fillMaxWidth().padding(top = 22.dp).height(46.dp)) {
        val eased = FastOutSlowInEasing.transform(1f - abs(1f - phase.floatValue))
        val amplitude = 15.dp.toPx() * (1f - 0.6f * eased)
        val dx = size.width / 350 * 40
        val center = size.height / 2
        wave.reset()
        wave.moveTo(0f, center)
        repeat(9) { i ->
            val control = if (i % 2 == 0) center - amplitude else center + amplitude
            wave.quadraticTo((i + 0.5f) * dx, control, (i + 1) * dx, center)
        }
        if (!colors.isLight) {
            drawPath(wave, colors.primary.copy(alpha = 0.08f), style = Stroke(10.dp.toPx()))
            drawPath(wave, colors.primary.copy(alpha = 0.16f), style = Stroke(6.dp.toPx()))
        }
        drawPath(wave, colors.primary, style = Stroke(3.dp.toPx()))
    }
}
