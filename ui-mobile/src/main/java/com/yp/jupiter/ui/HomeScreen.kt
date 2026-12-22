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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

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
                Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(shelf.title), fontSize = 17.sp, lineHeight = 21.25.sp,
                        letterSpacing = (-0.6).sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() },
                    )
                    Text(stringResource(shelf.hint), color = colors.onSurfaceVariant, fontSize = 11.sp, lineHeight = 14.sp)
                }
                Row(
                    Modifier.heightIn(min = 48.dp).focusOutline().clip(MaterialTheme.shapes.medium)
                        .clickable(role = Role.Button, onClickLabel = stringResource(shelf.title)) { onAll(shelf) }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.all_tracks), color = colors.primary, style = MaterialTheme.typography.labelSmall)
                    Icon(JupiterIcons.ChevronRight, null, tint = colors.primary)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val width = (maxWidth - 14.dp) / 2
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
                ) {
                    itemsIndexed(tracks, key = { _, track -> track.id.value }) { index, track ->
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
internal fun ShelfScreen(model: MobileModel, shelf: Shelf, onBack: () -> Unit) {
    val shelves by model.shelves.collectAsStateWithLifecycle()
    TrackList(model, shelves[shelf.ordinal]) {
        BackAction(R.string.tab_for_you, onBack)
        SectionTitle(stringResource(shelf.title))
    }
}
