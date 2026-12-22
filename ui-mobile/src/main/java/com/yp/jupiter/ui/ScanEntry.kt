package com.yp.jupiter.ui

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.ScanState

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
        if (allowed || library.byId.isNotEmpty() || model.audioGranted.value != null) {
            model.audioGranted.value = allowed
        }
        onPauseOrDispose { }
    }
}

@Composable
internal fun ScanScreen(model: MobileModel, onBack: () -> Unit, onLibrary: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scan by model.indexer.state.collectAsStateWithLifecycle()
    val folders by model.folders.collectAsStateWithLifecycle()
    val access by model.audioGranted.collectAsStateWithLifecycle()
    val asked by model.permissionRequested.collectAsStateWithLifecycle()
    val denied by model.denied.collectAsStateWithLifecycle()
    val rejected by model.folderRejected.collectAsStateWithLifecycle()
    val acknowledged by model.scanAcknowledged.collectAsStateWithLifecycle()
    val permanent = asked && access == false && activity?.shouldShowRequestPermissionRationale(audioPermission) == false
    val grantLabel = stringResource(if (permanent) R.string.open_settings else R.string.grant_access)
    var pendingScan by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        model.audioGranted.value = granted
        model.permissionRequested.value = true
        if (granted && pendingScan) model.startScan()
        pendingScan = false
    }
    val folderPicker = rememberLauncherForActivityResult(LocalFolder) { uri ->
        if (uri != null) model.addFolder(uri.toString())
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
        if (access == true || folders.any { it.available }) model.startScan() else requestAccess(andScan = true)
    }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 18.dp)) {
        item { BackAction(onBack = onBack) }
        item {
            val status = scan
            when {
                status is ScanState.Running -> ScanProgress(status, model.indexer::cancel)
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
            TextButton(onClick = { folderPicker.launch(null) }, enabled = status !is ScanState.Running) {
                Icon(JupiterIcons.Plus, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.add_folder))
            }
            if (folders.isNotEmpty()) SectionTitle(stringResource(R.string.selected_folders))
        }
        items(folders, key = { it.id.value }) { folder ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(JupiterIcons.Folder, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(folder.label)
                    if (!folder.available) Text(stringResource(R.string.no_access), style = MaterialTheme.typography.bodySmall)
                }
                ActionIcon(
                    JupiterIcons.X, stringResource(R.string.remove_folder, folder.label),
                    enabled = scan !is ScanState.Running,
                ) { model.removeFolder(folder.id) }
            }
        }
    }
}

@Composable
private fun ScanProgress(scan: ScanState.Running, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
        hint = stringResource(R.string.library_empty_hint),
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
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier
                .size(76.dp)
                .background(colors.surfaceVariant, MaterialTheme.shapes.small)
                .padding(14.dp),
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
internal fun LibrarySettings(onOpenScan: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = stringResource(R.string.tab_library),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 18.dp, bottom = 12.dp).semantics { heading() },
    )
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer, MaterialTheme.shapes.small)
            .padding(15.dp),
    ) {
        Text(
            text = stringResource(R.string.library_settings_hint),
            color = colors.onSurfaceVariant,
            fontSize = 11.67.sp,
            lineHeight = 14.sp,
        )
        ScanAction(stringResource(R.string.scan_library), onOpenScan, showRefreshIcon = true)
    }
}

@Composable
private fun ScanAction(text: String, onClick: () -> Unit, showRefreshIcon: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .focusOutline(),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
        ),
        contentPadding = PaddingValues(13.dp),
    ) {
        if (showRefreshIcon) {
            Icon(JupiterIcons.RefreshCw, contentDescription = null)
            Spacer(Modifier.width(14.dp))
        }
        Text(
            text = text,
            style = if (showRefreshIcon) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}
