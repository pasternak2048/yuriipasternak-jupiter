package com.yp.jupiter.ui.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yp.jupiter.core.Indexer
import com.yp.jupiter.core.LibraryBackup
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.Preferences
import com.yp.jupiter.core.UserSettings
import com.yp.jupiter.ui.UiFeedback
import com.yp.jupiter.ui.feature.backup.BackupController
import com.yp.jupiter.ui.sharing
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class SettingsViewModel(
    private val preferences: Preferences,
    backup: LibraryBackup,
    playback: Playback,
    indexer: Indexer,
    private val feedback: UiFeedback,
) : ViewModel() {
    // Restoring preferences and ordinary updates must share one writer.
    private val settingsWriter = Mutex()
    internal val backups = BackupController(viewModelScope, backup, playback, indexer, settingsWriter)
    internal val settings = preferences.settings.stateIn(viewModelScope, sharing, UserSettings())

    internal fun update(change: (UserSettings) -> UserSettings) = feedback.write(viewModelScope) {
        settingsWriter.withLock { preferences.saveSettings(change(preferences.settings.first())) }
    }
}
