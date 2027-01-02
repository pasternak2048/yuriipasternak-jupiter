# Lyrics, metadata and playlist UI

Lyrics use the navigation frame inset and player title scale. Short opening cues start near the header. Later cues follow the playhead with previous lines visible. Timing keeps 50 ms increments without dense slider ticks.

Tag editing and playlist import share a keyboard-aware dialog. The wide tag form pairs related fields. Wide Collection places search and sorting next to personal playlists, leaving import and creation beside the section title. Import suggests a unique name and explains matching. Export describes both file types.

Pixel 9a offline debug installed. Visually checked Ukrainian dark theme in portrait and landscape, including the numeric keyboard with Save and Cancel. Both orientations passed lyrics, tag editing, file round trip, search and add, and bulk playlist management. Cast debug Kotlin compiled.

## v0.5.1 consistency pass

Aligned section headings, list text, settings cards, popup actions, lyrics width and widget typography. Keep player edge fades, lightweight scrolling in lists and single-line truncation in launcher widgets.

Both debug editions built. Mobile unit task passed and mobile lint reported nine warnings, zero errors. Ran MobileFlowTest in portrait and landscape on Pixel 9a. Corrected the localized fixture’s activity result owner and allowed the keyboard to settle before checking Appearance reset. Both targeted reruns passed in both orientations. About, widget playback controls and minimum-height Large widget at 150% text passed in both orientations after enabling the playing state in the sizing fixture. Installed and launched Offline debug.

## UI package organization

Moved controls, tokens, music components, navigation and features into packages within `:ui-mobile`. Retained the shared MobileModel and existing animation durations. See [mobile UI packages](../docs/architecture.md#mobile-ui-packages). Added three debug previews and two component tests.

Pixel 9a passed 54 checks in portrait and 54 in landscape using isolated data. Both debug editions built, Offline release Kotlin compiled, 35 UI unit tests passed and mobile lint was clean. Installed and launched Offline debug. No publication.

## Phase 6 · Feature state

Seven activity-scoped ViewModels now share one catalog projection, artwork cache and playback client. See [package ownership](../docs/architecture.md#mobile-ui-packages). Search saves its query and rebuilds results. Pending scan undo survives rotation. Keep the shared settings writer lock for restores.

Pixel 9a ran 58 checks per orientation. The only failure was a stale Settings selector. After correcting it, eight targeted checks passed per orientation, including activity recreation, a simulated fresh search handle and navigation restoration. Isolated silent playback passed save, force-stop and paused restore with queue, position, shuffle and repeat. The background test budget now covers two five-second checkpoints. Production polling is unchanged.

Debug frame metrics on Pixel 9a recorded 11.18 ms p95 for 8,000-track scrolling (2 missed deadlines in 1,153 frames) and 13.41 ms for the active player (4 in 621). These are smoke measurements without a paired baseline. Both debug editions built, UI unit tests passed and UI lint was clean. Installed and launched Offline debug locally.

The final Queue header change removes the remaining-time calculation and subtitle in both languages. The player sleep timer remains visible.
