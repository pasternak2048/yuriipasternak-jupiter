# Jupiter mobile architecture

**Architecture approved · implementation authorized · 2026-12-20.** Galileo designed the boundaries. Juno integrated the [discovery record](../tasks/architecture-discovery.md). The [product baseline](product.md) governs scope. [MVP coverage](mvp-coverage.md) traces the approved UI to acceptance checks. The [audio validation plan](audio-validation.md) governs engine selection.

## Implementation baseline

Build the offline Android edition with a shared Kotlin core, one local database and a service that owns playback. Use Media3 for the Android session and controller. Use ExoPlayer as the initial renderer in `:playback`. Keep the renderer replaceable until **both gapless and configurable crossfade** pass on agreed devices. The first 8,000-track demonstration proves only indexing, browsing and playback. All mobile MVP requirements still apply.

## Boundaries

**Current implementation.** The five modules below are active. The first slice uses immutable lists of lightweight metadata observed from Room. Mobile projections run off the main thread and render in lazy lists. Selected queue IDs travel in process, with revision checks on mutations. The public media session exposes the current track and anonymous navigation slots. Full queue membership, source URIs and history remain private. Pagination and normalized credit projections below describe potential scaling work. The [implementation record](../tasks/implementation.md) distinguishes executed checks from the design targets.

Each arrow means a compile-time dependency within Jupiter. The three libraries in the middle have no dependency on one another.

```text
:app ──┬──> :ui-mobile  ──> :core
       ├──> :playback   ──> :core
       ├──> :data-local ──> :core
       └──────────────────> :core
```

| Module | Owns | Boundary |
| --- | --- | --- |
| `:core` | Kotlin/JVM IDs, immutable commands and snapshots, queue order, history and transition policies, application interfaces | No Android, Room, Compose or Media3 types. Pure policies tested with fake clocks. |
| `:data-local` | MediaStore, embedded tag and artwork readers, Room, scan staging, collections, history and preferences | Implements storage interfaces. No player or screen logic. |
| `:playback` | Session service, controller client, queue coordinator, Android focus and engine adapters | Consumes core storage interfaces. Media3 and mutable deck state stay private. |
| `:ui-mobile` | Compose, screen state, navigation, gestures, permission requests and presentation of authorized states | Observes core ports. Never opens a database or controls a decoder. |
| `:app` | Application and Activity entry points, manifest assembly, dependency bindings | Chooses implementations. One process. No duplicate queue or domain rules. |

A single module would simplify the first build but permit UI and renderer dependencies to spread. The five approved boundaries protect two concrete change points, rendering and presentation. Keep features in packages until build cost or reuse warrants a split. [Android modularization patterns](https://developer.android.com/topic/modularization/patterns) inform the dependency direction.

### Mobile UI packages

Within `:ui-mobile`, keep reusable visuals independent of screen state. The activity builds a lightweight `MobileModel` that wires the existing core ports to eight independently retained ViewModels. The activity’s ViewModelStore owns their lifetimes. Navigation between tabs does not restart work. Challenges observes local listening evidence when enabled. Core selects targets and evaluates progress, while data-local owns the private journal and Room 7 evidence. See [Challenges](challenges.md).

- Library owns the catalog projection, shared artwork cache and feedback channel. Statistics shares one replayed statistics stream with Home and provides play counts and history.
- Search saves only its query through SavedStateHandle. Rebuild results from the current catalog. Home derives shelves from the same catalog, statistics and distinct current track IDs. Heavy projections run off the main thread and keep the five-second subscription grace period.
- Collection routes playlist changes through existing core operations and owns file exchange. Scan retains folder-removal undo and serializes changes to source grants. Settings shares one writer lock with backup restore.
- Playback remains service-owned. Recreating screens must never issue a scan or start playback.

| Package | Responsibility |
|---|---|
| `designsystem.theme`, `designsystem.icons` | Color, typography, shape, spacing and motion definitions, adaptive layout flag and Lucide vectors. |
| `designsystem.components` | Controls, text, fields, headers, dialogs and feedback. Accept values, slots and callbacks. Keep feature logic and view models out. |
| `shared` | Reusable music UI such as artwork, track rows, mini-player, gestures and reordering. |
| `feature.*` | Screen-specific state and interactions. Cross-feature track menus and track lists live in `feature.track` because they coordinate playlists, editing and playback. |
| `navigation` | Entry points, destinations, back handling, layout frame, rail and bottom navigation. |

Use debug-only component previews for visual checks. Run `ComponentTest` for control semantics, touch targets and font scaling, and `MobileFlowTest` for screen behavior in both orientations. Keep launcher widgets in `:app` because Android hosts their RemoteViews.

## Technology choices

| Choice | Why use it here | Cost and alternative |
| --- | --- | --- |
| Kotlin | Value types, sealed results and shared JVM policies support exhaustive transitions and local tests. | Java is viable with more state and callback boilerplate. Revisit native code only for demonstrated DSP needs. |
| [Compose](https://developer.android.com/develop/ui/compose/architecture) | Immutable state fits mini/full playback, themes, custom controls and gesture-driven navigation. | Verify recomposition, layout, focus and list performance. Views remain possible behind the same contracts. |
| [Media3](https://developer.android.com/media/media3/session/player) | Session, controller and a logical Player integrate system controls independently of render strategy. | Playlist crossfade remains unproven. Isolate custom Player and unstable APIs. A platform-only service requires reproducing the session integration. |
| [Room](https://developer.android.com/training/data-storage/room/async-queries) | Relational queries, atomic changes and observable views fit queues, credits and playlists. | Invalidation and migrations need tests. Raw SQLite would require more manual mapping. Keep small settings in the same store for consistency. |
| [MediaStore](https://developer.android.com/training/data-storage/shared/media) | Discovers shared local audio and content URIs per attached volume. | Visibility and provider freshness vary. SAF needs an explicit user flow for documents outside that collection. |
| [Hilt](https://developer.android.com/training/dependency-injection/hilt-android) | Bind interfaces once for app, service and ViewModels. Scope active player resources to the service. | Code generation and build complexity. Constructor injection allows manual wiring if the graph stays small. |
| [Coroutines](https://developer.android.com/kotlin/coroutines/coroutines-best-practices) | Structured cancellation and bounded background work for scanning, commands and checkpoints. | Requires explicit scopes, dispatcher injection and cancellation of blocking reads. Executors require more lifecycle bookkeeping. |
| [Flow and StateFlow](https://developer.android.com/kotlin/flow/stateflow-and-sharedflow) | Observable queries and lifecycle-aware state for screens. | Conflation can lose intermediate events. Serialize commands separately and persist durable effects. Callback APIs stay inside adapters. |

## Application contracts

Use opaque IDs at the application boundary. Return typed outcomes for success, stale revision, invalid input, missing access, unavailable source, unsupported media, cancellation and storage failure. A result that affects ordering includes the committed revision.

| Interface in core | Contract |
| --- | --- |
| `Catalog`, `Artwork` | Page shelves, search, groups, track rows and info with stable sort keys. Resolve an ordered context with an optional selected ID at a given revision. Serve bounded local thumbnail/cover data by opaque key and target size. |
| `Collections`, `Preferences` | Observe Favorites and playlist summaries/details. Toggle, create and add transactionally. Observe/set theme, accent and transition options. Invalid names and durations fail validation. |
| `Indexer` | Explicit start, cancel and retry by run ID. Observe phase, processed/total, real counts, recoverable issues and terminal result. UI owns permission prompts. |
| `Playback` | Start a context at a selected item, in order or atomically shuffled from the first pick. Support play/pause, seek, next/previous, select occurrence, set shuffle/repeat, play next, append, move, remove, shuffle queue and clear. Return snapshot plus revisioned queue pages. |
| `SourceResolver`, `QueueStore`, `History` | Resolve an internal track ID to a verified local source. Load and transactionally checkpoint session state and listening events. No caller-supplied URI is playable. |

Playback publishes current entry, current metadata, queue revision/count, effective order window, repeat/shuffle, transition phase, duration, position anchor and monotonic time, playing intent, actual playing/buffering, allowed commands and failure. The UI interpolates visible time from the anchor and reconciles after seeks and reconnects. Player animation follows active playback and freezes on pause or buffering. High-frequency progress stays out of Room.

## One playback owner

1. Host a single logical `Player` and `MediaSession` in a [MediaSessionService](https://developer.android.com/media/media3/session/background-playback). The Activity holds a controller. Isolate [SimpleBasePlayer](https://developer.android.com/reference/androidx/media3/common/SimpleBasePlayer) if used. Declare `mediaPlayback` and the `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permissions. Keep ongoing playback alive across Activity removal. Release resources on service destruction. Cold media-button restart requires opting in via `MediaButtonReceiver` and `onPlaybackResumption`. Validate the saved queue and access before returning playable items. The separate System UI resumption card requires a MediaLibraryService and is outside the proposed transport controls.
2. Serialize UI, headset, notification, lock-screen, focus, source and engine events on the player application looper. Run I/O off that looper. Return completions with generation and expected revision. Never block audio on a database write. Session state and physical decks reflect the coordinator's decision. Use one internal `PlaybackEngine` interface for prepare pair, play, pause, seek, cancel, stop and timed events. See [handoff rules](audio-validation.md).
3. On selection, send the compact context key, query/sort, revision, start mode and optional selected ID. Resolve ordered IDs inside the service, reject stale ordering, allocate entry IDs and persist the snapshot. Keep later catalog changes from reshuffling it. Expose bounded queue pages to the app and a minimal transport timeline to system controllers. Avoid 8,000-item metadata bundles or artwork across [Binder](https://developer.android.com/reference/android/os/TransactionTooLargeException).
4. Acknowledge queue edits only after transaction commit. A temporary Player state during an asynchronous operation is never a durable acknowledgement. Use expected revisions for moves and removal. Keep a journal of the latest committed current entry, play ID, order revision and position, updated at handoff, pause, completed seek and every 5 seconds of playback. Serialize writes so a delayed checkpoint cannot overwrite a newer queue. Report failure and retain the last valid snapshot on disk errors. Rehydrate paused, validate availability and clamp position. Discard prepared audio. Only explicit play or authorized media-button resumption may restart sound.

**Queue policy for approval.** Starting from a shelf, search, group or playlist snapshots that displayed order. Playlist Shuffle permutes the whole snapshot before picking its first item, in one command. Never briefly play or count the unshuffled first item. Queue selection keeps the same queue. Persist a canonical order and an effective play order. Shuffle mode randomizes remaining entries, disabling it returns to canonical order at the same occurrence. Queue shuffle is a one-time reorder. Explicit moves and play-next must be honored in effective order, including while shuffled. Play-next inserts directly after current, append goes last. Repeat cycles through off, all and one. The Room 3→4 migration adds a repeat-one flag defaulting to false, preserving earlier repeat-all sessions. Use the automatic successor for preloading and completion, and the adjacent entry for explicit skips. A service-scoped sleep timer uses elapsed realtime. End-of-track mode cancels preloading and takes priority over repeat. Timed mode scales local gain alongside focus ducking before pausing. It leaves Cast receiver volume unchanged. End stops unless repeating. Removing current advances to its successor or stops. Clear stops and empties. Validate manual wrap behavior against the prototype's simulated cyclic next/previous before adopting it.

**Errors and focus.** If current playback fails, stop that attempt, retain its queue position and report the error for retry or explicit skip. On permission loss block access and stop affected output. Never silently substitute a different file. One coordinator manages [audio focus](https://developer.android.com/media/optimize/audio-focus). Disable automatic handling on the individual decks. For apps targeting API 35+, require top-app or foreground-service eligibility before requesting focus. Test cold start and denied focus. Pause both sources on transient loss and resume only on gain with unchanged user intent. Apply ducking once to the mix, accounting for platform ducking. Permanent loss, unplug and stop cancel auto-resume. Abandon focus when playback ends.

**Offline privacy.** Limit [controller access](https://developer.android.com/reference/androidx/media3/session/MediaSession.Callback) explicitly. Reserve private commands, queue pages and history for a verified same-UID app client. [Controller trust](https://developer.android.com/reference/androidx/media3/session/MediaSession.ControllerInfo) can include notification listeners. Reject untrusted connections where possible. Limit the shared platform and legacy session itself to necessary transport and sanitized current metadata, with no file URIs, history, private extras or full queue. Deny arbitrary source injection even from trusted external clients. No network permission, accounts, remote artwork, enrichment, telemetry or sensitive logs. Use one audited player factory with [`setUsePlatformDiagnostics(false)`](https://developer.android.com/reference/androidx/media3/exoplayer/ExoPlayer.Builder#setUsePlatformDiagnostics(boolean)) for every instance. [ExoPlayer 1.11.1](https://raw.githubusercontent.com/androidx/media/1.11.1/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/ExoPlayer.java) defaults to reporting playback diagnostics to Android. Removing Internet access alone cannot enforce this policy. Exclude the local store and caches from cloud backup and device transfer with applicable rules, test multiple OS versions and disclose the risk of loss on uninstall. [Android Auto Backup](https://developer.android.com/identity/data/autobackup) can include databases by default and transfer behavior varies by device.

## Local music documents

Core owns lyrics models and M3U matching against the catalog. Mobile UI launches Android document pickers. Playlist references never trigger network requests or arbitrary file reads. Data-local resolves lyrics on demand and stores per-track LRC overrides privately.

TagLib stages edits under the same writer lock as indexing. Verify compressed audio packets and source identity before replacing the file. Preserve the first original in no-backup storage, verify the write and commit catalog changes in Room. See [recovery and permission handling](../tasks/metadata-editor.md).

## Optional Google Cast edition

The [ADR-004](decisions.md#adr-004--isolate-google-cast) keeps the same five modules. The app owns Cast initialization and device dialogs. Playback owns the remote session integration and temporary local HTTP server. The receiver requests the original file and artwork using short-lived URLs restricted to its address. The phone must remain reachable. The receiver handles decoding, so local PCM processing, crossfade and gapless timing do not transfer to the TV.

Use the Default Media Receiver unless a registered receiver ID is supplied. On a stalled load, retry once after 12 seconds from the saved position. Disconnect returns the local queue paused. Validate receiver access, range reads, expiration and server shutdown independently of local audio tests.

## Proposed local schema

Use foreign keys and explicit migrations. A missing file changes availability. It never cascades deletion into user data.

| Relations and keys | Constraints and projections |
| --- | --- |
| `Track(trackId, rawTags, title, artistKey, albumId, disc, number, duration, firstSeen, artRevision)`, `Source(sourceId, trackId, volume, mediaId, uri, providerVersion, generation, size, modified, relativeFolder, identityEvidence, availability)` | Stable app IDs. Unique live locator per volume and media ID. Keep raw tag values, normalized sort/search fields and local provenance. Group folders by volume and relative path. |
| `Artist(artistId, name, sortKey, disambiguator)`, `TrackArtist(trackId, artistId, role, ordinal)`, `Album(albumId, title, albumArtist, year, groupKey)`, `Genre(genreId, name)`, `TrackGenre(trackId, genreId)` | Index both directions of membership and credit order. Keep multi-artist credits and album artist distinct. Do not infer a unique identity solely from a name or split punctuation blindly. |
| `Favorite(trackId, addedAt)`, `Playlist(listId, uniqueName, createdAt)`, `PlaylistItem(listId, trackId, ordinal)` | Favorites is a protected first virtual playlist. Enforce unique membership and order per list, trim names and reserve the Favorites name. |
| `QueueEntry(entryId, trackId, baseOrder, effectiveOrder)`, singleton `QueueState(revision, context, currentEntryId, playId, positionMs, shuffle, repeat)` | Unique ordinals per order. Repeated track IDs are valid. Current refers to a present entry or is null. Commit order, cursor and checkpoint together. |
| `PlayEvent(playId, entryId, trackId, startedAt, listenedMs, lastPosition, endedAt, qualified)`, `Preferences(theme, accent, gapless, crossfade, seconds)` | Historical entry ID is informational and survives queue removal. Index track and recency. Upsert by play ID. Store settings as validated values. |
| `ScanCheckpoint(volume, version, generation)`, `ScanRun(runId, status)`, `Stage(runId, volume, mediaId, …)`, `RetrySource(volume, mediaId, reason)` | Stage invisibly. Index run and locator. Publish changes and checkpoints together. Retry failed metadata reads even without a generation change. |

**Local projections.** Use stable ordering with ID tie-breaks, indexed artist/album/genre/folder joins, and bounded pages. For 8,000 tracks first benchmark literal substring matching on normalized, case-folded title and artist including Ukrainian. Prefix-only search would change the reference. Escape query wildcards. Cancel stale queries. Limit invalidations and thumbnail decoding to visible data.

**Listening rule.** Record a start once per play ID on the [estimated first presented frame with positive planned gain](audio-validation.md). Authored silence counts. Muted preloading, zero-gain frames and queued-but-cancelled output do not. Resuming the same occurrence retains the ID. Repeat or an explicit new play creates another. Count actual elapsed listening separately from seeks and pauses. Attribute overlap once to the logical current for listening time. Use current plus distinct recents for Continue, last play per track for Recently played, first successful discovery for Recently added and qualified counts for Most played. Qualify once when actual listening reaches the earlier of 30 seconds or 50% of duration. For an unknown duration use 30 seconds and re-evaluate when known.

## Manual incremental indexing

1. Start only from a user action, one run at a time. Reattach to its state after navigation or rotation. Propose an application-scoped, cancellable job while the process lives. Process death interrupts it. Clean stale staging on recovery and require manual retry. The playback foreground service never exists to run scans.
2. Use API 29 as the mobile floor for volume discovery and relative folders. For shared audio owned by other apps request [`READ_MEDIA_AUDIO` from API 33](https://developer.android.com/about/versions/13/behavior-changes-13) or `READ_EXTERNAL_STORAGE` through 32, with no broad file access. Enumerate [attached volumes](https://developer.android.com/reference/android/provider/MediaStore) and visible published local audio. Include music in Downloads visible through Audio. Other apps' [Downloads-only documents require SAF](https://developer.android.com/training/data-storage/shared/media). Support manual folder selection via the system tree picker and persist access. Reconcile overlapping roots by verified identity. Retain inaccessible sources and user references.
3. On API 30+, capture provider version and generation per volume before reading. With a matching version, query added or modified rows above the committed watermark through that upper bound plus retry rows. Enumerate lightweight live IDs and audio revision markers separately for removals and races. An offline volume returning requires revalidation of its locators and availability even with unchanged generation. A generation delta alone misses deletions. On version change, rollback of generation or absent checkpoint, reconcile the full volume. API 29 uses a full inventory with size/time hints. Re-read uncertain tags since hints alone miss replacements.
4. Read embedded tags and artwork via local content URIs with bounded workers and cancellation signals. Prefer embedded values over provider fallbacks. Keep source facts and unknown fields, limit decode size and use an evictable revision-keyed artwork cache. Match by verified locator and content evidence. If IDs were reused or moved, require unambiguous evidence before relinking. Otherwise preserve old references as unavailable and assign a new ID. Never merge on title alone.
5. Stage batches, report measured progress and remember per-file failures for retry. Recheck permissions, mounted set, provider versions and generations. A generation is volume-wide. If it rises, recheck the audio inventory. Ignore unrelated changes such as new photos, retaining the initial upper bound. Retry once on a changed audio view or provider reset, then fail safely on persistent churn. Never advance a checkpoint beyond processed rows or durable retry entries. A missing volume is offline. Only mark absent rows unavailable after complete verified enumeration. Compare inventories again on API 29. Avoid an open database transaction during media reads.
6. Atomically publish the verified delta, availability, retry set and watermarks. On cancellation before commit, partial enumeration, loss of access, interruption or write error, keep the prior catalog and checkpoints. A completed commit wins a late cancellation. Report the committed count and distinguish skipped items. Revalidate affected current and prepared sources. Never silently rescan on launch or provider notifications.

## Extensions without speculative modules

- **Android/Google TV** can later supply a separate D-pad and focus-driven presentation and composition root. Reuse `Catalog`, `Indexer`, `Playback`, local storage and the session service on that device. A TV UI should be able to browse an album and submit the same ordered context without importing mobile navigation or gestures. Revalidate TV file access and audio routes separately. The optional Cast sender is independent of a native TV client. Only castDebug and castRelease add the Google Cast SDK. The Cast renderer in :playback wraps the local engine, shares the coordinator and sends one track at a time to the Default Media Receiver. The phone retains the queue and listening history. Temporary LAN URLs expire on replacement or disconnect.
- **Artist Graph** can later query artist IDs and ordered credits through a local projection. For example, two artists credited on the same track yield an edge with that track as evidence. Aggregate unique tracks, filter by role and preserve unresolved credits. Verify removal and correction on rescan. Do not infer links from ambiguous names or remote data. Add a materialized index only if profiling warrants one.

No TV, graph, EQ or transport modules are proposed for the mobile MVP.

## Evidence required before release

| Layer | Planned checks |
| --- | --- |
| Core | Deterministic and generated command sequences with duplicate entries, conflicts and delayed callbacks. Check permutation, valid cursor, single logical transition, no double-count and all settings combinations. Enforce the dependency graph. |
| Data | Room migration and fault-injection tests with interrupted commits, cancel races, version resets, unrelated photo writes, unmounts, unchanged remounts, grants/revocations, moved/replaced tracks, malformed tags, name collisions, many-to-many credits, offline operation and backup exclusions. |
| Service | Real controller, notification, headset and lock-screen tests. Audit every player factory, platform diagnostics opt-out and merged manifest permissions. Test denial of private data and commands to both untrusted and trusted non-app clients. Include cold media-button restart, process death, background eligibility, simultaneous edits, large queues and the [audio gates](audio-validation.md). |
| Mobile | Run every [M01–M14 acceptance check](mvp-coverage.md), screenshots against v0.12, semantics and accessibility, gestures, contrast and rotation on device. Resolve design gaps with the owner. |
| First milestone | Fixed 8,000+ track fixture with a known manifest, repeated plays, Unicode, duplicates and large covers. Verify exact expected groups and counts, zero lost edits and correct playback. Profile initial, unchanged and 1% changed scans, cancellation, time to first page, search, frame times, memory and tap-to-sound on named hardware. Collect at least 30 repeated interactive samples, p50/p95 and slow traces. Set performance budgets with the owner. |

## Remaining verification

1. Validate the replaceable ExoPlayer engine inside `:playback` using the main application and module tests.
2. Measure formats, route changes, latency, power and chained fades. A failed required case blocks final engine acceptance.
3. Test duplicate queue occurrences, order changes, interruption recovery, qualified plays and backup exclusions.
4. Exercise MediaStore, selected folders, unavailable sources, cancellations and API 29 scan cost.
5. Resolve the [prototype and design differences](mvp-coverage.md) before implementing any missing presentation.

Implementation progress and observed evidence are tracked in the [execution record](../tasks/implementation.md).
