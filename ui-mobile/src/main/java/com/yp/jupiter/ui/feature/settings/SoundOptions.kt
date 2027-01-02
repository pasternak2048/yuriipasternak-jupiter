package com.yp.jupiter.ui.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.ReplayGainMode
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.Label
import com.yp.jupiter.ui.designsystem.components.Pill
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.Separator
import com.yp.jupiter.ui.designsystem.components.SettingSwitch
import com.yp.jupiter.ui.designsystem.components.SettingsCard
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.designsystem.theme.accentOutline
import kotlin.math.roundToInt

private val frequencies = listOf(60, 230, 910, 3600, 14000)
private val presets = mapOf(
    R.string.eq_flat to listOf(0, 0, 0, 0, 0),
    R.string.eq_bass to listOf(5, 3, 0, 0, 0),
    R.string.eq_vocals to listOf(-2, -1, 3, 2, 0),
    R.string.eq_treble to listOf(0, 0, 0, 3, 5),
)

private fun ReplayGainMode.label() = when (this) {
    ReplayGainMode.OFF -> R.string.sound_off
    ReplayGainMode.TRACK -> R.string.gain_track
    ReplayGainMode.ALBUM -> R.string.album
}

@Composable
internal fun soundSummary(model: MobileModel): String {
    val sound by model.playback.sound.collectAsStateWithLifecycle()
    val eq = if (sound.equalizer) stringResource(R.string.equalizer) else null
    if (sound.replayGain == ReplayGainMode.OFF) return eq ?: stringResource(R.string.sound_off)
    val gain = stringResource(R.string.gain_summary, stringResource(sound.replayGain.label()))
    return listOfNotNull(gain, eq).joinToString(" · ")
}

@Composable
internal fun SoundOptions(model: MobileModel) {
    val playback = model.playback
    val sound by playback.sound.collectAsStateWithLifecycle()
    var showInfo by rememberSaveable { mutableStateOf(false) }
    if (showInfo) {
        ThemedDialog(stringResource(R.string.replay_gain), { showInfo = false }, actions = {
            TextButton(onClick = { showInfo = false }) { Text(stringResource(R.string.close)) }
        }) {
            PopupBody {
                Text(stringResource(R.string.gain_hint), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.gain_details), style = MaterialTheme.typography.bodyMedium)
            }

        }
    }
    SettingsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(stringResource(R.string.replay_gain))
            IconButton(onClick = { showInfo = true }) {
                Icon(JupiterIcons.Info, stringResource(R.string.gain_info), Modifier.size(20.dp))
            }
        }
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ReplayGainMode.entries.forEach { mode ->
                Pill(stringResource(mode.label()), sound.replayGain == mode) {
                    playback.setSound(sound.copy(replayGain = mode))
                }
            }
        }
        Separator()
        SettingSwitch(stringResource(R.string.prevent_clipping), null, sound.preventClipping) {
            playback.setSound(sound.copy(preventClipping = it))
        }
    }
    Spacer(Modifier.height(JupiterSpacing.card))
    SettingsCard {
        val preset = presets.entries.find { it.value == sound.bands }?.key ?: R.string.eq_custom
        SettingSwitch(stringResource(R.string.equalizer), null, sound.equalizer) {
            playback.setSound(sound.copy(equalizer = it))
        }
        if (sound.equalizer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Caption(stringResource(preset)) }
                TextButton(onClick = { playback.setSound(sound.copy(bands = presets.getValue(R.string.eq_flat))) }) {
                    Text(stringResource(R.string.eq_reset))
                }
            }
            PresetSelector(preset) { playback.setSound(sound.copy(bands = it)) }
            Equalizer(sound.bands) { index, level ->
                val current = playback.sound.value
                if (current.bands[index] != level) {
                    val updated = current.bands.toMutableList()
                    updated[index] = level
                    playback.setSound(current.copy(bands = updated))
                }
            }
        }
    }
    Spacer(Modifier.height(JupiterSpacing.card))
    Caption(stringResource(R.string.sound_local_only))
}

@Composable
private fun PresetSelector(preset: Int, onSelect: (List<Int>) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(CircleShape).background(colors.surface)
                .horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            presets.forEach { (name, curve) ->
                val selected = name == preset
                Box(
                    Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).focusOutline().clip(CircleShape)
                        .selectable(selected, role = Role.Tab) { onSelect(curve) }
                        .padding(vertical = 4.dp)
                        .then(if (selected) Modifier.background(colors.primaryContainer, CircleShape)
                            .accentOutline(colors) else Modifier)
                        .heightIn(min = 40.dp).padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(name), style = MaterialTheme.typography.labelMedium,
                        color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

private val thumb = 16.dp
private val labels = listOf("60", "230", "910", "3.6k", "14k")

@Composable
private fun Equalizer(bands: List<Int>, change: (Int, Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    val minWidth = 48.dp * maxOf(1f, LocalDensity.current.fontScale) * bands.size
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = JupiterSpacing.card)) {
        val width = maxOf(minWidth, maxWidth)
        val scroll = if (minWidth > maxWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier
        Column(scroll.width(width)) {
            Row {
                bands.forEach { level ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        val value = if (level > 0) "+$level" else level.toString()
                        Text(value, style = textStyle, color = if (level == 0) colors.onSurfaceVariant else colors.primary)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(if (LocalWideLayout.current) 132.dp else 164.dp)) {
                Canvas(Modifier.matchParentSize().padding(vertical = thumb / 2)) {
                    val step = size.width / bands.size
                    fun y(i: Int) = center.y * (1f - bands[i] / 12f)
                    drawLine(colors.onSurface.copy(alpha = .18f), Offset(0f, center.y),
                        Offset(size.width, center.y), strokeWidth = 1.dp.toPx())
                    val path = Path().apply {
                        moveTo(step / 2, y(0))
                        for (i in 1 until bands.size) {
                            val mid = step * i
                            cubicTo(mid, y(i - 1), mid, y(i), mid + step / 2, y(i))
                        }
                    }
                    drawPath(path, colors.primary.copy(alpha = .42f), style = Stroke(width = 2.dp.toPx()))
                }
                Row(Modifier.fillMaxSize()) {
                    bands.forEachIndexed { index, level ->
                        val frequency = stringResource(R.string.eq_frequency, frequencies[index])
                        val description = stringResource(R.string.eq_level, level)
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            BandSlider(level, frequency, description) { change(index, it) }
                        }
                    }
                }
            }
            Row {
                labels.forEach { label ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(label, style = textStyle, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BandSlider(level: Int, frequency: String, description: String, onChange: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    // Rotate Material's slider with its measured bounds to retain keyboard and accessibility actions.
    Slider(
        value = level.toFloat(), onValueChange = { onChange(it.roundToInt()) },
        valueRange = -12f..12f, steps = 23,
        modifier = Modifier.fillMaxSize().semantics {
            contentDescription = frequency
            stateDescription = description
        }.layout { measurable, bounds ->
            val child = measurable.measure(Constraints.fixed(bounds.maxHeight, bounds.maxWidth))
            layout(bounds.maxWidth, bounds.maxHeight) {
                child.place((bounds.maxWidth - child.width) / 2, (bounds.maxHeight - child.height) / 2)
            }
        }.rotate(-90f).focusOutline(),
        thumb = {
            Box(Modifier.size(thumb).background(if (level == 0) colors.onSurfaceVariant else colors.primaryContainer,
                CircleShape).accentOutline(colors, level != 0))
        },
        track = {
            Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                drawLine(colors.onSurfaceVariant.copy(alpha = .3f), Offset(0f, center.y),
                    Offset(size.width, center.y), size.height)
                drawLine(colors.primary, center, Offset(center.x * (1 + level / 12f), center.y), size.height)
            }
        },
    )
}
