package com.yp.jupiter.ui.feature.lyrics

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.*
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.components.slowMarquee
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.shared.artistLabel
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
internal fun LyricsScreen(model: MobileModel) {
    val clock = model.playback.state.collectAsStateWithLifecycle()
    val track by remember(clock) { derivedStateOf { clock.value.track } }
    val song = track ?: return
    val scope = rememberCoroutineScope()
    var pending by rememberSaveable { mutableStateOf<Long?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    fun change(id: TrackId, uri: String?) {
        scope.launch {
            if (model.catalog.setLyricsFile(id, uri)) revision++
            else model.feedback.notifyUser(R.string.lyrics_error)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = pending
        pending = null
        if (id != null && uri != null) change(TrackId(id), uri.toString())
    }
    key(song.id, revision) {
        var lyrics by remember { mutableStateOf<Lyrics?>(null) }
        LaunchedEffect(Unit) { lyrics = model.catalog.lyrics(song.id) }
        var editing by rememberSaveable { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().wrapContentWidth().widthIn(max = 680.dp).fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = JupiterSpacing.related), verticalArrangement = Arrangement.spacedBy(JupiterSpacing.subtitle)) {
                    Text(song.title, Modifier.slowMarquee(), maxLines = 1, style = MaterialTheme.typography.titleMedium)
                    Text(song.artistLabel(), Modifier.slowMarquee(), maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                if (lyrics?.timed == true) ActionIcon(JupiterIcons.Clock, stringResource(R.string.lyrics_delay),
                    active = lyrics?.delayMs != 0) { editing = true }
                if (lyrics?.imported == true) ActionIcon(JupiterIcons.RefreshCw, stringResource(R.string.lyrics_auto)) {
                    change(song.id, null)
                }
                ActionIcon(JupiterIcons.Folder, stringResource(R.string.lyrics_pick)) {
                    pending = song.id.value
                    picker.launch(arrayOf("*/*"))
                }
            }
            val sheet = lyrics
            if (sheet == null || sheet.lines.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (sheet == null) CircularProgressIndicator()
                    else Text(stringResource(R.string.lyrics_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LyricList(sheet, clock, song.id, model)
                if (editing) TimingDialog(sheet.delayMs, { editing = false }) { delay ->
                    editing = false
                    scope.launch {
                        if (model.catalog.setLyricsDelay(song.id, delay)) lyrics = sheet.copy(delayMs = delay)
                        else model.feedback.notifyUser(R.string.lyrics_save_failed)
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricList(sheet: Lyrics, clock: State<PlaybackState>, id: TrackId, model: MobileModel) {
    val current by remember(sheet, clock) { derivedStateOf { sheet.current(clock.value.positionMs) } }
    val list = rememberLazyListState()
    var browsing by rememberSaveable { mutableStateOf(false) }
    if (sheet.timed) LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) browsing = true }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val inset = JupiterSpacing.card
        var positioned by remember { mutableStateOf(false) }
        LaunchedEffect(current, browsing) {
            if (!sheet.timed || browsing) return@LaunchedEffect
            val target = current.coerceAtLeast(0)
            val offset = -(list.layoutInfo.viewportSize.height * .28f).roundToInt()
            if (positioned) list.animateScrollToItem(target, offset) else list.scrollToItem(target, offset)
            positioned = true
        }
        LazyColumn(state = list, contentPadding = PaddingValues(top = inset, bottom = if (sheet.timed) maxHeight * 0.65f else inset),
            modifier = Modifier.fillMaxSize().testTag("lyrics_list")) {
            itemsIndexed(sheet.lines) { index, line ->
                val active = index == current
                val ms = sheet.seekPosition(index)
                val seek = if (ms == null || line.text.isBlank()) Modifier else Modifier.clickable {
                    val state = clock.value
                    if (state.track?.id == id) state.queue.current?.let {
                        browsing = false
                        model.playback.send(PlaybackCommand.Seek(it, ms.coerceAtMost(state.track?.durationMs ?: ms)))
                    }
                }.semantics { selected = active }
                val ink by animateColorAsState(when {
                        active -> MaterialTheme.colorScheme.primary
                        ms == null -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    }, label = "Lyric emphasis")
                Text(line.text, Modifier.fillMaxWidth().then(seek).heightIn(min = JupiterSpacing.touch).padding(vertical = JupiterSpacing.card),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = ink)
            }
        }
        if (browsing && sheet.timed) Button(
            onClick = { browsing = false }, shape = CircleShape,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = JupiterSpacing.related),
        ) { Text(stringResource(R.string.lyrics_current)) }
    }
}

@Composable
private fun TimingDialog(initial: Int, dismiss: () -> Unit, applyDelay: (Int) -> Unit) {
    var draft by rememberSaveable { mutableIntStateOf(initial) }
    ThemedDialog(stringResource(R.string.lyrics_delay), dismiss, actions = {
        CancelButton(dismiss)
        Button(onClick = { applyDelay(draft) }) { Text(stringResource(R.string.apply)) }
    }) {
        PopupBody {
            Caption(stringResource(R.string.lyrics_hint))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { draft -= 50 }, enabled = draft > -5000) {
                    Text(stringResource(R.string.sync_ms, -50))
                }
                Text(stringResource(R.string.sync_ms, draft), fontWeight = FontWeight.Bold)
                TextButton(onClick = { draft += 50 }, enabled = draft < 5000) {
                    Text(stringResource(R.string.sync_ms, 50))
                }
            }
            Slider(draft.toFloat(), { draft = (it / 50).roundToInt() * 50 },
                valueRange = -5000f..5000f, steps = 199,
                colors = SliderDefaults.colors(activeTickColor = androidx.compose.ui.graphics.Color.Transparent,
                    inactiveTickColor = androidx.compose.ui.graphics.Color.Transparent))
            TextButton(onClick = { applyDelay(0) }) { Text(stringResource(R.string.sync_reset)) }
        }
    }
}
