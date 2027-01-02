package com.yp.jupiter.ui.feature.track

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.DialogAction
import com.yp.jupiter.ui.designsystem.components.GroupDivider
import com.yp.jupiter.ui.designsystem.components.JupiterPopup
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.feature.collection.PlaylistPicker
import com.yp.jupiter.ui.feature.library.Category
import com.yp.jupiter.ui.feature.metadata.TagEditor
import com.yp.jupiter.ui.feature.player.SleepAction
import com.yp.jupiter.ui.feature.player.SleepTimerDialog
import com.yp.jupiter.ui.shared.Artwork
import com.yp.jupiter.ui.shared.TrackHeader
import com.yp.jupiter.ui.shared.TrackText
import com.yp.jupiter.ui.shared.artistLabel
import com.yp.jupiter.ui.shared.timeLabel
import kotlin.math.roundToInt

private enum class Prompt { Actions, Add, Info, Sleep, Edit }

@Composable
internal fun TrackActions(
    model: MobileModel, track: Track, onRemove: (() -> Unit)? = null,
    browse: ((Track, Category) -> Unit)? = null, openSound: (() -> Unit)? = null,
    openLyrics: (() -> Unit)? = null, onDismiss: () -> Unit,
) {
    var prompt by rememberSaveable(track.id.value) { mutableStateOf(Prompt.Actions) }
    val favorites by model.collection.favorites.collectAsStateWithLifecycle()
    fun enqueue(next: Boolean) {
        model.playback.send(PlaybackCommand.Enqueue(track.id, next))
        model.feedback.notifyUser(if (next) R.string.next_message else R.string.queued_message)
        onDismiss()
    }
    when (prompt) {
        Prompt.Sleep -> SleepTimerDialog(model, onDismiss)
        Prompt.Actions -> JupiterPopup(onDismiss, sheet = true, actions = { CancelButton(onDismiss) },
            header = { TrackHeader(model, track) }) {
            val liked = track.id in favorites
            PopupBody {
                DialogAction(stringResource(R.string.play_next), enabled = track.available,
                    icon = JupiterIcons.SkipForward) { enqueue(next = true) }
                DialogAction(stringResource(R.string.append), enabled = track.available,
                    icon = JupiterIcons.ListIcon) { enqueue(next = false) }
                if (openLyrics != null) DialogAction(stringResource(R.string.lyrics), icon = JupiterIcons.Music) {
                    onDismiss()
                    openLyrics()
                }
                if (openSound != null) DialogAction(stringResource(R.string.sound), icon = JupiterIcons.SlidersHorizontal) {
                    onDismiss()
                    openSound()
                }
                if (browse != null) SleepAction(model) { prompt = Prompt.Sleep }
                GroupDivider()
                DialogAction(stringResource(R.string.favorite), checked = liked,
                    icon = if (liked) JupiterIcons.HeartFilled else JupiterIcons.Heart) {
                    model.collection.favorite(track.id)
                    onDismiss()
                }
                DialogAction(stringResource(R.string.add_to_playlist), icon = JupiterIcons.Plus) { prompt = Prompt.Add }
                GroupDivider()
                if (browse != null) {
                    DialogAction(stringResource(R.string.go_artist), icon = JupiterIcons.UserRound) {
                        onDismiss()
                        browse(track, Category.Artists)
                    }
                    DialogAction(stringResource(R.string.go_album), icon = JupiterIcons.Music) {
                        onDismiss()
                        browse(track, Category.Albums)
                    }
                }
                DialogAction(stringResource(R.string.track_info), icon = JupiterIcons.Info) { prompt = Prompt.Info }
                DialogAction(stringResource(R.string.tags_edit), icon = JupiterIcons.Rename) { prompt = Prompt.Edit }
                if (onRemove != null) {
                    GroupDivider()
                    DialogAction(stringResource(R.string.remove_from_playlist), icon = JupiterIcons.X, destructive = true) {
                        onRemove()
                        onDismiss()
                    }
                }
            }
        }
        Prompt.Add -> PlaylistPicker(model, listOf(track), onDismiss, onDismiss)
        Prompt.Info -> TrackInfo(model, track, onDismiss)
        Prompt.Edit -> TagEditor(model, track, onDismiss)
    }
}

@Composable
internal fun TrackInfo(model: MobileModel, track: Track, onDismiss: () -> Unit) {
    val quality by produceState<com.yp.jupiter.core.AudioQuality?>(null, track) {
        value = if (track.available) model.catalog.audioQuality(track.id) else null
    }
    ThemedDialog(stringResource(R.string.track_info), onDismiss, actions = {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
    }) {
        PopupBody {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Artwork(model.artwork, track, Modifier.size(56.dp), thumbnail = true)
                androidx.compose.foundation.text.selection.SelectionContainer(Modifier.weight(1f)) {
                    TrackText(track.title, track.artistLabel())
                }
            }
            Spacer(Modifier.height(12.dp))
            GroupDivider()
            InfoLine(R.string.type, quality?.format ?: track.mimeType)
            quality?.let { audio ->
                audio.bitrate?.let { InfoLine(R.string.audio_bitrate, stringResource(R.string.audio_kbps, (it / 1000.0).roundToInt())) }
                audio.sampleRate?.let { InfoLine(R.string.audio_rate, stringResource(R.string.audio_hz, it)) }
                audio.bitDepth?.let { InfoLine(R.string.audio_depth, stringResource(R.string.audio_bits, it)) }
                audio.channels?.let {
                    InfoLine(R.string.audio_channels, when (it) {
                        1 -> stringResource(R.string.audio_mono)
                        2 -> stringResource(R.string.audio_stereo)
                        else -> it.toString()
                    })
                }
            }
            InfoLine(R.string.album, track.album)
            InfoLine(R.string.album_artist, track.albumArtist)
            InfoLine(R.string.genre, track.genre)
            InfoLine(R.string.folder, track.folder)
            if (track.fileName.isNotBlank()) InfoLine(R.string.maintenance_file, track.fileName)
            if (track.year > 0) InfoLine(R.string.maintenance_year, track.year.toString())
            if (track.durationMs > 0) InfoLine(R.string.duration, timeLabel(track.durationMs))
            if (track.discNumber > 0) InfoLine(R.string.disc_number, track.discNumber.toString())
            if (track.trackNumber > 0) InfoLine(R.string.track_number, track.trackNumber.toString())
        }
    }
}

@Composable
private fun InfoLine(label: Int, text: String) {
    if (text.isBlank()) return
    Column(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
