# Product baseline

Jupiter is an offline local music player, mobile Android first. Future Android/Google TV UI must share the core. Local phone files and embedded metadata are authoritative. No accounts, telemetry, backend or online metadata enrichment. Kotlin, Compose, Media3, Room, MediaStore and Hilt are proposed, not approved architecture. Jupiter is a working name, not legally cleared.

## Mobile MVP — mandatory scope

Every user-facing feature, screen, interaction and state in the approved [Jupiter Prototype v0.0.1](design/Jupiter-prototype-v0.0.1.html) and [design contract](design/DESIGN.md) is mandatory for the first MVP. No silent omissions or deferrals. Demo-only controls are not production features; simulated functionality must become real.

- For You: continue listening, recently played, recently added, most played, local history and statistics.
- Search and library: artists, albums, tracks, genres, folders; manual user-triggered indexing of local files, permission handling, progress, cancellation, failure and success.
- Collection: persistent favorites and user playlists, playlist details and track actions.
- Playback: mini-player, full player, artwork, animated waveform, seeking, transport, shuffle, repeat, persistent queue, play next, append, reorder and removal; background playback and system media controls.
- Gapless playback and configurable crossfade are mandatory; validate audio engine feasibility before implementation.
- Settings: dark and light themes, customizable accent, crossfade and manual scan.
- All approved navigation, gestures, context menus, empty and error states. Official Lucide icons.

First technical milestone: index 8,000+ tracks, browse and play on mobile. This is an internal milestone, not the complete MVP.

## Deferred

Android/Google TV UI, Artist Graph, equalizer. Preserve architectural extensibility for TV and Artist Graph. Chromecast and local network phone-to-TV playback remain unapproved proposals outside the mandatory mobile MVP.

Architecture and implementation require separate approval. Exact audio format compatibility and engine behavior require validation.
