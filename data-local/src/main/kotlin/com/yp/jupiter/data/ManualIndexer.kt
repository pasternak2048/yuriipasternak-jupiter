package com.yp.jupiter.data

import androidx.room.withTransaction
import com.yp.jupiter.core.Indexer
import com.yp.jupiter.core.ScanRoot
import com.yp.jupiter.core.ScanRootId
import com.yp.jupiter.core.ScanState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal interface ScanProvider {
    /** Access checks may hide revoked roots on restart. They must never enumerate files. */
    fun accessible(root: ScanRootRow): Boolean
    suspend fun retain(treeUri: String): ScanRootRow?
    fun release(treeUri: String)
    suspend fun inventory(known: List<ScanRootRow>): Inventory
}

internal class InventoryChanged : Exception()

/** One process-scoped writer. Navigation and rotation only reattach to its StateFlow. */
internal class ManualIndexer(
    private val db: JupiterDatabase,
    private val provider: ScanProvider,
    private val audio: AudioFiles,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : Indexer {
    private val dao = db.catalog()
    private val writer = Mutex()
    private val status = MutableStateFlow<ScanState>(ScanState.Idle)
    private var active: Job? = null
    override val state = status.asStateFlow()
    override val folders: Flow<List<ScanRoot>> = dao.folders()
        .map { rows -> rows.map { ScanRoot(ScanRootId(it.rootId), it.label, it.available) } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    init {
        scope.launch {
            writer.withLock {
                for (root in dao.roots()) {
                    if (root.available && !provider.accessible(root)) dao.putRoot(root.copy(available = false))
                }
            }
        }
    }

    @Synchronized
    override fun scan() {
        // A terminal result may be observed just before the previous job releases the writer.
        if (status.value is ScanState.Running) return
        status.value = ScanState.Running(0, 0)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                writer.withLock { runScan() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                status.value = ScanState.PermissionRequired
            } catch (_: Exception) {
                status.value = ScanState.Failed
            }
        }
        active = job
        job.invokeOnCompletion { failure ->
            synchronized(this) {
                if (job === active && failure is CancellationException && status.value is ScanState.Running) {
                    status.value = ScanState.Cancelled
                }
            }
        }
        job.start()
    }

    @Synchronized
    override fun cancel() {
        active?.cancel()
    }

    override suspend fun addFolder(treeUri: String): Boolean = withContext(Dispatchers.IO) {
        writer.withLock {
            val existing = dao.roots().firstOrNull { it.treeUri == treeUri }
            val folder = provider.retain(treeUri) ?: return@withLock false
            try {
                dao.putRoot(folder.copy(rootId = existing?.rootId ?: folder.rootId))
                true
            } catch (failure: Exception) {
                if (existing == null) provider.release(treeUri)
                throw failure
            }
        }
    }

    override suspend fun removeFolder(id: ScanRootId) = withContext(Dispatchers.IO) {
        writer.withLock {
            val tree = dao.roots().firstOrNull { it.rootId == id.value }?.treeUri ?: return@withLock
            dao.removeRoot(id.value)
            provider.release(tree)
        }
    }

    private suspend fun runScan() {
        val snapshot = db.withTransaction { ScanSnapshot(dao.roots(), dao.allTracks(), dao.allSources()) }
        repeat(2) { attempt ->
            try {
                val view = provider.inventory(snapshot.roots)
                val plan = ScanPlan(snapshot, view)
                val staged = inspect(plan, view.files)
                val verified = provider.inventory(snapshot.roots)
                if (view.roots.any { it.available && !provider.accessible(it) }) throw SecurityException()
                if (!view.matches(verified)) throw InventoryChanged()
                val delta = plan.reconcile(staged, System.currentTimeMillis())
                currentCoroutineContext().ensureActive()
                // Cancellation before publication discards staging. Once publishing, commit wins.
                withContext(NonCancellable) {
                    db.withTransaction {
                        delta.roots.forEach { dao.putRoot(it) }
                        delta.tracks.chunked(256).forEach { dao.putTracks(it) }
                        delta.sources.chunked(256).forEach { dao.putSources(it) }
                    }
                    status.value = if (view.permissionRequired) ScanState.PermissionRequired
                    else ScanState.Complete(delta.availableCount, delta.skipped)
                }
                return
            } catch (changed: InventoryChanged) {
                if (attempt == 1) throw changed
                status.value = ScanState.Running(0, 0)
            }
        }
    }

    private suspend fun inspect(plan: ScanPlan, files: List<AudioFile>): List<InspectedFile?> = coroutineScope {
        status.value = ScanState.Running(0, files.size)
        val staged = ArrayList<InspectedFile?>(files.size)
        // Bound concurrent descriptors and avoid creating a coroutine per library item.
        for (batch in files.chunked(3)) {
            ensureActive()
            staged.addAll(batch.map { file -> async { plan.inspect(file, audio) } }.awaitAll())
            status.value = ScanState.Running(staged.size, files.size)
        }
        staged
    }
}
