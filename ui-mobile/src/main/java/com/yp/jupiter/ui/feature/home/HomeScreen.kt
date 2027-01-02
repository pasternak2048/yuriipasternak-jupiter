package com.yp.jupiter.ui.feature.home

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.SectionTitle
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.components.slowMarquee
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.feature.library.Category
import com.yp.jupiter.ui.feature.statistics.ListeningStatistics
import com.yp.jupiter.ui.feature.track.TrackActions
import com.yp.jupiter.ui.feature.track.TrackList
import com.yp.jupiter.ui.shared.Artwork
import com.yp.jupiter.ui.shared.MiniPlayer
import com.yp.jupiter.ui.shared.TrackText
import com.yp.jupiter.ui.shared.artistLabel
import kotlin.math.roundToInt

internal enum class Shelf(@StringRes val title: Int) {
    Recent(R.string.recently_played),
    Added(R.string.recently_added),
    Popular(R.string.most_played),
    Statistics(R.string.listening_statistics),
}

@Composable
internal fun HomeScreen(
    model: MobileModel,
    expanded: Boolean,
    onOpen: () -> Unit,
    onAll: (Shelf, Long?) -> Unit,
) {
    val home by model.home.shelves.collectAsStateWithLifecycle()
    val playback = model.playback.state.collectAsStateWithLifecycle()
    val current by remember(playback) { derivedStateOf { playback.value.track } }
    val list = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val song = current
        // Diversify the preview without changing the chronological shelf or playback order.
        val preview = remember(home) {
            val featured = home.releases.take(3).mapNotNull { it.firstOrNull()?.id }
            home.recent.take(16).withIndex().filterNot { it.value.id in featured }.take(10)
                .takeIf { it.size >= 3 } ?: home.recent.take(10).withIndex().toList()
        }
        val contentWidth = maxWidth - 40.dp
        val split = song != null && contentWidth >= 620.dp && maxHeight >= 248.dp &&
            contentWidth > maxHeight && LocalDensity.current.fontScale <= 1.25f
        val hasMiniPlayer = song != null && !split
        var playerHeight by remember { mutableIntStateOf(0) }
        val inset = if (hasMiniPlayer) with(LocalDensity.current) { playerHeight.toDp() } else 0.dp
        Row(Modifier.fillMaxSize().padding(horizontal = if (split) JupiterSpacing.screen else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.screen)) {
            if (split && song != null) {
                Box(Modifier.weight(.38f).fillMaxHeight()) { HomeFeature(model, song, true, onOpen) }
            }
            Box(Modifier.weight(.62f).fillMaxHeight().clipToBounds()) {
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = if (split) 0.dp else JupiterSpacing.screen),
                    state = list, contentPadding = PaddingValues(bottom = JupiterSpacing.screen + inset),
                ) {
                    if (!split && song != null) {
                        item("playing") { HomeFeature(model, song, false, onOpen) }
                    } else if (song == null && home.added.isNotEmpty()) {
                        item("shuffle") {
                            FilledTonalButton(
                                onClick = { model.play(home.added, shuffled = true) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(JupiterIcons.Shuffle, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.shuffle_all))
                            }
                        }
                    }
                    if (home.recent.isNotEmpty()) item("recent") {
                        Covers(Shelf.Recent, preview.size, preview.size < home.recent.size, { onAll(Shelf.Recent, null) }) { index, width ->
                            val (position, track) = preview[index]
                            CoverTile(model, track, width, false) { model.play(home.recent, position) }
                        }
                    }
                    if (home.releases.isNotEmpty()) item("added") {
                        Covers(Shelf.Added, home.releases.size, home.added.size > home.releases.size,
                            { onAll(Shelf.Added, null) }) { index, width ->
                            val release = home.releases[index]
                            val track = release.first()
                            CoverTile(model, track, width, release.size > 1) {
                                if (release.size > 1) onAll(Shelf.Added, track.id.value)
                                else model.play(home.added, home.added.indexOf(track))
                            }
                        }
                    }
                    if (home.popular.isNotEmpty()) {
                        item("popular") {
                            ShelfHeader(Shelf.Popular, home.popular.size > 5) { onAll(Shelf.Popular, null) }
                        }
                        itemsIndexed(home.popular.take(5), key = { _, track -> track.id.value }) { index, track ->
                            var menu by rememberSaveable { mutableStateOf(false) }
                            Row(
                                Modifier.fillMaxWidth().focusOutline().clickable(role = Role.Button) {
                                    model.play(home.popular, index)
                                }.padding(vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card),
                            ) {
                                Text((index + 1).toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Artwork(model.artwork, track, Modifier.size(48.dp), thumbnail = true)
                                TrackText(track.title, track.artistLabel(), Modifier.weight(1f), active = track.id == song?.id)
                                ActionIcon(JupiterIcons.EllipsisVertical, stringResource(R.string.track_actions, track.title)) {
                                    menu = true
                                }
                            }
                            if (menu) TrackActions(model, track) { menu = false }
                        }
                    }
                }
                if (hasMiniPlayer) {
                    HomePlayerOverlay(model, list, expanded, onOpen, Modifier.align(Alignment.BottomCenter)
                        .onSizeChanged { playerHeight = it.height })
                }
            }
        }
    }
}

@Composable
private fun HomePlayerOverlay(
    model: MobileModel, list: LazyListState, expanded: Boolean, onOpen: () -> Unit, modifier: Modifier,
) {
    val visible by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    val reveal by animateFloatAsState(
        if (visible) 1f else 0f, tween(if (visible) 200 else 180), label = "Home player",
    )
    // Keep the feed viewport fixed. Only place the player during the slide, with no
    // hidden touch or accessibility target once it leaves the screen.
    val playerModifier = if (visible) modifier else modifier.clearAndSetSemantics {}
    Box(playerModifier.layout { measurable, constraints ->
        val player = measurable.measure(constraints)
        layout(player.width, player.height) {
            val shown = (player.height * reveal).roundToInt()
            if (shown > 0) player.placeRelativeWithLayer(0, player.height - shown)
        }
    }.background(MaterialTheme.colorScheme.surface)) {
        MiniPlayer(model, expanded, onOpen)
    }
}

@Composable
private fun Covers(
    shelf: Shelf, count: Int, grouped: Boolean, onAll: () -> Unit,
    tile: @Composable (Int, Dp) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = JupiterSpacing.card
        val width = ((maxWidth - gap * 2) / 2.3f).coerceIn(96.dp, 154.dp)
        Column {
            ShelfHeader(shelf, grouped || (width + gap) * count - gap > this@BoxWithConstraints.maxWidth, onAll)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(gap)) {
                items(minOf(10, count)) { tile(it, width) }
            }
        }
    }
}

@Composable
private fun CoverTile(model: MobileModel, track: Track, width: Dp, album: Boolean, play: () -> Unit) {
    Column(Modifier.width(width).focusOutline().clip(MaterialTheme.shapes.small).clickable(
        role = Role.Button, onClickLabel = if (album) null else stringResource(R.string.play), onClick = play,
    )) {
        Artwork(model.artwork, track, Modifier.fillMaxWidth())
        TrackText(
            if (album) track.album else track.title,
            if (album && track.albumArtist.isNotBlank()) track.albumArtist else track.artistLabel(),
            Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun ShelfHeader(shelf: Shelf, more: Boolean, onAll: () -> Unit) {
    val title = stringResource(shelf.title)
    Row(Modifier.fillMaxWidth().padding(top = JupiterSpacing.actionHeadingTop).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).slowMarquee().semantics { heading() }, maxLines = 1, style = MaterialTheme.typography.titleSmall)
        if (more) {
            Row(
                Modifier.heightIn(min = 48.dp).focusOutline().clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button, onClickLabel = title, onClick = onAll)
                    .padding(vertical = 7.dp).background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)
                    .padding(start = 12.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.all_tracks), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge)
                Icon(JupiterIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
internal fun ShelfScreen(model: MobileModel, shelf: Shelf, albumId: Long?, browse: (Track, Category) -> Unit) {
    val home by model.home.shelves.collectAsStateWithLifecycle()
    val album = remember(home.releases, albumId) {
        if (albumId == null) null else home.releases.firstOrNull { tracks -> tracks.any { it.id.value == albumId } }
    }
    val tracks = when (shelf) {
        Shelf.Statistics -> return ListeningStatistics(model, browse)
        Shelf.Recent -> home.recent
        Shelf.Added -> album ?: home.added
        Shelf.Popular -> home.popular
    }
    TrackList(model, tracks) { SectionTitle(album?.first()?.album ?: stringResource(shelf.title)) }
}
