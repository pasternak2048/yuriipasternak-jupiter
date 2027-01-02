# Product baseline

The standard edition of Jupiter is an offline Android music player, mobile first, with a shared core for future Android/Google TV. Local files and embedded metadata are authoritative. No accounts, network services, analytics, telemetry, automatic cloud backup or online enrichment. The owner approved [the five-module architecture](architecture.md), Kotlin, Compose, Room, Hilt, Coroutines, Flow and minimum API 29.

## Mobile MVP — mandatory scope

Every user-facing feature, screen, interaction and state in the approved [Jupiter Prototype v0.0.1](design/Jupiter-prototype-v0.0.1.html) and [design contract](design/DESIGN.md) is mandatory for the first MVP. No silent omissions or deferrals. Demo-only controls are not production features; simulated functionality must become real. Implementation is authorized. Keep the approved design and raise missing treatments before introducing new ones.

- For You: continue listening, recently played, recently added, most played, local history and statistics. Overview and Rankings share a local calendar period. Show unique qualified tracks, streaks, period comparisons, hourly activity, personal records and time by genre. Track starts, actual listening time and qualified plays are distinct. Qualify once per play after 30 seconds or half the duration, whichever comes first.
- Search and library: grouped results for tracks, artists, albums, folders and genres. Retain up to ten submitted or opened searches locally. Focusing or clearing the search field opens an inline history view for replaying or removing a query and clearing history. Support manual user-triggered indexing of local files, permission handling, progress, cancellation, failure and success. Scan only the top-level Music directory and its descendants on each shared volume via MediaStore, plus explicitly selected folders. Incremental rescans must distinguish new, changed, deleted and temporarily unavailable files.
- Collection: persistent favorites and user playlists. Create, rename, duplicate and delete playlists with confirmation for deletion. Add multiple tracks, reorder by dragging, remove selected tracks and undo removal. Removing a playlist or entry leaves the source files intact.
- Playback: mini-player, full player, artwork, optional cover-colored particle spectrum with persistent visibility, seeking, transport, shuffle, repeat, persistent queue, play next, append, reorder and removal; background playback and system media controls. Save order, current occurrence, position, shuffle and repeat every five seconds during playback and at important events. Restore paused after app or phone restart.
- Gapless playback and adjustable 1–12 second crossfade are mandatory. Crossfade takes precedence. Implement and validate Media3/ExoPlayer in `:playback`, keeping the engine replaceable.
- Settings: system, dark and light themes, preset and custom accents, playback, visualization, manual scan, language and About. Support English, Ukrainian and the system language setting.
- All approved navigation, gestures, context menus, empty and error states. Official Lucide icons.

First technical milestone: index 8,000+ tracks, browse and play on mobile. This is an internal milestone, not the complete MVP.

## Owner-approved mobile refinements

Browse indexed folders one level at a time, showing child folders before direct tracks. Back returns to the parent. Selecting a song queues that folder’s direct files in filename order with the chosen song current. Show an accessible queue icon beside Back without a count. Queue rows use the folder list artwork, title and artist, with the current title highlighted.

Keep navigation state across tab changes. Support portrait and landscape, drag reordering in the queue, swipe gestures on the cover and mini-player, and a timestamp preview while seeking. See the [current visual contract](design/DESIGN.md).

Favorite folders are shortcuts at the top of Library → Folders. Folder playlists snapshot direct tracks by default, with optional recursive inclusion. Now playing offers track actions, artist and album navigation, repeat-one and a sleep timer with timed and end-of-track modes.

Save the current queue as a playlist in playback order, keeping the first occurrence of each track. Open the queue around the current track and keep its header free of duration estimates.

Local playback offers optional ReplayGain (Track or Album with Track fallback) and five-band EQ. Both default off and persist per edition. Untagged tracks receive no ReplayGain adjustment. Cast receiver audio is unchanged.

## Library tools in v0.3.0

- Statistics show listening time, starts, qualified plays and top tracks, artists and albums. Smart playlists contain the newest 50 tracks, most played, last started at least 30 days ago and never started.
- Sort tracks in either direction by title, artist, date added, duration, plays or year. Maintenance surfaces possible duplicate files and missing tags for read-only review.
- Both editions support explicit, unencrypted JSON export and replacement after preview. Include ordered playlists, favorites, favorite folders, listening history, language, sound, library ordering and display settings. Exclude audio, queue state, recent searches, folder grants and device-specific Bluetooth calibration.

## Home screen and audio details

Both editions provide resizable Compact, Wide and Large home widgets. Wide shows progress and, when space permits, favorites. Large adds elapsed and remaining time. Show artwork, title, artist and play/pause, with previous and next when space permits. Open Jupiter from the widget and allow explicit resume after process death. Refreshing a widget must never start playback.

Track info reads the local source format, bitrate, sample rate, bit depth and channels on demand. Omit unknown measurements. Never infer source depth from decoded PCM precision.

## Optional edition

Google Cast is approved only for the optional Jupiter Cast build. The standard build remains offline and telemetry-free. Cast uses Google Play services, Google SDK diagnostics and the local network to serve the current track to the selected receiver. Miracast is outside this feature.

Both editions use the Jupiter launcher name and have independent app storage. About identifies the edition and version. The launcher and About share the [Eclipse D](design/concepts/eclipse-moons-d.svg) with three bands and four moons. Missing covers use an album-specific music note. Gapless, crossfade and visualization apply to local playback only. Bluetooth visualization follows Android presentation timestamps with a 125 ms fallback for unavailable or implausible estimates. Settings offers a local per-output trim from −100 to +500 ms in 1 ms steps during Bluetooth playback. Calibration previews the current track without changing audio. Apply saves the correction, Cancel discards it and Reset restores automatic timing. Positive values delay visuals. If Android hides the device address, outputs with the same type and name share a trim.

## Local music tools in v0.5.0

- Follow [embedded or local lyrics](../tasks/synchronized-lyrics.md), seek by line and save per-track timing.
- [Import and export M3U/M3U8](../tasks/playlist-files.md) through Android’s file picker. Preview local matches before creating a playlist.
- [Edit embedded tags and artwork](../tasks/metadata-editor.md) with Android write consent and a private original for recovery.
- Respect [audio interruptions](../tasks/audio-focus.md) and require explicit playback after a headset disconnect.

## Jupiter Challenges

[Jupiter Challenges](challenges.md) is an optional offline way to explore the local library. Open the trophy on For You or Listening statistics to opt in. The [challenge catalog](challenge-catalog.md) lists 60 daily objectives, 60 weekly objectives and 60 permanent achievements. Personalized challenges draw from indexed music and listening history, including newly added artists and release years.

## Deferred and outstanding

A native Android/Google TV interface and Artist Graph remain deferred. Casting to a receiver does not provide a native TV app. [Audio compatibility](audio-validation.md) needs measured device results before final engine approval. See the [execution record](../tasks/implementation.md).
