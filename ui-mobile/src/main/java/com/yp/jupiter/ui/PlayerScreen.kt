package com.yp.jupiter.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.basicMarquee
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.text
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.PlaybackState
import com.yp.jupiter.core.Track
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.roundToInt

// Lock direction after touch slop. Vertical artwork drags still belong to the scroll container.
@Composable
private fun Modifier.onSwipe(
    model: MobileModel,
    distance: Dp,
    enabled: () -> Boolean = { true },
    action: () -> Unit,
): Modifier {
    val latestAction by rememberUpdatedState(action)
    val isEnabled by rememberUpdatedState(enabled)
    return pointerInput(distance, model) {
        awaitEachGesture {
            val start = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val allowed = isEnabled()
            var horizontal: Boolean? = null
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.singleOrNull() ?: break
                if (finger.id != start.id || finger.isConsumed) break
                val delta = finger.position - start.position
                if (horizontal == null && delta.getDistance() > viewConfiguration.touchSlop) {
                    horizontal = abs(delta.x) > abs(delta.y) * 1.25f
                }
                // Cancel any pending tap on the mini-player, including its transport buttons.
                if (horizontal == true || (horizontal != null && distance < 0.dp)) finger.consume()
                if (!finger.pressed) {
                    if (horizontal == true && abs(delta.x) >= 56.dp.toPx() && abs(delta.x) > abs(delta.y) * 1.25f) {
                        model.playback.send(if (delta.x < 0f) PlaybackCommand.Next else PlaybackCommand.Previous)
                    } else if (horizontal == false && allowed && delta.y / distance.toPx() > 1 && abs(delta.y) > abs(delta.x)) {
                        latestAction()
                    }
                }
            } while (finger.pressed)
        }
    }
}

@Composable
internal fun Modifier.playbackTitle(artist: Boolean = false): Modifier {
    if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return this
    var viewport by remember { mutableIntStateOf(0) }
    var natural by remember { mutableIntStateOf(0) }
    // Measure on both sides of the marquee. Short titles need neither a mask nor an offscreen buffer.
    return onSizeChanged { viewport = it.width }
        .graphicsLayer {
            compositingStrategy = if (natural > viewport) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
        .drawWithCache {
            val mask = if (natural > viewport && size.width > 0) {
                val edge = (10.dp.toPx() / size.width).coerceAtMost(.3f)
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = .55f), edge * .55f to Color.Black,
                    1f - edge to Color.Black, 1f to Color.Transparent,
                )
            } else null
            onDrawWithContent {
                drawContent()
                if (mask != null) drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }
        .basicMarquee(
            iterations = Int.MAX_VALUE, initialDelayMillis = if (artist) 3000 else 1800, repeatDelayMillis = 1800,
            velocity = if (artist) 22.dp else 28.dp,
        )
        .onSizeChanged { natural = it.width }
}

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

@Composable
internal fun PlayerScreen(model: MobileModel, onBack: () -> Unit, browse: (Track, Category) -> Unit, openSound: () -> Unit, openLyrics: () -> Unit = {}) {
    val playback = model.playback.state.collectAsStateWithLifecycle()
    // Position ticks only invalidate the seek control, not artwork, gestures or transport.
    val state by remember(playback) {
        derivedStateOf(structuralEqualityPolicy()) { playback.value.copy(positionMs = 0L) }
    }
    Column(Modifier.fillMaxSize()) {
        val track = state.track ?: return@Column
        val settings by model.settings.collectAsStateWithLifecycle()
        val showSpectrum = settings.visualizationEnabled && !state.remote
        var palette by remember(track.id, track.artworkRevision) {
            mutableStateOf<CoverPalette?>(null)
        }
        val onPalette: (CoverPalette?) -> Unit = { palette = it }
        val colors = MaterialTheme.colorScheme
        val light = colors.isLight
        val tint = remember(palette, light) { palette?.colors(light)?.firstOrNull() } ?: colors.primary
        val ambient = animateColorAsState(tint, tween(420), label = "Cover light")
        BoxWithConstraints(
            Modifier.fillMaxWidth().weight(1f).drawWithCache {
                // A single soft, stationary pool of light. No spectrum subscription or frame loop.
                val wide = size.width > size.height
                val center = Offset(size.width * (if (wide) .4f else .5f), size.height * .5f)
                val radius = size.height * .5f
                val glow = ambient.value.copy(alpha = if (light) .11f else .19f)
                val brush = Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), center, radius.coerceAtLeast(1f))
                onDrawBehind {
                    if (radius > 0f) {
                        scale(size.width * .85f / radius, 1f, center) {
                            drawCircle(brush, radius, center)
                        }
                    }
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            val wide = maxWidth >= 560.dp && (maxWidth > maxHeight || maxWidth >= 800.dp)
            if (wide) {
                val compact = maxHeight < 300.dp
                // Keep the cover clear of the gesture edge without shrinking the transport pane.
                val inset = (maxHeight * .045f).coerceAtMost(16.dp)
                val edge = minOf(maxHeight - inset * 2, (maxWidth - JupiterSpacing.section) * .46f, 440.dp)
                Row(
                    Modifier.widthIn(max = 960.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.section, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerCover(model, track, edge, onBack, onPalette)
                    Column(
                        Modifier.widthIn(max = 460.dp).fillMaxWidth()
                            .heightIn(min = if (showSpectrum) 0.dp else edge)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        if (!showSpectrum) Spacer(Modifier.weight(.18f))
                        TrackDetails(model, track, browse, openSound, openLyrics)
                        if (showSpectrum) {
                            PlayerVisualization(model.playback, state, if (compact) 36.dp else 64.dp, palette)
                        } else {
                            Spacer(Modifier.weight(.37f))
                        }
                        SeekControl(playback, state, model.playback::send)
                        if (!showSpectrum) Spacer(Modifier.weight(.22f))
                        Transport(state, model.playback::send, compact = compact)
                        if (!showSpectrum) Spacer(Modifier.weight(.23f))
                    }
                }
            } else {
                // Keep the controls within reach on short screens. Large text can still scroll.
                val scroll = rememberScrollState()
                val visualHeight = if (!showSpectrum) 0.dp else (maxHeight * .11f).coerceIn(40.dp, 86.dp)
                val detailGap = if (showSpectrum) JupiterSpacing.card else JupiterSpacing.section
                val edge = minOf(maxWidth, (maxHeight - 246.dp - detailGap - visualHeight).coerceAtLeast(144.dp), 560.dp)
                Column(
                    Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(scroll).padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.weight(if (showSpectrum) .48f else .26f))
                    PlayerCover(model, track, edge, onBack, onPalette) { scroll.value == 0 }
                    Spacer(Modifier.height(detailGap))
                    TrackDetails(model, track, browse, openSound, openLyrics)
                    Spacer(Modifier.weight(if (showSpectrum) 1f else .52f))
                    if (showSpectrum) PlayerVisualization(model.playback, state, visualHeight, palette)
                    SeekControl(playback, state, model.playback::send)
                    if (!showSpectrum) Spacer(Modifier.weight(.22f))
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
        model.artwork, track,
        Modifier.size(edge).onSwipe(model, 75.dp, enabled = canDismiss, action = onBack),
        description = stringResource(R.string.album_art),
        onCoverPalette = onPalette,
    )
}

@Composable
private fun TrackDetails(model: MobileModel, track: Track, browse: (Track, Category) -> Unit, openSound: () -> Unit, openLyrics: () -> Unit = {}) {
    val favorites by model.favorites.collectAsStateWithLifecycle()
    // Reserve the same metadata height as before scrolling titles.
    val typography = MaterialTheme.typography
    val detailsHeight = with(LocalDensity.current) {
        typography.titleMedium.lineHeight.toDp() * 2 + typography.bodyLarge.lineHeight.toDp() + 6.dp
    }
    Row(Modifier.fillMaxWidth().heightIn(min = detailsHeight), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.playbackTitle().semantics { heading() },
            )
            Row(
                Modifier.focusOutline().clickable(
                    onClickLabel = stringResource(R.string.go_artist), role = Role.Button,
                ) { browse(track, Category.Artists) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = MaterialTheme.colorScheme.onSurfaceVariant
                Text(track.artistLabel(), Modifier.weight(1f, fill = false).playbackTitle(artist = true), color = ink,
                    style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        var actions by rememberSaveable(track.id.value) { mutableStateOf(false) }
        if (actions) TrackActions(model, track, browse = browse, openSound = openSound, openLyrics = openLyrics) { actions = false }
        val liked = track.id in favorites
        ActionIcon(if (liked) JupiterIcons.HeartFilled else JupiterIcons.Heart, stringResource(R.string.favorite), active = liked) {
            model.favorite(track.id)
        }
        ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.track_actions, track.title)) {
            actions = true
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
        Box(contentAlignment = Alignment.Center) {
            ModeBackground(state.queue.shuffle)
            ActionIcon(JupiterIcons.Shuffle, stringResource(R.string.shuffle), active = state.queue.shuffle) {
                send(PlaybackCommand.ToggleShuffle)
            }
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
        Box(contentAlignment = Alignment.Center) {
            ModeBackground(state.queue.repeat || state.queue.repeatOne)
            val label = when {
                state.queue.repeatOne -> R.string.repeat_one
                state.queue.repeat -> R.string.repeat_all
                else -> R.string.repeat
            }
            ActionIcon(JupiterIcons.Repeat, stringResource(label), active = state.queue.repeat) {
                send(PlaybackCommand.ToggleRepeat)
            }
            if (state.queue.repeatOne) {
                Text("1", Modifier.clearAndSetSemantics {}, fontSize = 10.sp,
                    lineHeight = 11.sp, fontWeight = FontWeight.Bold, color = colors.primary)
            }
        }
    }
}

@Composable
private fun ModeBackground(active: Boolean) {
    if (active) Box(Modifier.size(38.dp).background(
        MaterialTheme.colorScheme.primary.copy(alpha = .16f), CircleShape,
    ).border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .4f), CircleShape))
}

internal fun timeLabel(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

@Composable
private fun SeekControl(playback: State<PlaybackState>, state: PlaybackState, send: (PlaybackCommand) -> Unit) {
    val entry = state.queue.current
    val duration = state.track?.durationMs ?: 0L
    var dragging by remember(entry) { mutableStateOf<Float?>(null) }
    val seconds by remember(playback, entry, duration) {
        derivedStateOf(structuralEqualityPolicy()) {
            (dragging?.let { (it * duration).roundToLong() } ?: playback.value.positionMs) / 1000L
        }
    }
    // Read the clock only in the label, semantics and (while seeking) preview.
    val elapsed = remember(playback, entry, duration) { derivedStateOf { timeLabel(seconds * 1000L) } }
    val total = remember(duration) { timeLabel(duration) }
    val timeStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
    // Keep thumb and preview redraws local, including while scrubbing.
    Box(Modifier.fillMaxWidth().graphicsLayer()) {
        SeekSlider(
            playback = playback, duration = duration, dragging = dragging,
            enabled = duration > 0 && entry != null,
            description = elapsed,
            onChange = { dragging = it },
            onFinish = {
                val final = dragging
                if (entry != null && final != null) send(PlaybackCommand.Seek(entry, (final * duration).roundToLong()))
                dragging = null
            },
        )
        dragging?.let { progress ->
            // Overlay the slider without changing the player's height or intercepting touches.
            Text(
                elapsed.value,
                modifier = Modifier.matchParentSize().layout { measurable, bounds ->
                    val bubble = measurable.measure(bounds.copy(minWidth = 0, minHeight = 0))
                    val radius = SeekThumbSize.toPx() / 2
                    val center = radius + progress * (bounds.maxWidth - 2 * radius)
                    val left = (center - bubble.width / 2f).roundToInt().coerceIn(0, bounds.maxWidth - bubble.width)
                    layout(bounds.maxWidth, bounds.maxHeight) {
                        bubble.placeRelative(left, bounds.maxHeight / 2 - 16.dp.roundToPx() - bubble.height)
                    }
                }.testTag("seek_preview").background(MaterialTheme.colorScheme.inverseSurface, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.inverseOnSurface,
                style = timeStyle, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ElapsedTime(elapsed, timeStyle)
        Text(total, color = MaterialTheme.colorScheme.onSurfaceVariant, style = timeStyle)
    }
}

@Composable
private fun ElapsedTime(elapsed: State<String>, style: androidx.compose.ui.text.TextStyle) {
    // Tabular digits only change the label's width when the minute count grows.
    val length by remember(elapsed) { derivedStateOf { elapsed.value.length } }
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Text("0".repeat(length - 3) + ":00", Modifier.graphicsLayer()
        .clearAndSetSemantics { text = AnnotatedString(elapsed.value) }
        .drawWithContent {
            drawText(measurer, elapsed.value, style = style.copy(color = ink), maxLines = 1, softWrap = false)
        }, style = style)
}

// Only the thumb and track need sub-second playback updates.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekSlider(
    playback: State<PlaybackState>, duration: Long, dragging: Float?, enabled: Boolean,
    description: State<String>, onChange: (Float) -> Unit, onFinish: () -> Unit,
) {
    fun progress() = if (duration > 0L) {
        (playback.value.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    } else 0f
    val slider = remember(playback, duration) { SliderState(dragging ?: progress()) }
    slider.onValueChange = onChange
    slider.onValueChangeFinished = onFinish
    // Keep Material's gesture and key handling, but avoid laying out its thumb on
    // every passive playback tick. Sync before input and while keyboard-focused.
    var focused by remember { mutableStateOf(false) }
    if (dragging != null) slider.value = dragging
    else if (focused) LaunchedEffect(slider) {
        snapshotFlow { progress() }.collect { slider.value = it }
    }
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.seek)
    Slider(
        state = slider, enabled = enabled,
        modifier = Modifier.fillMaxWidth().focusOutline()
            .onFocusChanged { focused = it.isFocused }
            .pointerInput(slider) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    slider.value = progress()
                }
            }
            .semantics {
                contentDescription = label
                stateDescription = description.value
                progressBarRangeInfo = ProgressBarRangeInfo(dragging ?: progress(), 0f..1f)
                setProgress { value ->
                    if (!enabled || !value.isFinite()) return@setProgress false
                    onChange(value.coerceIn(0f, 1f))
                    onFinish()
                    true
                }
            },
        thumb = { Spacer(Modifier.size(SeekThumbSize)) },
        track = {
            Box(Modifier.fillMaxWidth().height(5.dp).drawBehind {
                val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                drawRoundRect(colors.onSurfaceVariant.copy(alpha = .5f), cornerRadius = radius)
                val width = size.width * (dragging ?: progress())
                val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                val x = if (rtl) size.width - width else 0f
                drawRoundRect(colors.primary, Offset(x, 0f), size.copy(width = width), radius)
                drawCircle(colors.primary, SeekThumbSize.toPx() / 2, Offset(if (rtl) x else width, center.y))
            })
        },
    )
}

private val SeekThumbSize = 16.dp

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
        thumb = { Box(Modifier.size(SeekThumbSize).background(colors.primary, CircleShape)) },
        track = {
            Box(Modifier.fillMaxWidth().height(5.dp).background(colors.onSurfaceVariant.copy(alpha = 0.5f), CircleShape)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.primary, CircleShape))
            }
        },
    )
}
