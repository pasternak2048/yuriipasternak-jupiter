package com.yp.jupiter.data

/** A locator identifies a file across overlapping roots. It is never sufficient evidence by itself. */
internal data class AudioFile(
    val rootId: String,
    val uri: String,
    val locator: String,
    val name: String,
    val folder: String,
    val mimeType: String,
    val sizeBytes: Long,
    val modifiedAtMs: Long,
    val generation: Long? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0,
    val year: Int = 0,
)

internal fun tagYear(value: String) = value.take(4).toIntOrNull()?.takeIf { it in 1000..9999 }

internal interface AudioFiles {
    suspend fun quality(uri: String): com.yp.jupiter.core.AudioQuality? = null
    suspend fun evidence(uri: String): String?
    suspend fun metadata(file: AudioFile): TrackRow?
    suspend fun cover(uri: String, edge: Int): ByteArray?
}

internal data class Inventory(
    val roots: List<ScanRootRow>,
    val files: List<AudioFile>,
    val permissionRequired: Boolean = false,
) {
    /** A photo write can advance generation without affecting a single audio file. */
    fun matches(other: Inventory): Boolean {
        if (permissionRequired != other.permissionRequired || files != other.files) return false
        if (roots.size != other.roots.size) return false
        return roots.zip(other.roots).all { (before, after) ->
            before.copy(generation = after.generation) == after &&
                (before.generation == null || (after.generation ?: -1L) >= before.generation)
        }
    }
}

internal data class ScanSnapshot(
    val roots: List<ScanRootRow>,
    val tracks: List<TrackRow>,
    val sources: List<SourceRow>,
)

internal data class ScanDelta(
    val roots: List<ScanRootRow>,
    val tracks: List<TrackRow>,
    val sources: List<SourceRow>,
    val availableCount: Int,
    val skipped: Int,
)

internal data class InspectedFile(
    val file: AudioFile,
    val evidence: String,
    val metadata: TrackRow,
    val refreshed: Boolean,
)

private data class SourceKey(val rootId: String, val uri: String)
private data class PhysicalFile(val locator: String, val evidence: String)

/** Staging lives only for a manual run. Discarding the run cannot expose partial results in Room. */
internal class ScanPlan(private val before: ScanSnapshot, private val inventory: Inventory) {
    private val oldRoots = before.roots.associateBy { it.rootId }
    private val roots = inventory.roots.associateBy { it.rootId }
    private val tracks = before.tracks.associateBy { it.trackId }
    private val sources = before.sources.associateBy { SourceKey(it.rootId, it.uri) }

    suspend fun inspect(file: AudioFile, audio: AudioFiles): InspectedFile? {
        val old = sources[SourceKey(file.rootId, file.uri)]
        // Backfill migrated rows from the inventory when possible, otherwise read tags once.
        val track = old?.trackId?.let(tracks::get)?.let {
            when {
                it.titleMissing == null -> null
                it.year >= 0 -> it
                file.year > 0 -> it.copy(year = file.year)
                else -> null
            }
        }
        val root = roots.getValue(file.rootId)
        val previous = oldRoots[file.rootId]
        val trustedRoot = previous != null && previous.available &&
            previous.providerVersion == root.providerVersion &&
            (previous.generation == null || (root.generation ?: -1) >= previous.generation)
        val unchanged = old != null && old.available && !old.needsRetry && old.identityEvidence.isNotEmpty() &&
            old.locator == file.locator && old.modifiedAtMs == file.modifiedAtMs &&
            old.sizeBytes == file.sizeBytes && old.generation == file.generation

        // Generation is trustworthy only within the same mounted provider version and watermark.
        if (trustedRoot && unchanged && old != null && track != null && file.generation != null &&
            previous?.generation != null && file.generation <= previous.generation
        ) {
            return InspectedFile(file, old.identityEvidence, track, refreshed = false)
        }

        val evidence = audio.evidence(file.uri) ?: return null
        // API 29 and document trees have no reliable generation. Verify even a matching size/time.
        if (trustedRoot && unchanged && old != null && track != null && file.generation == null &&
            file.modifiedAtMs > 0 && file.sizeBytes > 0 &&
            old.identityEvidence == evidence
        ) {
            return InspectedFile(file, evidence, track, refreshed = false)
        }
        val metadata = audio.metadata(file) ?: return null
        return InspectedFile(file, evidence, metadata, refreshed = true)
    }

    fun reconcile(inspected: List<InspectedFile?>, now: Long): ScanDelta {
        require(inspected.size == inventory.files.size)
        val groups = inspected.filterNotNull().groupBy { PhysicalFile(it.file.locator, it.evidence) }
        val liveKeys = inventory.files.mapTo(HashSet()) { SourceKey(it.rootId, it.uri) }
        val oldByFile = before.sources.groupBy { PhysicalFile(it.locator, it.identityEvidence) }
        val oldByEvidence = before.sources.groupBy { it.identityEvidence }
        val unreadable = inventory.files.indices.mapNotNullTo(hashSetOf()) { index ->
            if (inspected[index] == null) inventory.files[index].let { SourceKey(it.rootId, it.uri) } else null
        }
        // After A moves to B its old source remains as a tombstone. If a copy
        // returns at A, reserve the live track for B regardless of inventory order.
        val liveOwners = before.sources.mapNotNull { old ->
            val file = PhysicalFile(old.locator, old.identityEvidence)
            val waiting = SourceKey(old.rootId, old.uri) in unreadable || roots[old.rootId]?.available == false
            if ((old.available || old.needsRetry) && (file in groups || waiting)) {
                old.trackId?.let { it to file }
            } else null
        }.toMap()
        val claimed = mutableSetOf<Long>()
        val occurrences = groups.keys.groupingBy { it.evidence }.eachCount()
        val changedTracks = mutableListOf<TrackRow>()
        val changedSources = mutableListOf<SourceRow>()
        var nextId = (before.tracks.maxOfOrNull { it.trackId } ?: 0L) + 1L

        for ((file, aliases) in groups) {
            val existing = aliases.mapNotNull { alias ->
                val old = sources[SourceKey(alias.file.rootId, alias.file.uri)] ?: return@mapNotNull null
                old.trackId?.takeIf { old.available && old.locator == file.locator && old.identityEvidence == file.evidence }
            }.distinct().singleOrNull()
            val same = existing ?: oldByFile[file].orEmpty().mapNotNull { it.trackId }.distinct().singleOrNull()
            // MediaStore can keep the row URI on rename. Match that row only with
            // verified audio evidence and no competing live file at the old path.
            val renamed = aliases.mapNotNull { alias ->
                val old = sources[SourceKey(alias.file.rootId, alias.file.uri)] ?: return@mapNotNull null
                old.trackId?.takeIf {
                    old.identityEvidence == file.evidence && PhysicalFile(old.locator, file.evidence) !in groups
                }
            }.distinct().singleOrNull()
            val moved = if (same == null && renamed == null && occurrences[file.evidence] == 1) {
                // A copy or a temporarily offline alias is not proof of a move.
                val candidates = oldByEvidence[file.evidence].orEmpty()
                candidates.takeIf { rows ->
                    rows.all { roots[it.rootId]?.available == true && SourceKey(it.rootId, it.uri) !in liveKeys }
                }?.mapNotNull { it.trackId }?.distinct()?.singleOrNull()
            } else null
            val prior = (same ?: renamed ?: moved)?.takeIf { id ->
                (liveOwners[id] ?: file) == file && claimed.add(id)
            }?.let(tracks::get)
            val best = aliases.firstOrNull { it.refreshed } ?: aliases.first()
            val track = best.metadata.copy(
                fileName = best.file.name,
                folder = best.file.folder,
                trackId = prior?.trackId ?: nextId++,
                addedAtMs = prior?.addedAtMs ?: now,
                artworkRevision = (prior?.artworkRevision ?: 0L) + if (best.refreshed) 1L else 0L,
            )
            if (track != prior) changedTracks += track
            for ((item, evidence) in aliases) {
                val row = SourceRow(
                    rootId = item.rootId, uri = item.uri, trackId = track.trackId, locator = item.locator,
                    sizeBytes = item.sizeBytes, modifiedAtMs = item.modifiedAtMs,
                    generation = item.generation, identityEvidence = evidence,
                )
                if (sources[SourceKey(item.rootId, item.uri)] != row) changedSources += row
            }
        }

        var skipped = 0
        inspected.forEachIndexed { index, result ->
            if (result != null) return@forEachIndexed
            skipped++
            val file = inventory.files[index]
            val old = sources[SourceKey(file.rootId, file.uri)]
            val retry = (old ?: SourceRow(file.rootId, file.uri, null, file.locator))
                .copy(available = false, needsRetry = true)
            if (old != retry) changedSources += retry
        }
        // Only complete, readable roots may declare files missing. Offline roots retain their rows.
        for ((key, source) in sources) {
            if ((source.available || source.needsRetry) && roots[key.rootId]?.available == true && key !in liveKeys) {
                changedSources += source.copy(available = false, needsRetry = false)
            }
        }
        return ScanDelta(
            inventory.roots.filter { oldRoots[it.rootId] != it },
            changedTracks, changedSources, groups.size, skipped,
        )
    }
}
