package com.yp.jupiter.ui.feature.scan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.ScanState
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.Label
import com.yp.jupiter.ui.designsystem.components.SectionTitle
import com.yp.jupiter.ui.designsystem.components.SettingsCard
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.designsystem.theme.accentBorder
import com.yp.jupiter.ui.feature.settings.librarySummary
import com.yp.jupiter.ui.shared.trackCount

private val audioPermission: String
    get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

private object LocalFolder : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent =
        super.createIntent(context, input)
            .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
}

@Composable
internal fun ObserveAudioAccess(model: MobileModel, library: LibraryView) {
    val context = LocalContext.current
    LifecycleResumeEffect(model, library) {
        // A first launch with no request yet is the empty library, not a refusal.
        val allowed = context.checkSelfPermission(audioPermission) == PackageManager.PERMISSION_GRANTED
        if (allowed || library.byId.isNotEmpty() || model.scan.audioGranted.value != null) {
            model.scan.audioGranted.value = allowed
        }
        onPauseOrDispose { }
    }
}

@Composable
internal fun ScanScreen(model: MobileModel, onLibrary: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scan by model.scan.indexer.state.collectAsStateWithLifecycle()
    val folders by model.scan.folders.collectAsStateWithLifecycle()
    val pendingRemoval by model.scan.pendingRemoval.collectAsStateWithLifecycle()
    val accessibility = LocalAccessibilityManager.current
    val access by model.scan.audioGranted.collectAsStateWithLifecycle()
    val asked by model.scan.permissionRequested.collectAsStateWithLifecycle()
    val denied by model.scan.denied.collectAsStateWithLifecycle()
    val rejected by model.scan.folderRejected.collectAsStateWithLifecycle()
    val acknowledged by model.scan.scanAcknowledged.collectAsStateWithLifecycle()
    val permanent = asked && access == false && activity?.shouldShowRequestPermissionRationale(audioPermission) == false
    val grantLabel = stringResource(if (permanent) R.string.open_settings else R.string.grant_access)
    var pendingScan by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        model.scan.audioGranted.value = granted
        model.scan.permissionRequested.value = true
        if (granted && pendingScan) model.scan.startScan()
        pendingScan = false
    }
    val folderPicker = rememberLauncherForActivityResult(LocalFolder) { uri ->
        if (uri != null) model.scan.addFolder(uri.toString())
    }
    fun requestAccess(andScan: Boolean) {
        if (permanent) {
            val app = "package:${context.packageName}".toUri()
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
        } else {
            pendingScan = andScan
            request.launch(audioPermission)
        }
    }
    fun start() {
        if (access == true || folders.any { it.available }) model.scan.startScan() else requestAccess(andScan = true)
    }
    val wide = LocalWideLayout.current
    val controls: @Composable () -> Unit = {
        val status = scan
        when {
            status is ScanState.Running -> ScanProgress(status, model.scan.indexer::cancel)
            denied -> MusicPrompt(
                stringResource(R.string.no_access), stringResource(R.string.allow_audio),
                grantLabel, { requestAccess(andScan = false) }, JupiterIcons.LockKeyhole,
            )
            status == ScanState.Failed -> MusicPrompt(
                stringResource(R.string.scan_failed), stringResource(R.string.try_again),
                stringResource(R.string.scan_library), ::start, JupiterIcons.CircleAlert,
            )
            status is ScanState.Complete && !acknowledged -> {
                val found = stringResource(R.string.scan_found, trackCount(status.count))
                val skipped = if (status.skipped > 0) " " + stringResource(R.string.scan_skipped, status.skipped) else ""
                MusicPrompt(
                    stringResource(R.string.scan_done), found + skipped, stringResource(R.string.go_to_library),
                    onLibrary, JupiterIcons.Check,
                )
            }
            else -> ManualScan(::start)
        }
        if (!denied && access != true && folders.any { it.available } && status !is ScanState.Running) {
            TextButton(onClick = { requestAccess(andScan = false) }) { Text(grantLabel) }
        }
        if (rejected) Text(stringResource(R.string.no_access), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val sources: @Composable () -> Unit = {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 18.dp)) {
            if (!wide) item { controls() }
            item {
                SettingsCard {
                    if (!wide) Caption(librarySummary(model))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card),
                    ) {
                        Icon(JupiterIcons.Music, null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Label(stringResource(R.string.default_music_folder))
                            Caption(stringResource(if (access == false) R.string.no_access else R.string.includes_subfolders))
                        }
                    }
                }
                TextButton(onClick = { folderPicker.launch(null) }, enabled = scan !is ScanState.Running && pendingRemoval == null) {
                    Icon(JupiterIcons.Plus, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.add_folder))
                }
                if (folders.isNotEmpty()) SectionTitle(stringResource(R.string.selected_folders))
            }
            items(folders, key = { it.id.value }) { folder ->
                if (pendingRemoval == folder.id) {
                    Row(
                        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.scan_folder_removed, folder.label), Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = model.scan::undoRemoval) { Text(stringResource(R.string.queue_undo)) }
                    }
                    return@items
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(JupiterIcons.Folder, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(folder.label)
                        if (!folder.available) Text(stringResource(R.string.no_access), style = MaterialTheme.typography.bodySmall)
                    }
                    ActionIcon(
                        JupiterIcons.X, stringResource(R.string.remove_folder, folder.label),
                        enabled = scan !is ScanState.Running && pendingRemoval == null,
                    ) {
                        val timeout = accessibility?.calculateRecommendedTimeoutMillis(
                            6000L, containsText = true, containsControls = true,
                        ) ?: 6000L
                        model.scan.removeFolder(folder.id, timeout)
                    }
                }
            }
        }
    }
    if (wide) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.section)) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                item { controls() }
            }
            Column(Modifier.weight(1f)) {
                Caption(librarySummary(model))
                sources()
            }
        }
    } else {
        sources()
    }
}

@Composable
private fun ScanProgress(scan: ScanState.Running, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = JupiterSpacing.inset, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(JupiterSpacing.card),
    ) {
        SectionTitle(stringResource(R.string.scan_running))
        if (scan.total == 0) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            val progress = (scan.processed.toFloat() / scan.total).coerceIn(0f, 1f)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            val percent = (100L * scan.processed / scan.total).coerceIn(0L, 100L)
            Text(stringResource(R.string.scan_progress, percent), fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
internal fun EmptyLibrary(denied: Boolean, onOpenScan: () -> Unit) {
    MusicPrompt(
        title = stringResource(if (denied) R.string.no_access else R.string.library_empty),
        hint = stringResource(if (denied) R.string.allow_audio else R.string.library_empty_hint),
        action = stringResource(R.string.open_scan),
        onClick = onOpenScan,
    )
}

@Composable
internal fun ManualScan(onStart: () -> Unit) {
    MusicPrompt(
        title = stringResource(R.string.local_music),
        hint = stringResource(R.string.manual_scan_hint),
        action = stringResource(R.string.scan_library),
        onClick = onStart,
    )
}

@Composable
internal fun MusicPrompt(
    title: String,
    hint: String,
    action: String? = null,
    onClick: (() -> Unit)? = null,
    icon: ImageVector = JupiterIcons.Music,
) {
    val colors = MaterialTheme.colorScheme
    val wide = LocalWideLayout.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = JupiterSpacing.inset, vertical = if (wide) 8.dp else 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (wide) 6.dp else 12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier
                .size(if (wide) 48.dp else 76.dp)
                .background(colors.surfaceVariant, MaterialTheme.shapes.small)
                .padding(if (wide) 8.dp else 14.dp),
        )
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = hint,
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
        if (action != null && onClick != null) ScanAction(action, onClick)
    }
}

@Composable
private fun ScanAction(text: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = Modifier
            .padding(top = if (LocalWideLayout.current) 2.dp else 12.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .focusOutline(),
        shape = MaterialTheme.shapes.medium,
        border = colors.accentBorder,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
        ),
        contentPadding = PaddingValues(13.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}
