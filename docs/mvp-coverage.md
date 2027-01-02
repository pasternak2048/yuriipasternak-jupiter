# Mobile MVP coverage

**Acceptance map · v0.6.0.** Each row is required unless explicitly identified as a prototype aid. See the [implementation record](../tasks/implementation.md) for executed checks. The [product baseline](product.md) and [design contract](design/DESIGN.md) apply alongside [v0.0.1 HTML](design/Jupiter-prototype-v0.0.1.html) and [tokens](design/tokens.json). Line numbers refer to the [recorded prototype](../tasks/architecture-discovery.md). See the [architecture](architecture.md) for ownership and [audio plan](audio-validation.md) for signal tests.

## Surfaces and behavior

| ID | Reference | Required behavior and acceptance check | Owner and data |
| --- | --- | --- | --- |
| M01 | HTML 29, 32–46 | Navigate For You, Search, Library and Collection, with active tab, headings, header Settings action and back paths. Open and return from groups, playlists, Settings, Scan, player and queue. Check scrolling, system back, rotation and uninterrupted playback. Player and queue hide the bottom bar and mini-player. | Mobile navigation state, service playback |
| M02 | 32, 34–35, product | Check For You with and without playback, Shuffle all, Jump back in, Recently added, On repeat and their expanded lists. Verify scrolling while the mini-player appears or disappears. Recently played orders distinct tracks by recency, Recently added by local addition, Most played by count. Seed repeats, seeks and ties and verify history and statistics after restart. | Catalog and listening history |
| M03 | 32–33, 43 | Tap the search field to open recent terms in the adaptive history view. Repeat a search and verify that typing dismisses history. Verify local persistence, deduplication, removal and clearing. Check plain-text track, artist, album, folder and genre results, section expansion and full queue selection from collapsed results, including case-insensitive substrings, empty input, no results, clear and row actions. Test Ukrainian and mixed scripts, cancelled stale queries and back. | Catalog search |
| M04 | 32–33, 36–37 | Scroll and switch Artists, Albums, Tracks, Genres and Folders pills. Check selected state, group icons, counts, disclosure, detail titles, back to selected pill, rows and playback. Keep the header pinned. Verify landscape selection and nested folders. Starting a file queues direct siblings in filename order. Tracks opens a flat list. Separate same-named folders on distinct volumes. | Catalog projections |
| M05 | 32, 38–39 | Check the two-column grid, cover icons, names and counts without play overlays. Favorites is always first, initially empty and non-deletable. Create a persistent user playlist via plus, cancel, trim names and prevent blank, duplicate or reserved names. | Collections |
| M06 | 32, 39 | Open Favorites and user playlists, check hero, count, order, back, empty guidance, track actions, play and shuffled play. Empty play does nothing. A populated list seeds the queue. Use a fixed shuffle permutation to verify that its random first pick plays directly without a transient play event for the original first item. Check rename, duplicate, bulk add, drag reorder, multi-select removal, undo and delete confirmation. Restart and verify membership. | Collections and playback |
| M07 | 32, 35–37, 39–40, 43, DESIGN | Pick a row, open its context menu, toggle favorite, choose a playlist, reject duplicate membership, play next, append and open **Track info**. Verify favorite changes from the full player propagate everywhere. Info is required by DESIGN despite its absence from the HTML prompt. | Catalog metadata, collections and queue |
| M08 | 29, 32, 46 | Mini-player above navigation shows art, title, artist and play/pause. Its button must not navigate. Tap or swipe up to expand. Swipe down on full artwork or use back to return. Check gesture competition with scrolling and seeking. Hide mini on empty library and denied access per reference. | Mobile observes one playback snapshot |
| M09 | 32, 40, 46 | Full player shows square cover, title, artist, filled heart for favorites, optional particle spectrum with bass-driven line brightness and eight frequency bands, elapsed and duration, seek bar, previous, play/pause, next, shuffle, repeat and queue icon. Check real progress, scrub, pause, resume and system-initiated changes. | Playback and artwork, UI animation follows actual playing state |
| M10 | 32, 40–41, product | Back from queue to player, play a selected occurrence, shuffle queue, clear, show empty guidance, drag, remove and persist order. Center the active row when possible. Test play-next vs append, duplicates, active/next removal, restart, shuffle and repeat during overlap. | Service queue by entry ID, persisted snapshot |
| M11 | 32, 42, product | Independently toggle gapless and crossfade. Verify all four combinations on real audio. Crossfade duration is integer 1–12 s with live readout, endpoints, hidden duration controls when off and restored value. Reference starts with both enabled and 5 s. Omit the silent demo preview per owner decision. | Preferences and service transition policy |
| M12 | 2–28, 42, tokens | Check dark/light switching, all preset swatches and custom color, persisted selection, default accent `#ffffff` and light-theme accent contrast. Compare 390 × 850 reference and actual devices, 6 dp cards/mini/large art, 4 dp thumbnails, pills, circular controls and component overrides. Verify all 22 named official Lucide 0.456.0 geometries, nominal 24 dp / 2 dp stroke. | Mobile rendering and preferences |
| M13 | 32–33, 42, 44 | Show Add folder, selected folders and the Android folder picker on Scan. Enter manual scan from Settings or Home/Search/Library empty/access prompts. Test empty, denied, grant, revoke, explicit start, real progress and percentage, cancel, failure/retry, success with real count and return to Library. Check shared state when navigating away and back, no automatic start and no partial catalog on interruption. | Mobile permission host, indexer and catalog |
| M14 | product, DESIGN | With screen locked or Activity gone, verify notification, lock screen and headset transport, metadata, focus loss/return, disconnection, background handoff, recovery from process death and queue restoration. Check no network dependence. | Session service, playback and local store |

## Library features in v0.3.0

- Check starts, listening time and qualified plays separately. Open tracks, artists and albums from rankings and verify all four smart playlists against local history.
- Test both directions for date, duration, plays and year. Missing years stay last. Check one rescan after upgrade, missing title fallback, duplicate aliases and unavailable sources.
- Round-trip a backup with new local IDs, missing tracks and an empty playlist. Cancel before confirming, reject invalid or stale previews, and verify paused playback cannot reinsert old history.

## Widgets and audio quality in v0.3.1

- Verify all three home widget sizes, progress, favorite state, resizing, synchronized controls, explicit cold-start resume and idle behavior in both editions.
- Check Track info with a known audio source, missing fields and long metadata. Preserve readable spacing and reachable actions in both orientations.

## Additional acceptance checks

- **Gravity Playground** — Verify single-tap replay, five rapid taps, the ring-free planet, four draggable moons, curved throws, no orbit lines or trails, escape recovery, facts, haptics, bass glow, shooting stars, idle fade, tap to reveal, tilt, reset and dismissal in both orientations. Confirm the sensor and animation stop when backgrounded.

- **Player and folder tools** — Check off → all → one → off, manual skips, repeat restoration and end-of-track timer priority. Verify countdown cancellation and timed pause. Open artist and album from Now playing. Check folder pinning, nested paths, duplicate names, and playlist contents with subfolders included and excluded.

- **Local music tools** — Check timed and plain lyrics, persisted LRC selection, line seeking, M3U/M3U8 round trips and interrupted tag recovery using disposable files. Verify manual resume after Bluetooth reconnection.
- **Appearance and About** — Preserve existing custom accents across upgrades. Check the white default, active icons and switches on both themes. Verify music-note artwork for missing covers, system media controls and album consistency. Switch languages, copy version and edition details, and replay the planet animation by tapping once.
- **Edition isolation** — Check the offline APK for absence of network permission and Cast dependencies. Install both editions side by side and verify independent settings. For Cast, test discovery, disclosure, connection controls, stall recovery, remote seeking and paused local return on disconnect.
- **Audio** — Follow the [device matrix](audio-validation.md) for exact PCM, lossy frame counts, repeat, crossfade timing, listening checks and endurance. Distinguish measured results from outstanding acceptance checks.

## Owner decisions and remaining design details

- **Track info and prompts.** The owner approved themed dialogs for local track details, the context menu, playlist naming and playlist selection. Track info remains required even though the HTML menu omits it.
- **Scan and preview.** The owner approved Add folder and selected folders on Scan with Android’s system picker. Remove the silent demo preview from Settings. Real configurable crossfade remains mandatory.
- **Playback and access failures.** The owner approved the existing error and permission styles with retry or skip for an unreadable item and a link to system Settings after permanent denial. A failed item retains its queue occurrence.
- **Empty cases.** Check the existing empty presentations for new history, no search matches and the empty queue. During rescans the prior committed catalog remains available until successful publication.
- **Navigation and statistics.** Confirm return target from nested screens, including Settings opened from the player, and whether the local history/statistics projections and All lists exhaust the required presentation. No separate statistics screen appears in the reference.

Exclude the explicit state-injection toolbar, fixture covers and tracks, demo notice, artificial timers and fake permission grants. Preserve the real interactions they exercise. Escalate unresolved presentation and copy before UI work. No additional screens are approved here.

Optional [Jupiter Challenges](challenges.md) checks cover both entry points, opt-in, rotating goals, lifetime progress, history and disabling. See the [test record](../tasks/challenges.md).
