package com.yp.jupiter.ui.feature.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yp.jupiter.core.Indexer
import com.yp.jupiter.core.ScanRootId
import com.yp.jupiter.core.ScanState
import com.yp.jupiter.ui.UiFeedback
import com.yp.jupiter.ui.sharing
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class ScanViewModel(val indexer: Indexer, private val feedback: UiFeedback) : ViewModel() {
    internal val folders = indexer.folders.stateIn(viewModelScope, sharing, emptyList())
    internal val audioGranted = MutableStateFlow<Boolean?>(null)
    internal val denied = combine(audioGranted, folders, indexer.state) { granted, roots, scan ->
        (granted == false || (granted == null && scan == ScanState.PermissionRequired)) && roots.none { it.available }
    }.stateIn(viewModelScope, sharing, false)
    internal val permissionRequested = MutableStateFlow(false)
    internal val folderRejected = MutableStateFlow(false)
    internal val scanAcknowledged = MutableStateFlow(false)
    internal val pendingRemoval = MutableStateFlow<ScanRootId?>(null)
    private val sourceWriter = Mutex()

    // Keep the persisted document grant until Undo expires. A new scan or picker
    // selection commits first so the indexer always receives the visible roots.
    private suspend fun commitRemoval() {
        val id = pendingRemoval.value ?: return
        pendingRemoval.value = null
        indexer.removeFolder(id)
        scanAcknowledged.value = true
    }

    internal fun addFolder(uri: String) = feedback.write(viewModelScope) {
        sourceWriter.withLock {
            commitRemoval()
            folderRejected.value = !indexer.addFolder(uri)
            scanAcknowledged.value = true
        }
    }

    private var removalDelay: Job? = null
    internal fun removeFolder(id: ScanRootId, timeoutMs: Long) {
        if (pendingRemoval.value != null) return
        pendingRemoval.value = id
        removalDelay = feedback.write(viewModelScope) {
            delay(timeoutMs)
            val timer = kotlinx.coroutines.currentCoroutineContext()[Job]
            sourceWriter.withLock { if (timer === removalDelay) commitRemoval() }
        }
    }

    internal fun undoRemoval() {
        if (pendingRemoval.value == null) return
        removalDelay?.cancel()
        pendingRemoval.value = null
    }

    internal fun startScan() = feedback.write(viewModelScope) {
        sourceWriter.withLock {
            commitRemoval()
            scanAcknowledged.value = false
            folderRejected.value = false
            indexer.scan()
        }
    }
}
