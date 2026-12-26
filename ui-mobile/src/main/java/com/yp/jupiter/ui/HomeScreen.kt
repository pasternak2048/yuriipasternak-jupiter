package com.yp.jupiter.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.Track
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal enum class Shelf(@StringRes val title: Int, @StringRes val hint: Int) {
    Continue(R.string.continue_listening, R.string.continue_hint),
    Recent(R.string.recently_played, R.string.recent_hint),
    Added(R.string.recently_added, R.string.added_hint),
    Popular(R.string.most_played, R.string.popular_hint),
}

@Composable
internal fun HomeScreen(model: MobileModel, onAll: (Shelf) -> Unit) {
    val shelves by model.shelves.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 18.dp)) {
        items(Shelf.entries, key = { it.name }) { shelf ->
            val tracks = shelves[shelf.ordinal]
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(shelf.title), fontSize = 19.sp, lineHeight = 24.sp,
                        letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() },
                    )
                    Text(stringResource(shelf.hint), color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 17.sp)
                }
                Row(
                    Modifier.heightIn(min = 48.dp).focusOutline().clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button, onClickLabel = stringResource(shelf.title)) { onAll(shelf) }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.all_tracks), color = colors.primary, style = MaterialTheme.typography.labelLarge)
                    Icon(JupiterIcons.ChevronRight, null, tint = colors.primary)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Reveal a sliver of the next cover when a shelf can scroll.
                val width = ((maxWidth - if (tracks.size > 2) 44.dp else 14.dp) / 2).coerceAtMost(196.dp)
                val featureWidth = (maxWidth - if (tracks.size > 1) 26.dp else 0.dp).coerceAtMost(440.dp)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
                ) {
                    itemsIndexed(tracks, key = { _, track -> track.id.value }) { index, track ->
                        if (shelf == Shelf.Continue) {
                            ContinueCard(model, track, featureWidth) { model.play(tracks, index) }
                            return@itemsIndexed
                        }
                        Column(
                            Modifier.width(width).focusOutline().clip(MaterialTheme.shapes.small)
                                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.play)) {
                                    model.play(tracks, index)
                                },
                        ) {
                            Box {
                                Artwork(model.catalog, track, Modifier.fillMaxWidth())
                                Icon(
                                    JupiterIcons.Play, null, tint = Color.White,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(9.dp).size(34.dp)
                                        .background(Color(0xCC111111), CircleShape).padding(8.5.dp),
                                )
                            }
                            TrackText(track.title, track.artistLabel(), Modifier.padding(top = 9.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueCard(model: MobileModel, track: Track, width: Dp, start: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val current by remember(model) {
        model.playback.state.map { it.track?.id to (it.playing || it.playWhenReady) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val selected = current?.first == track.id
    val playing = selected && current?.second == true
    val artSize = (width * 0.29f).coerceIn(56.dp, 112.dp)
    val action = stringResource(if (playing) R.string.pause else R.string.play)
    Row(
        Modifier.width(width).focusOutline().clip(MaterialTheme.shapes.small)
            .background(colors.surfaceContainer)
            .background(Brush.horizontalGradient(listOf(colors.primary.copy(alpha = 0.14f), Color.Transparent)))
            .clickable(role = Role.Button, onClickLabel = action) {
                // Resuming the current track must preserve the existing queue and position.
                if (selected) model.playback.send(PlaybackCommand.Toggle) else start()
            }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(model.catalog, track, Modifier.size(artSize))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                track.title, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                track.artistLabel(), color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 17.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            if (playing) JupiterIcons.Pause else JupiterIcons.Play,
            contentDescription = null,
            tint = colors.onPrimaryContainer,
            modifier = Modifier.size(48.dp).background(colors.primaryContainer, CircleShape).accentOutline(colors).padding(12.dp),
        )
    }
}

@Composable
internal fun ShelfScreen(model: MobileModel, shelf: Shelf, onBack: () -> Unit) {
    val shelves by model.shelves.collectAsStateWithLifecycle()
    TrackList(model, shelves[shelf.ordinal]) {
        BackAction(R.string.tab_for_you, onBack)
        SectionTitle(stringResource(shelf.title))
    }
}
