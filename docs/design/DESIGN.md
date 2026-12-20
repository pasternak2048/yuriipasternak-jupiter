# Jupiter Prototype v0.0.1

Approved iteration: v0.12. HTML reference: [Jupiter Prototype v0.0.1](Jupiter-prototype-v0.0.1.html).

## Visual contract
Neutral dark and light themes; customizable accent. Cards, mini-player and large artwork: 6 dp radius; small artwork: 4 dp. Preserve circular controls and pills. Official Lucide icons, nominal 24 dp, 2 dp stroke. All 22 named prototype SVG icons use official Lucide 0.456.0 geometry, sourced from https://github.com/lucide-icons/lucide/tree/0.456.0/icons. Adapt to Android viewport without changing relative layout.

## Screens and interactions
Bottom navigation: Для тебе, Пошук, Бібліотека, Колекція. Home: continue listening, recently played, recently added, most played; local history only. Track cards include artwork and play action. Library pills: artists, albums, tracks, genres, folders. Collection: two-column playlist grid, non-deletable Favorites first, no play overlays. Mini-player above navigation; tap opens full player, swipe down collapses. Playback continues across navigation. Track context menu: favorites, playlist, queue, info. Queue reorder and removal. Full player: square album art, accent waveform animates while playing and freezes on pause, seek and transport controls. Settings: theme, accent, crossfade, manual scan. Cover empty library, denied permission, scan progress/cancel/error/success, empty queue and playlists.

## Agent contract
Europa implements approved UI; Callisto reviews fidelity; Ganymede tests interactions and states. Escalate missing or conflicting design decisions. Prototype is not production architecture; audio and scan are simulated. Gapless and crossfade required for MVP; EQ deferred. Browser verification outstanding. No application implementation authorized here.
