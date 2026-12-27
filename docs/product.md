# Product baseline

Jupiter is an offline local Android music player, mobile first, with a shared core for future Android/Google TV. Local files and embedded metadata are authoritative. No accounts, network services, analytics, telemetry, automatic cloud backup or online enrichment. The owner approved [the five-module architecture](architecture.md), Kotlin, Compose, Room, Hilt, Coroutines, Flow and minimum API 29. Jupiter remains a working name.

## Mobile MVP — mandatory scope

Every user-facing feature, screen, interaction and state in the approved [Jupiter Prototype v0.0.1](design/Jupiter-prototype-v0.0.1.html) and [design contract](design/DESIGN.md) is mandatory for the first MVP. No silent omissions or deferrals. Demo-only controls are not production features; simulated functionality must become real. Implementation is authorized. Keep the approved design and raise missing treatments before introducing new ones.

- For You: continue listening, recently played, recently added, most played, local history and statistics. Track starts, actual listening time and qualified plays are distinct. Qualify once per play after 30 seconds or half the duration, whichever comes first.
- Search and library: artists, albums, tracks, genres, folders; manual user-triggered indexing of local files, permission handling, progress, cancellation, failure and success. Scan only the top-level Music directory and its descendants on each shared volume via MediaStore, plus explicitly selected folders. Incremental rescans must distinguish new, changed, deleted and temporarily unavailable files.
- Collection: persistent favorites and user playlists, playlist details and track actions.
- Playback: mini-player, full player, artwork, optional cover-colored particle spectrum with persistent visibility, seeking, transport, shuffle, repeat, persistent queue, play next, append, reorder and removal; background playback and system media controls. Save order, current occurrence, position, shuffle and repeat every five seconds during playback and at important events. Restore paused after app or phone restart.
- Gapless playback and adjustable 1–12 second crossfade are mandatory. Crossfade takes precedence. Implement and validate Media3/ExoPlayer in `:playback`, keeping the engine replaceable.
- Settings: dark and light themes, customizable accent, crossfade and manual scan.
- All approved navigation, gestures, context menus, empty and error states. Official Lucide icons.

First technical milestone: index 8,000+ tracks, browse and play on mobile. This is an internal milestone, not the complete MVP.

## Owner-approved mobile refinements

Browse indexed folders one level at a time, showing child folders before direct tracks. Back returns to the parent. Selecting a song queues that folder’s direct files in filename order with the chosen song current. Show an accessible queue icon beside Back without a count. Queue rows use the folder list artwork, title and artist, with the current title highlighted.

## Deferred

Android/Google TV UI, Artist Graph, equalizer. Preserve architectural extensibility for TV and Artist Graph. Google Cast is approved only for the optional Jupiter Cast build. The standard build remains offline and telemetry-free. Cast uses Google Play services, Google SDK diagnostics and the local network to serve the current track to the selected receiver. Miracast is outside this feature.

Implementation is underway. [Audio compatibility](audio-validation.md) needs measured device results before final engine approval. See the [execution record](../tasks/implementation.md).
