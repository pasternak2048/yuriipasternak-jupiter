package com.yp.jupiter.ui.feature.backup

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.BackupPreview
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.DestructiveButton
import com.yp.jupiter.ui.designsystem.components.GroupDivider
import com.yp.jupiter.ui.designsystem.components.Label
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.SettingsCard
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import java.time.LocalDate

@Composable
internal fun BackupScreen(model: MobileModel) {
    val backups = model.preferences.backups
    val state by backups.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) backups.exportBackup(context, it)
    }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) backups.previewBackup(context, it)
    }
    val enabled = !state.busy && state.preview == null
    val wide = LocalWideLayout.current
    val shape = MaterialTheme.shapes.small
    val action = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    val export: @Composable () -> Unit = {
        BackupCard(JupiterIcons.Download, R.string.backup_export, R.string.backup_contents) {
            Button(onClick = { create.launch("Jupiter-${LocalDate.now()}.json") }, enabled = enabled,
                modifier = action, shape = shape) { Text(stringResource(R.string.backup_create)) }
        }
    }
    val restore: @Composable () -> Unit = {
        BackupCard(JupiterIcons.Upload, R.string.backup_import, R.string.backup_scan) {
            OutlinedButton(onClick = { choose.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                enabled = enabled, modifier = action, shape = shape) { Text(stringResource(R.string.backup_choose)) }
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(state.busy, state.message) {
        if (state.busy || state.message != null) scroll.scrollTo(0)
    }
    val last by produceState(0L, state.message) { value = backups.lastExportTime(context) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.message?.let {
            val success = it == R.string.backup_saved || it == R.string.backup_restored
            val colors = MaterialTheme.colorScheme
            Surface(shape = shape, color = if (success) colors.primaryContainer else colors.errorContainer) {
                Row(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(if (success) JupiterIcons.Check else JupiterIcons.CircleAlert, null, Modifier.size(20.dp))
                    Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(JupiterIcons.Clock, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Caption(if (last == 0L) stringResource(R.string.backup_never) else stringResource(
                R.string.backup_latest, DateUtils.formatDateTime(context, last,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR)))
        }
        if (wide) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
                Box(Modifier.weight(1f)) { export() }
                Box(Modifier.weight(1f)) { restore() }
            }
        } else {
            export()
            restore()
        }
        Caption(stringResource(R.string.backup_exclusions))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(JupiterIcons.LockKeyhole, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Caption(stringResource(R.string.backup_privacy))
        }
    }
    if (!state.busy) state.preview?.let { preview ->
        RestorePreview(preview, { backups.dismissBackup() }, { backups.restoreBackup() })
    }
}

@Composable
private fun BackupCard(icon: ImageVector, title: Int, description: Int, action: @Composable () -> Unit) {
    val wide = LocalWideLayout.current
    SettingsCard(if (wide) Modifier.fillMaxHeight() else Modifier) {
        Row(Modifier.semantics { heading() }, horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Label(stringResource(title))
        }
        Spacer(Modifier.height(6.dp))
        Caption(stringResource(description))
        if (wide) Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(12.dp))
        action()
    }
}

@Composable
private fun RestorePreview(preview: BackupPreview, cancel: () -> Unit, replace: () -> Unit) {
    val noMatch = preview.matched == 0 && preview.missing > 0
    val colors = MaterialTheme.colorScheme
    ThemedDialog(stringResource(R.string.backup_preview), cancel, actions = {
        CancelButton(cancel)
        DestructiveButton(stringResource(R.string.backup_replace), enabled = !noMatch, onClick = replace)
    }) {
        PopupBody {
            Text(stringResource(R.string.backup_review_warning), style = MaterialTheme.typography.bodyMedium)
            if (preview.missing > 0) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(if (noMatch) R.string.backup_no_match else R.string.backup_skipped),
                    style = MaterialTheme.typography.bodyMedium, color = colors.error)
            }
            Spacer(Modifier.height(12.dp))
            Surface(shape = MaterialTheme.shapes.small, color = colors.surfaceContainerHigh) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    BackupCount(R.string.backup_playlists, preview.playlists)
                    BackupCount(R.string.backup_favorites, preview.favorites)
                    GroupDivider()
                    BackupCount(R.string.backup_matched, preview.matched)
                    BackupCount(R.string.backup_missing, preview.missing)
                }
            }
        }
    }
}

@Composable
private fun BackupCount(label: Int, count: Int) {
    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Label(count.toString())
    }
}
