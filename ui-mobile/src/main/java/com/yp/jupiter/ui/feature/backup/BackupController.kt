package com.yp.jupiter.ui.feature.backup

import android.app.LocaleManager
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import com.yp.jupiter.core.*
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.feature.library.Category
import com.yp.jupiter.ui.feature.library.LibraryOrder
import com.yp.jupiter.ui.feature.settings.languageTag
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class BackupState(
    val busy: Boolean = false,
    val preview: BackupPreview? = null,
    val message: Int? = null,
)

internal class BackupController(
    private val scope: CoroutineScope,
    private val store: LibraryBackup,
    private val playback: Playback,
    private val indexer: Indexer,
    private val writer: Mutex,
) {
    private val status = MutableStateFlow(BackupState())
    val state = status.asStateFlow()
    private val updates = Channel<Pair<Boolean, Boolean>>(Channel.CONFLATED)
    val restored = updates.receiveAsFlow()
    private var application: Context? = null

    suspend fun lastExportTime(context: Context): Long = withContext(Dispatchers.IO) {
        context.prefs("backup").getLong("exportedAt", 0L)
    }

    fun dismissBackup() {
        if (!status.value.busy) status.value = BackupState()
    }

    private fun runTask(block: suspend () -> BackupState) {
        if (status.value.busy) return
        status.value = BackupState(busy = true)
        scope.launch {
            status.value = try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                BackupState(message = R.string.backup_failed)
            }
        }
    }

    fun exportBackup(context: Context, uri: Uri) {
        val app = context.applicationContext
        runTask {
            val sound = playback.sound.value
            writer.withLock {
                withContext(Dispatchers.IO) {
                    val extras = BackupExtras(
                        sound, app.languageTag(), app.prefs("display").getBoolean("followSystem", false),
                        app.prefs("favorite_folders").getStringSet("paths", null).orEmpty().toSet(),
                        app.prefs("library_order").all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap(),
                    )
                    requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).use { store.export(it, extras) }
                    app.prefs("backup").edit { putLong("exportedAt", System.currentTimeMillis()) }
                }
            }
            BackupState(message = R.string.backup_saved)
        }
    }

    fun previewBackup(context: Context, uri: Uri) {
        val app = context.applicationContext
        runTask {
            val preview = withContext(Dispatchers.IO) {
                requireNotNull(app.contentResolver.openInputStream(uri)).use { store.preview(it) }
            }
            application = app
            if (preview.matched == 0 && preview.missing > 0) BackupState(message = R.string.backup_no_match)
            else BackupState(preview = preview)
        }
    }

    fun restoreBackup() {
        val preview = state.value.preview ?: return
        val app = application ?: return
        runTask {
            val current = playback.state.value
            if (current.playing || current.playWhenReady) return@runTask BackupState(message = R.string.backup_playing)
            check(indexer.state.value !is ScanState.Running)
            writer.withLock {
                playback.replaceHistory { withContext(Dispatchers.IO) { store.restore(preview) } }
            }
            val extras = preview.extras
            try {
                playback.setSound(extras.sound)
                val recreate = withContext(Dispatchers.IO) { app.applyExtras(extras) }
                updates.trySend(extras.followSystem to recreate)
                BackupState(message = R.string.backup_restored)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                BackupState(message = R.string.backup_partial)
            }
        }
    }
}

private fun Context.prefs(name: String) = getSharedPreferences(name, Context.MODE_PRIVATE)

// Restore must detect disk failures. KTX edit(commit = true) discards the result.
@android.annotation.SuppressLint("UseKtx")
private fun SharedPreferences.restore(write: SharedPreferences.Editor.() -> Unit) {
    val editor = edit()
    editor.write()
    check(editor.commit())
}

private fun Context.applyExtras(extras: BackupExtras): Boolean {
    prefs("favorite_folders").restore { putStringSet("paths", extras.folders) }
    prefs("library_order").restore {
        clear()
        Category.entries.forEach { category ->
            val name = extras.orders[category.name]
            if (LibraryOrder.entries.any { it.name == name && it.supports(category) }) putString(category.name, name)
        }
    }
    prefs("display").restore { putBoolean("followSystem", extras.followSystem) }
    if (languageTag() == extras.language) return false
    if (Build.VERSION.SDK_INT >= 33) {
        getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(extras.language)
        return false
    }
    prefs("language").restore { putString("tag", extras.language) }
    return true
}
