# Jupiter mobile design

Original approved iteration: v0.12. HTML reference: [Jupiter Prototype v0.0.1](Jupiter-prototype-v0.0.1.html).

## Visual contract
Neutral dark and light themes; customizable accent. Cards, mini-player and large artwork: 6 dp radius; small artwork: 4 dp. Preserve circular controls and pills. Official Lucide icons, nominal 24 dp, 2 dp stroke. All 22 named prototype SVG icons use official Lucide 0.456.0 geometry, sourced from https://github.com/lucide-icons/lucide/tree/0.456.0/icons. Adapt to Android viewport without changing relative layout.

## Shipped refinements through v0.2.14

These owner-approved changes take precedence over the original HTML for the affected controls. See the [Pixel examples](../../README.md#screenshots) and [acceptance map](../mvp-coverage.md).

- **Identity** — White (`#FFFFFF`) is the default accent. Preserve saved colors, including the original green. Keep Rose Quartz and Solar Amber as presets. Use contrasting foregrounds and outlines when a fill approaches its background.
- **Orbit** — Keep the launcher and About planet monochrome regardless of accent. Retain the Android themed icon. Use neutral, album-specific fallback artwork in lists, the player and notifications. Embedded covers take priority.
- **Navigation** — Keep the Library header pinned in both orientations. Preserve tab and scroll state. Distinguish the selected artist, genre or folder in landscape. Keep the mini-player consistent across tabs.
- **Player** — Animate the optional particle spectrum from decoded audio and cover colors. Collapse its space when disabled. Keep artwork stable across title wrapping. Show the seek timestamp while dragging. Open the queue around the current song, using artwork rows, drag handles and a visible active state even with white selected.
- **Dialogs** — Use consistent themed track actions, playlist picker, information, naming and deletion confirmation dialogs. Cast device selection and connection controls belong only to the Cast edition.
- **Settings** — Show current values in the overview, with separate Playback and Appearance screens and a direct visualization switch. About shows edition, version, author, licenses and project link. A single tap on the planet restarts the entrance animation, including while it is running. Keep the replay action accessible in both languages.

## Player and folder additions in v0.2.15

Use the existing track dialog from Now playing. Include artist and album navigation and a sleep timer with presets, custom minutes, end-of-track and cancellation. Tapping the artist opens its Library group. Mark repeat-one with a centered 1. Folder menus toggle a favorite shortcut or open playlist creation with a subfolder switch and resulting track count.

## Search

Show up to ten recent queries above the track list when the field is empty. Save a term only on submission or opening a result. Group matches by tracks, artists, albums, folders and genres. Use normal row typography without match highlighting. Keep the full track order when playing from a preview. Back from a group returns to results.

## Original prototype interactions
Bottom navigation: Для тебе, Пошук, Бібліотека, Колекція. Home: continue listening, recently played, recently added, most played; local history only. Track cards include artwork and play action. Library pills: artists, albums, tracks, genres, folders. Collection: two-column playlist grid, non-deletable Favorites first, no play overlays. Mini-player above navigation; tap opens full player, swipe down collapses. Playback continues across navigation. Track context menu: favorites, playlist, queue, info. Queue reorder and removal. Full player: square album art, waveform (superseded by the particle spectrum above), seek and transport controls. Settings: theme, accent, crossfade, manual scan. Cover empty library, denied permission, scan progress/cancel/error/success, empty queue and playlists.

## Agent contract
Europa implements approved UI; Callisto reviews fidelity; Ganymede tests interactions and states. Escalate missing or conflicting design decisions. Prototype is not production architecture; audio and scan are simulated. Gapless and crossfade required for MVP; EQ deferred. Browser verification outstanding. No application implementation authorized here.
