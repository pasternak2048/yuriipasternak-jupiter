package com.yp.jupiter.ui

import androidx.compose.animation.animateContentSize

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import com.yp.jupiter.core.ScanState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

internal val LocalSystemTheme = staticCompositionLocalOf<MutableState<Boolean>> { error("Missing theme preference") }

@Composable
internal fun rememberSystemTheme(): MutableState<Boolean> {
    val prefs = LocalContext.current.getSharedPreferences("display", 0)
    val state = remember(prefs) { mutableStateOf(prefs.getBoolean("followSystem", false)) }
    val follow = state.value
    LaunchedEffect(follow) { prefs.edit { putBoolean("followSystem", follow) } }
    return state
}

// A replayed terminal state on rotation must not become a new scan.
@Composable
internal fun RememberScanTime(model: MobileModel) {
    val prefs = LocalContext.current.getSharedPreferences("library_scan", 0)
    LaunchedEffect(model.indexer) {
        model.indexer.state.drop(1).collect { status ->
            if (status is ScanState.Complete) prefs.edit { putLong("completed", System.currentTimeMillis()) }
        }
    }
}

@Composable
internal fun librarySummary(model: MobileModel): String {
    val library by model.library.collectAsStateWithLifecycle()
    val folders by produceState<Int?>(null, library) {
        value = withContext(Dispatchers.Default) { library.tracks.mapTo(mutableSetOf()) { it.folder }.size }
    }
    val status by model.indexer.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val last = remember(status) { context.getSharedPreferences("library_scan", 0).getLong("completed", 0) }
    val count = folders ?: return stringResource(R.string.scan_summary)
    val summary = trackCount(library.tracks.size) + " · " +
        androidx.compose.ui.res.pluralStringResource(R.plurals.music_folders, count, count)
    if (last == 0L) return summary
    val date = android.text.format.DateUtils.formatDateTime(context, last,
        android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME)
    return summary + "\n" + stringResource(R.string.last_scan, date)
}

@Composable
internal fun SettingsScreen(
    model: MobileModel,
    onPlayback: () -> Unit,
    onAppearance: () -> Unit,
    onLanguage: () -> Unit,
    onOpenScan: () -> Unit,
    onAbout: () -> Unit,
    selected: Int,
) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val wide = LocalWideLayout.current
    val transitions = settings.transitions
    val playback = when {
        transitions.crossfade -> stringResource(R.string.crossfade) + " · " + stringResource(R.string.seconds, transitions.seconds)
        transitions.gapless -> stringResource(R.string.gapless)
        else -> stringResource(R.string.standard_playback)
    }
    val theme = stringResource(when {
        LocalSystemTheme.current.value -> R.string.theme_system
        settings.lightTheme -> R.string.light
        else -> R.string.dark
    })
    val context = LocalContext.current
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    val appearance = selected == R.string.appearance
    val language = selected == R.string.language
    val links: @Composable () -> Unit = {
        SettingsGroup {
            SettingsLink(stringResource(R.string.playback_settings), playback.takeUnless { wide },
                JupiterIcons.Music, onPlayback, wide && !appearance && !language)
            if (!wide) {
                Separator()
                VisualizationSwitch(model)
            }
            if (settings.visualizationEnabled) BluetoothTiming(model)
        }
        SettingsGroup {
            SettingsLink(stringResource(R.string.appearance), theme.takeUnless { wide }, JupiterIcons.Palette,
                onAppearance, wide && appearance, Color(settings.accent))
            if (!wide) Separator()
            SettingsLink(stringResource(R.string.language), languageSummary().takeUnless { wide },
                JupiterIcons.Languages, onLanguage, wide && language)
        }
        SettingsGroup {
            SettingsLink(stringResource(R.string.scan_library), if (wide) null else librarySummary(model),
                JupiterIcons.Folder, onOpenScan)
        }
        SettingsGroup {
            SettingsLink(stringResource(R.string.about), version?.takeUnless { wide }?.let {
                stringResource(R.string.about_version, it)
            }, JupiterIcons.Info, onAbout)
        }
    }
    if (wide) SettingsCard { links() }
    else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { links() }
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    if (LocalWideLayout.current) content() else SettingsCard { content() }
}

@Composable
internal fun VisualizationSwitch(model: MobileModel) {
    val settings by model.settings.collectAsStateWithLifecycle()
    SettingSwitch(
        stringResource(R.string.visualization), stringResource(R.string.visualization_hint).takeUnless { LocalWideLayout.current },
        settings.visualizationEnabled, JupiterIcons.Spectrum,
    ) { enabled -> model.update { it.copy(visualizationEnabled = enabled) } }
}

@Composable
private fun BluetoothTiming(model: MobileModel) {
    val route by model.playback.bluetoothSync.collectAsStateWithLifecycle(null)
    val device = route ?: return
    var editing by remember(device.deviceKey) { mutableStateOf(false) }
    val title = stringResource(R.string.bluetooth_sync)
    val automatic = stringResource(R.string.sync_auto)
    val current = if (device.offsetMs == 0) automatic else stringResource(R.string.sync_ms, device.offsetMs)
    if (!LocalWideLayout.current) Separator()
    SettingsLink(title, "${device.name} · $current", JupiterIcons.Bluetooth, { editing = true })
    if (!editing) return
    val playback = model.playback
    val state by playback.state.collectAsStateWithLifecycle()
    var offset by remember(device.deviceKey) { mutableIntStateOf(device.offsetMs) }
    fun adjust(ms: Int) {
        offset = ms.coerceIn(-100, 500)
        playback.previewBluetoothOffset(device.deviceKey, offset)
    }
    DisposableEffect(playback, device.deviceKey) {
        onDispose { playback.previewBluetoothOffset(device.deviceKey, null) }
    }
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = { editing = false }) {
        Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(JupiterIcons.Bluetooth, null, tint = colors.onSurfaceVariant)
                    Column {
                        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        Caption(device.name)
                    }
                }
                HorizontalDivider(Modifier.padding(top = 16.dp), color = colors.outlineVariant)
                PlayerVisualization(playback, state, if (LocalWideLayout.current) 42.dp else 64.dp, null)
                Caption(stringResource(R.string.sync_hint))
                val value = if (offset == 0) automatic else stringResource(R.string.sync_ms, offset)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { adjust(offset - 1) }, enabled = offset > -100) {
                        Text(stringResource(R.string.sync_ms, -1))
                    }
                    Text(value, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { adjust(offset + 1) }, enabled = offset < 500) {
                        Text(stringResource(R.string.sync_ms, 1))
                    }
                }
                JupiterSlider(offset.toFloat(), -100f..500f, true, title, value, steps = 599,
                    onChange = { adjust(it.roundToInt()) }, onFinish = {})
                HorizontalDivider(color = colors.outlineVariant)
                Button(onClick = {
                    playback.setBluetoothOffset(device.deviceKey, offset)
                    editing = false
                }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text(stringResource(R.string.apply))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        playback.setBluetoothOffset(device.deviceKey, 0)
                        editing = false
                    }) { Text(stringResource(R.string.sync_reset)) }
                    TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}

@Composable
private fun SettingsLink(title: String, summary: String?, icon: ImageVector, onClick: () -> Unit, selected: Boolean = false, sample: Color? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).focusOutline()
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .14f) else Color.Transparent)
            .semantics { if (selected) this.selected = true }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (LocalWideLayout.current) 6.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(title)
            if (summary != null) Caption(summary)
        }
        if (sample != null) Box(Modifier.size(18.dp).background(sample, CircleShape).accentOutline(MaterialTheme.colorScheme))
        if (!LocalWideLayout.current) Icon(JupiterIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PlaybackSettings(model: MobileModel) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val transitions = settings.transitions
    SettingsCard(Modifier.animateContentSize(tween(200))) {
        SettingSwitch(
            stringResource(R.string.crossfade), stringResource(R.string.crossfade_hint), transitions.crossfade,
        ) { enabled ->
            model.update { it.copy(transitions = it.transitions.copy(crossfade = enabled)) }
        }
        var seconds by remember(transitions.seconds) { mutableIntStateOf(transitions.seconds) }
        if (transitions.crossfade) Column(Modifier.padding(top = 6.dp, start = 12.dp, end = 12.dp)) {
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
    }
    Spacer(Modifier.height(12.dp))
    SettingsCard {
        SettingSwitch(
            stringResource(R.string.gapless),
            stringResource(if (transitions.crossfade) R.string.gapless_crossfade_hint else R.string.gapless_hint),
            transitions.gapless,
        ) { enabled ->
            model.update { it.copy(transitions = it.transitions.copy(gapless = enabled)) }
        }
    }
}

@Composable
internal fun SettingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
            .then(modifier).padding(horizontal = 15.dp, vertical = if (LocalWideLayout.current) 7.dp else 14.dp),
        content = content,
    )
}

@Composable
internal fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
}

@Composable
internal fun Caption(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun Separator() {
    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outline)
}

@Composable
private fun SettingSwitch(title: String, hint: String?, checked: Boolean, icon: ImageVector? = null, change: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val track = if (checked) colors.primaryContainer else if (colors.isLight) Color(0xFF828C99) else Color(0xFF65686E)
    val offset by animateDpAsState(if (checked) 18.dp else 0.dp, tween(180), label = "switch")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).focusOutline()
            .toggleable(checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = colors.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(title)
            if (hint != null) Caption(hint)
        }
        Box(Modifier.size(44.dp, 26.dp).background(track, CircleShape).accentOutline(colors, checked).padding(3.dp)) {
            Box(Modifier.offset { IntOffset(offset.roundToPx(), 0) }.size(20.dp).background(if (checked) colors.onPrimaryContainer else Color.White, CircleShape))
        }
    }
}
