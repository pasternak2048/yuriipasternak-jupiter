package com.yp.jupiter.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

private val swatches = listOf(0x43e879, 0x4285ff, 0xa17aff, 0xed64bc, 0xff9055, 0xffd05b, 0x42d5df)
    .map { it or 0xff000000.toInt() }

@Composable
internal fun SettingsScreen(model: MobileModel, onOpenScan: () -> Unit, onAbout: () -> Unit) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val transitions = settings.transitions
    SectionTitle(stringResource(R.string.playing))
    SettingsCard {
        SettingSwitch(
            stringResource(R.string.crossfade), stringResource(R.string.crossfade_hint), transitions.crossfade,
        ) { enabled ->
            model.update { it.copy(transitions = it.transitions.copy(crossfade = enabled)) }
        }
        var seconds by remember(transitions.seconds) { mutableIntStateOf(transitions.seconds) }
        Column(Modifier.padding(top = 9.dp).alpha(if (transitions.crossfade) 1f else 0.45f)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 42.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Caption(stringResource(R.string.duration))
                Text(
                    stringResource(R.string.seconds, seconds), fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                )
            }
            JupiterSlider(
                value = seconds.toFloat(), range = 1f..12f, steps = 10, enabled = transitions.crossfade,
                label = stringResource(R.string.duration), description = stringResource(R.string.seconds, seconds),
                onChange = { seconds = it.roundToInt().coerceIn(1, 12) },
                onFinish = {
                    val selected = seconds
                    model.update { it.copy(transitions = it.transitions.copy(seconds = selected)) }
                },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (value in listOf(1, 12)) {
                    Text(
                        stringResource(R.string.seconds, value), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        Separator()
        SettingSwitch(
            stringResource(R.string.gapless),
            stringResource(if (transitions.crossfade) R.string.gapless_crossfade_hint else R.string.gapless_hint),
            transitions.gapless,
        ) { enabled ->
            model.update { it.copy(transitions = it.transitions.copy(gapless = enabled)) }
        }
    }
    SectionTitle(stringResource(R.string.visualization))
    SettingsCard {
        SettingSwitch(
            stringResource(R.string.visualization_enabled),
            stringResource(R.string.visualization_hint),
            settings.visualizationEnabled,
        ) { enabled -> model.update { it.copy(visualizationEnabled = enabled) } }
    }
    SectionTitle(stringResource(R.string.appearance))
    SettingsCard {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                Label(stringResource(R.string.theme))
            }
            FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Pill(stringResource(R.string.dark), !settings.lightTheme) { model.update { it.copy(lightTheme = false) } }
                Pill(stringResource(R.string.light), settings.lightTheme) { model.update { it.copy(lightTheme = true) } }
            }
        }
        Separator()
        Label(stringResource(R.string.language))
        LanguagePicker()
        Separator()
        Label(stringResource(R.string.accent_color))
        FlowRow(Modifier.selectableGroup().padding(vertical = 4.dp)) {
            swatches.forEach { color ->
                val name = "#" + color.hex()
                Box(
                    Modifier.size(48.dp).focusOutline().clip(CircleShape)
                        .semantics { contentDescription = name }
                        .selectable(settings.accent == color, role = Role.RadioButton) {
                            model.update { it.copy(accent = color) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    ColorSample(color)
                    if (settings.accent == color) {
                        Icon(JupiterIcons.Check, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
        Separator()
        var showCustom by rememberSaveable { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).focusOutline()
                .clickable(role = Role.Button) { showCustom = true },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.custom_color), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            ColorSample(settings.accent)
        }
        if (showCustom) {
            CustomColor(settings.accent, onDismiss = { showCustom = false }) { color ->
                model.update { it.copy(accent = color) }
                showCustom = false
            }
        }
    }
    LibrarySettings(onOpenScan)
    Spacer(Modifier.height(16.dp))
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button, onClick = onAbout).padding(15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Label(stringResource(R.string.about))
        Icon(JupiterIcons.ChevronRight, null)
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
            .padding(15.dp),
        content = content,
    )
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun Caption(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Separator() {
    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outline)
}

@Composable
private fun SettingSwitch(title: String, hint: String, checked: Boolean, change: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val track = if (checked) colors.primaryContainer else if (colors.isLight) Color(0xFF828C99) else Color(0xFF65686E)
    val offset by animateDpAsState(if (checked) 18.dp else 0.dp, tween(180), label = "switch")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).focusOutline()
            .toggleable(checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(title)
            Caption(hint)
        }
        Box(Modifier.size(44.dp, 26.dp).background(track, CircleShape).padding(3.dp)) {
            Box(Modifier.offset { IntOffset(offset.roundToPx(), 0) }.size(20.dp).background(Color.White, CircleShape))
        }
    }
}

private fun Int.hex() = (this and 0xffffff).toString(16).padStart(6, '0').uppercase()

internal fun parseColor(text: String): Int? {
    val hex = text.removePrefix("#")
    if (hex.length != 6 || hex.any { it.digitToIntOrNull(16) == null }) return null
    return hex.toIntOrNull(16)?.or(0xff000000.toInt())
}

@Composable
private fun ColorSample(color: Int) {
    val border = if (MaterialTheme.colorScheme.isLight) Color(0x4017202B) else Color(0x55FFFFFF)
    Box(Modifier.size(34.dp).background(Color(color), CircleShape).border(2.dp, border, CircleShape))
}

@Composable
private fun CustomColor(initial: Int, onDismiss: () -> Unit, onApply: (Int) -> Unit) {
    var input by rememberSaveable { mutableStateOf("#" + initial.hex()) }
    val chosen = parseColor(input)
    val color = chosen ?: initial
    ThemedDialog(stringResource(R.string.custom_color), onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(
                input, { input = it }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.hex_color)) },
                trailingIcon = { ColorSample(color) },
                singleLine = true, isError = chosen == null,
            )
            listOf(R.string.red, R.string.green, R.string.blue).forEachIndexed { index, label ->
                val shift = 16 - index * 8
                val channel = (color shr shift) and 255
                val name = stringResource(label)
                Label(name)
                JupiterSlider(
                    channel.toFloat(), 0f..255f, enabled = true, label = name, description = channel.toString(),
                    onChange = {
                        val rgb = (color and (255 shl shift).inv()) or (it.roundToInt() shl shift)
                        input = "#" + rgb.hex()
                    },
                    onFinish = {},
                )
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                TextButton(enabled = chosen != null, onClick = { chosen?.let(onApply) }) {
                    Text(stringResource(R.string.apply))
                }
            }
        }
    }
}
