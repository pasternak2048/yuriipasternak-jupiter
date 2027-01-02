package com.yp.jupiter.ui.feature.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.ScanState
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.JupiterSlider
import com.yp.jupiter.ui.designsystem.components.Label
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.SettingSwitch
import com.yp.jupiter.ui.designsystem.components.SettingsCard
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterMotion
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.designsystem.theme.accentOutline
import com.yp.jupiter.ui.feature.player.PlayerVisualization
import com.yp.jupiter.ui.shared.trackCount
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext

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
    LaunchedEffect(model.scan.indexer) {
        model.scan.indexer.state.drop(1).collect { status ->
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
    val status by model.scan.indexer.state.collectAsStateWithLifecycle()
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
    onSound: () -> Unit,
    onAppearance: () -> Unit,
    onLanguage: () -> Unit,
    onOpenScan: () -> Unit,
    onMaintenance: () -> Unit,
    onBackup: () -> Unit,
    onAbout: () -> Unit,
    selected: Int,
) {
    val settings by model.preferences.settings.collectAsStateWithLifecycle()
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
    val sound = selected == R.string.sound
    val appearance = selected == R.string.appearance
    val language = selected == R.string.language
    Column(verticalArrangement = Arrangement.spacedBy(JupiterSpacing.section)) {
        SettingsGroup(R.string.settings_audio) {
            SettingsLink(stringResource(R.string.playback_settings), playback,
                JupiterIcons.Music, onPlayback, wide && !appearance && !language && !sound)
            SettingsLink(stringResource(R.string.sound), soundSummary(model),
                JupiterIcons.SlidersHorizontal, onSound, wide && sound)
            VisualizationSwitch(model)
            if (settings.visualizationEnabled) BluetoothTiming(model)
        }
        SettingsGroup(R.string.settings_personalization) {
            SettingsLink(stringResource(R.string.appearance), theme, JupiterIcons.Palette,
                onAppearance, wide && appearance, Color(settings.accent))
            SettingsLink(stringResource(R.string.language), languageSummary(),
                JupiterIcons.Languages, onLanguage, wide && language)
        }
        SettingsGroup(R.string.tab_library) {
            SettingsLink(stringResource(R.string.music_library), librarySummary(model),
                JupiterIcons.Folder, onOpenScan, opensPage = true)
            SettingsLink(stringResource(R.string.maintenance), stringResource(R.string.maintenance_summary),
                JupiterIcons.Search, onMaintenance, opensPage = true)
            SettingsLink(stringResource(R.string.backup_title), stringResource(R.string.backup_summary),
                JupiterIcons.Download, onBackup, opensPage = true)
        }
        SettingsGroup(R.string.settings_about) {
            SettingsLink(stringResource(R.string.about), version?.let {
                stringResource(R.string.about_version, it)
            }, JupiterIcons.Info, onAbout, opensPage = true)
        }
    }
}

@Composable
private fun SettingsGroup(title: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
        Text(stringResource(title), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall)
        SettingsCard { content() }
    }
}

@Composable
private fun VisualizationSwitch(model: MobileModel) {
    val settings by model.preferences.settings.collectAsStateWithLifecycle()
    SettingSwitch(
        stringResource(R.string.visualization), stringResource(R.string.visualization_hint).takeUnless { LocalWideLayout.current },
        settings.visualizationEnabled, JupiterIcons.Spectrum,
    ) { enabled -> model.preferences.update { it.copy(visualizationEnabled = enabled) } }
}

@Composable
private fun BluetoothTiming(model: MobileModel) {
    val route by model.playback.bluetoothSync.collectAsStateWithLifecycle(null)
    val device = route ?: return
    var editing by remember(device.deviceKey) { mutableStateOf(false) }
    val title = stringResource(R.string.bluetooth_sync)
    val automatic = stringResource(R.string.sync_auto)
    val current = if (device.offsetMs == 0) automatic else stringResource(R.string.sync_ms, device.offsetMs)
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
    ThemedDialog(title, { editing = false }, actions = {
        TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) }
        Button(onClick = {
            playback.setBluetoothOffset(device.deviceKey, offset)
            editing = false
        }) { Text(stringResource(R.string.apply)) }
    }) {
        PopupBody {
            Caption(device.name)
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
            TextButton(onClick = {
                playback.setBluetoothOffset(device.deviceKey, 0)
                editing = false
            }) { Text(stringResource(R.string.sync_reset)) }
        }
    }
}

@Composable
private fun SettingsLink(title: String, summary: String?, icon: ImageVector, onClick: () -> Unit, selected: Boolean = false, sample: Color? = null, opensPage: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = JupiterSpacing.touch).focusOutline()
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .14f) else Color.Transparent)
            .semantics { if (selected) this.selected = true }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = JupiterSpacing.related),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(JupiterSpacing.subtitle)) {
            Label(title)
            if (summary != null) Caption(summary)
        }
        if (sample != null) Box(Modifier.size(18.dp).background(sample, CircleShape).accentOutline(MaterialTheme.colorScheme))
        if (!LocalWideLayout.current || opensPage) Icon(JupiterIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PlaybackSettings(model: MobileModel) {
    val settings by model.preferences.settings.collectAsStateWithLifecycle()
    val transitions = settings.transitions
    SettingsCard(Modifier.animateContentSize(tween(JupiterMotion.content))) {
        SettingSwitch(
            stringResource(R.string.crossfade), stringResource(R.string.crossfade_hint), transitions.crossfade,
        ) { enabled ->
            model.preferences.update { it.copy(transitions = it.transitions.copy(crossfade = enabled)) }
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
                    model.preferences.update { it.copy(transitions = it.transitions.copy(seconds = selected)) }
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
    Spacer(Modifier.height(JupiterSpacing.card))
    SettingsCard {
        SettingSwitch(
            stringResource(R.string.gapless),
            stringResource(if (transitions.crossfade) R.string.gapless_crossfade_hint else R.string.gapless_hint),
            transitions.gapless && !transitions.crossfade, enabled = !transitions.crossfade,
        ) { enabled ->
            model.preferences.update { it.copy(transitions = it.transitions.copy(gapless = enabled)) }
        }
    }
}
