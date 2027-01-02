package com.yp.jupiter.ui.feature.settings

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.DEFAULT_ACCENT
import com.yp.jupiter.core.UserSettings
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.JupiterSlider
import com.yp.jupiter.ui.designsystem.components.Label
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.Separator
import com.yp.jupiter.ui.designsystem.components.SettingsCard
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.components.slowMarquee
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.designsystem.theme.isLight
import com.yp.jupiter.ui.feature.about.drawJupiter
import com.yp.jupiter.ui.shared.Artwork
import kotlin.math.roundToInt

internal val accentSwatches = listOf(DEFAULT_ACCENT, 0xff9db5, 0xffb469, 0x43e879, 0x4285ff, 0xa17aff, 0xed64bc, 0xff9055, 0xffd05b, 0x42d5df)
    .map { it or 0xff000000.toInt() }

@Composable
internal fun AppearanceSettings(model: MobileModel) {
    val settings by model.preferences.settings.collectAsStateWithLifecycle()
    var system by LocalSystemTheme.current
    val defaults = remember { UserSettings() }
    val colors = MaterialTheme.colorScheme
    fun explicitTheme(light: Boolean) {
        system = false
        model.preferences.update { it.copy(lightTheme = light) }
    }
    SettingsCard {
        Label(stringResource(R.string.theme))
        Row(
            Modifier.fillMaxWidth().selectableGroup().padding(top = JupiterSpacing.card),
            horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.related),
        ) {
            ThemeSample(R.string.theme_system, system, null) { system = true }
            ThemeSample(R.string.light, !system && settings.lightTheme, true) { explicitTheme(true) }
            ThemeSample(R.string.dark, !system && !settings.lightTheme, false) { explicitTheme(false) }
        }
        Separator()
        Label(stringResource(R.string.accent_color))
        FlowRow(Modifier.selectableGroup().padding(vertical = 4.dp)) {
            accentSwatches.forEach { color ->
                val name = "#" + color.hex()
                Box(
                    Modifier.size(48.dp).focusOutline().clip(CircleShape)
                        .semantics { contentDescription = name }
                        .selectable(settings.accent == color, role = Role.RadioButton) {
                            model.preferences.update { it.copy(accent = color) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    ColorSample(color)
                    if (settings.accent == color) {
                        Box(Modifier.size(42.dp).border(2.dp, colors.primary, CircleShape))
                        Icon(JupiterIcons.Check, null, Modifier.size(20.dp), tint = colors.onPrimaryContainer)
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
        Spacer(Modifier.height(8.dp))
        Label(stringResource(R.string.appearance_preview))
        val playback = model.playback.state.collectAsStateWithLifecycle()
        val song by remember(playback) { derivedStateOf { playback.value.track } }
        Column(
            Modifier.padding(top = 8.dp).clip(MaterialTheme.shapes.small)
                .background(if (colors.isLight) Color.White else colors.surface)
                .border(1.dp, colors.outline, MaterialTheme.shapes.small),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.related),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val track = song
                val cover = Modifier.size(44.dp).clip(MaterialTheme.shapes.extraSmall)
                if (track == null) {
                    Canvas(cover.background(colors.surfaceContainer)) { drawJupiter(colors, -16f) }
                } else {
                    Artwork(model.artwork, track, cover, thumbnail = true)
                }
                Column(Modifier.weight(1f)) {
                    Text(track?.title ?: "Jupiter", Modifier.slowMarquee(), style = MaterialTheme.typography.titleSmall,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(track?.artist ?: "#" + settings.accent.hex(), Modifier.slowMarquee(), color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Icon(JupiterIcons.HeartFilled, null, tint = colors.primary)
                Icon(JupiterIcons.Play, null, tint = colors.onSurface)
            }
            Box(Modifier.fillMaxWidth(.58f).height(2.dp).background(colors.primary))
        }
        TextButton(
            onClick = {
                system = false
                model.preferences.update { it.copy(lightTheme = defaults.lightTheme, accent = defaults.accent) }
            },
            enabled = system || settings.lightTheme != defaults.lightTheme || settings.accent != defaults.accent,
            modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.reset_appearance)) }
        if (showCustom) {
            CustomColor(settings.accent, onDismiss = { showCustom = false }) { color ->
                model.preferences.update { it.copy(accent = color) }
                showCustom = false
            }
        }
    }
}

@Composable
private fun RowScope.ThemeSample(label: Int, selected: Boolean, light: Boolean?, select: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Column(
        Modifier.weight(1f).focusOutline().clip(shape)
            .selectable(selected, role = Role.Tab, onClick = select)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outline, shape)
            .padding(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(48.dp).clip(MaterialTheme.shapes.extraSmall)) {
            fun sample(day: Boolean) {
                val ink = if (day) Color(0xFF171B22) else Color(0xFFF5F5F5)
                drawRect(if (day) Color(0xFFF8F9FB) else Color(0xFF0B0C0E))
                val x = size.width * .12f
                drawLine(ink, Offset(x, size.height * .21f), Offset(size.width * .55f, size.height * .21f), 3.dp.toPx())
                repeat(2) { row ->
                    val y = size.height * (.5f + row * .27f)
                    drawCircle(ink.copy(alpha = .55f), 3.dp.toPx(), Offset(x + 3.dp.toPx(), y))
                    drawLine(ink.copy(alpha = .38f), Offset(x + 10.dp.toPx(), y), Offset(size.width - x, y), 2.dp.toPx())
                }
            }
            sample(light != false)
            if (light == null) clipRect(left = center.x) { sample(false) }
        }
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center, color = if (selected) colors.primary else colors.onSurfaceVariant)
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
    ThemedDialog(stringResource(R.string.custom_color), onDismiss, editor = LocalWideLayout.current, actions = {
        CancelButton(onDismiss)
        Button(enabled = chosen != null, onClick = { chosen?.let(onApply) }) {
            Text(stringResource(R.string.apply))
        }
    }) {
        PopupBody {
            PaletteField(color) { input = "#" + it.hex() }
            OutlinedTextField(
                input, { input = it }, Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                label = { Text(stringResource(R.string.hex_color)) },
                trailingIcon = { ColorSample(color) },
                singleLine = true, isError = chosen == null,
            )
            listOf(R.string.red, R.string.green, R.string.blue).forEachIndexed { index, label ->
                val shift = 16 - index * 8
                val channel = (color shr shift) and 255
                val name = stringResource(label)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Label(name)
                    Caption(channel.toString())
                }
                JupiterSlider(
                    channel.toFloat(), 0f..255f, enabled = true, label = name, description = channel.toString(),
                    onChange = {
                        val rgb = (color and (255 shl shift).inv()) or (it.roundToInt() shl shift)
                        input = "#" + rgb.hex()
                    },
                    onFinish = {},
                )
            }
        }

    }
}

// A hue strip and saturation/value plane complement the keyboard-accessible RGB controls.
// Keep the hue when crossing grey or black, where converting RGB back to HSV loses it.
@Composable
private fun PaletteField(color: Int, onChange: (Int) -> Unit) {
    val hsv = remember(color) { FloatArray(3).also { AndroidColor.colorToHSV(color, it) } }
    var lastHue by rememberSaveable { mutableFloatStateOf(hsv[0]) }
    val hue = if (hsv[1] == 0f) lastHue else hsv[0]
    val rainbow = remember {
        Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f, 1f, 1f) })
    }
    val shade = remember { Brush.verticalGradient(listOf(Color.Transparent, Color.Black)) }
    val tint = remember(hue) { Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))) }
    Canvas(
        Modifier.fillMaxWidth().height(112.dp).clip(MaterialTheme.shapes.small)
            .colorInput { x, y ->
                lastHue = hue
                onChange(AndroidColor.HSVToColor(floatArrayOf(hue, x, 1f - y)))
            },
    ) {
        drawRect(tint)
        drawRect(shade)
        val point = Offset(size.width * hsv[1], size.height * (1f - hsv[2]))
        drawCircle(Color.Black, 7.dp.toPx(), point, style = Stroke(4.dp.toPx()))
        drawCircle(Color.White, 7.dp.toPx(), point, style = Stroke(2.dp.toPx()))
    }
    Canvas(
        Modifier.fillMaxWidth().height(48.dp)
            .colorInput { x, _ ->
                lastHue = x * 359.99f
                onChange(AndroidColor.HSVToColor(floatArrayOf(lastHue, hsv[1], hsv[2])))
            }.padding(vertical = 14.dp).clip(CircleShape),
    ) {
        drawRect(rainbow)
        val x = (hue / 360f) * size.width
        drawLine(Color.Black, Offset(x, 0f), Offset(x, size.height), 6.dp.toPx())
        drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
    }
}

@Composable
private fun Modifier.colorInput(onPick: (Float, Float) -> Unit): Modifier {
    val pick by rememberUpdatedState(onPick)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            var change = down
            while (change.pressed && !change.isConsumed) {
                change.consume()
                pick(
                    (change.position.x / size.width).coerceIn(0f, 1f),
                    (change.position.y / size.height).coerceIn(0f, 1f),
                )
                change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            }
        }
    }
}
