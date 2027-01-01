# Implementation

## v0.4.1 — Smoother Playback and Background Efficiency

- Suspend paused polling, reduce background updates, keep five-second checkpoints and let Media3 extrapolate progress between events. Isolate seek updates, skip settled spectrum work and reuse widget layouts.
- Pixel 9a isolated debug tests passed for audio and session behavior (including 60 gapless joins), player controls, hosted widgets and 8,001-track restore. API 29–30 widget partial updates still need device coverage.
- Synthetic scrolling p95 went from 12.58 to 11.28 ms in portrait. Silent player CPU stayed near 30.5% of one core with spectrum and 17.3% without. Seek slider work remains visible in traces.
- Screen off produced zero UI frames in 61 s of playback. CPU averaged 10.8% of one core across transitions, 7.9% steady versus 7.4% previously. Charge counter stayed at 2,930,000 µAh. No demonstrated battery improvement. Repeat with longer matched runs and active audio before estimating savings.
- Follow-up on Pixel 9a. Material SliderState handles seek progress and the track reads progress during drawing. Packed stereo FFT reduced median thread CPU per 48 kHz analysis window from 163 to 102 µs (seven alternating batches of 100 after warm-up against v0.4.0). Short silent debug runs measured 29.4% of one core with visualization and 16.2% without. Janky frames remained (22/39 and 14/37). Portrait and landscape seek checks, stereo PCM integrity and 8,001-track restore passed. No battery-life estimate.
- Frame pacing follow-up. Separate render layers for spectrum, slider and elapsed text keep redraws local. The elapsed label now updates independently of the slider composition. Pixel 9a isolated release with a silent synthetic track and 8,001-item queue missed 3/50, 2/50 and 0/49 frames over three 12-second samples, p95 16/15/15 ms. Debug still missed 22/41 in one 10-second sample. All six portrait/landscape player checks passed.
- Unplugged isolated release, screen off for 601 s. Media session playing at start, midpoint and end. UI frames remained at 304 throughout. Device charge counter moved from 2,842,500 to 2,837,500 µAh and stayed at 56%. This coarse whole-device reading includes background services and wireless debugging. No app-specific savings inferred.
- Moving spectrum on Pixel 9a. Cache strand geometry, reuse the glow shader, draw passive seek progress and update tabular elapsed text without remeasuring the player every second. Opt-in LibraryPerformanceTest#activePlayer drives synthetic bands at 32 ms and a 250 ms playhead. Two isolated release UI runs per version (order reversed on repeat) missed 9+11 of 1,242 frames before and 4+7 of 1,243 after. Short samples still show occasional misses. UI unit tests and four player tests per orientation passed including passive semantics, tap, drag and accessibility seek. No audio path changes.
- Locked playback follow-up. Local playback waits for the five-second checkpoint when the display is off and UI is detached. UI binding and screen wake interrupt that wait. Timed fades retain 250 ms checks in the final ten seconds. Distant crossfades refresh the route less often, keeping the final approach and 8 ms gain cadence. Skip redundant outgoing play commands. Room updates mutable columns only on recurring checkpoints, retaining sequence, history and queue checks in the same transaction.
- Pixel 9a isolated debug, synthetic 8,001-track library. 49 playback unit tests, 10 Room, 14 engine/session and two scan/restore stages passed. Locked 120 s windows including transitions went from 1,392 to 784 KiB process writes and 11.6% to 11.5% of one CPU core. Zero new UI frames. Short steady samples (~13 s) varied from 8.4% to 4.8% locked and 6.9% to 10.7% with Home visible. Screen-on result needs repeated matched runs. No battery-life claim.
- Screen-on background follow-up. Request one-second local updates only for a progress-capable widget on an interactive display. Otherwise use the five-second checkpoint with immediate engine events and UI wake. No changes to audio, timers or Cast cadence. Pixel 9a isolated debug, synthetic 8,001-track queue, launcher visible, 30 s warm-up. Matched before/after and after/before runs (150 and 147 s per build, six crossfades each) averaged 11.63% vs 11.25% of one core. Four matched windows entirely outside overlaps (about 57 s per build) averaged 5.23% vs 4.80%. Zero new UI frames. The earlier 13 s spike did not reproduce reliably. Playback/app unit tests, Cast debug assembly and both orientations of hosted widget controls passed. No battery-life inference.
- One-hour Pixel 9a Bluetooth run. Isolated offline release build signed locally for testing, real Music library (7,202 indexed, one skipped), KOSS Porta Pro Wireless, screen off and unplugged. All 13 samples over 3,599.5 s showed PLAYING, A2DP, screen asleep and unchanged UI frame count (5,230). Device charge counter fell from 2,327.5 to 2,235 mAh (45% to 43%), temperature 24.9 to 22.4 °C. UID CPU delta ~1,067 s (~30% of one core) warrants profiling. No idle control or app-only energy attribution. Playback paused, wake lock released and isolated package removed.
- KOSS CPU correction. The earlier one-hour figure was BatteryStats UID attribution, not measured process CPU. Android can redistribute CPU time to partial wake lock holders. In a 106 s locked release replay on Pixel 9a the process used 14.2 CPU seconds (~13.4% of one core) while charged BatteryStats assigned ~57 s to the UID. No new UI frames. Earlier default steady sample ~12.3%. No demonstrated steady CPU or battery reduction. Reverted sparse anchor sampling and synchronous decoder experiments. Kept bulk PCM16 copies for visualization (median 2.9 vs 253 µs per 4,608-byte direct write in a debug microbenchmark). All 50 playback unit tests and 19 device tests plus the temporary benchmark passed.
- Background follow-up. Delay the second crossfade decoder until 15 s before the earliest possible overlap. Background sleep timers use normal checkpoint/widget cadence until the final 10 s fade. Final fade gain cadence and audio processing unchanged. 51 playback JVM tests and 20 Pixel tests passed, including timed preloading, overlap, gapless PCM and format checks.
- Matched locked release runs on Pixel 9a, same real Music queue and KOSS A2DP. Direct process CPU 40.23 s / 301.54 s before and 39.63 s / 300.35 s after (13.34% vs 13.19% of one core). MediaCodec_loop thread count at steady samples 4 vs 3. UI frames unchanged in both. Battery temperature 25.2 to 24.7 °C vs 24.5 to 24.5 °C. Charge counter deltas 5 vs 0 mAh are too coarse to establish savings. Initial scan only in baseline process. No claim of lower battery drain or temperature.
- Optimized offline release, Pixel 9a + KOSS, same 7,202-track real library. Over 3,600.07 s all 13 checkpoints showed A2DP playback, screen asleep and 5,070 total UI frames throughout. Process CPU delta 421.14 s (11.7% of one core). Battery 36% to 34%, 26.1 to 23.9 °C. The 60-minute charge sample was stale (1,807.5 mAh unchanged since minute 35). Shortly after pause both BatteryService and battery sysfs reported 1,767.5 mAh vs 1,862.5 initially, about 95 mAh whole-device use including the brief post-test interval. Previous 92.5 mAh and 45% to 43%. No demonstrated battery or thermal improvement, no direct CPU baseline for the prior hour. Paused and removed the isolated package.

## v0.4.0 — Listening Trends and Adaptive Widgets

Refreshed English Pixel 9a screenshots in both orientations with isolated test data, including the new Rankings tab and Large widget. Both About captures use the 0.4.0 build.

Search history replaces results on focus or clear. Shared 52 dp rows use one column in portrait and two in wide landscape. Search and full-library lists retain separate scroll states. Five Pixel search checks passed in each orientation, including column placement and Back.

Applied the shared content spacing scale across mobile screens. Pixel 9a runs covered 13 layout checks followed by seven focused checks per orientation, including repeat checks after player and settings adjustments.

Aligned playlist Add and Select with the Library action icons. Reused track typography, overflow scrolling and row insets in browsing, search, queue, maintenance and Track info. The playlist flow checks selection, cancellation and adding tracks through accessible icon labels.

Statistics separates Overview and Rankings with a shared period and independent scroll positions. Overview switches between activity and hourly data in one chart. Rankings groups tracks, artists, albums and genre shares without numbered rows.

Replaced visible starts with distinct qualified tracks. Added a local listening clock, longest listening day, most-played track and listening-time shares for the five leading genres plus other and unknown. Time is attributed to the session start hour. UI unit tests and three Pixel flows per orientation passed. Wide and Large now separate progress from metadata. Launcher checks used Compact and resized Wide instances.

Added local calendar filters, activity charts, streaks, period comparisons and genre rankings. Compact keeps essential controls. Wide adds progress and a favorite action when space allows. Large adds elapsed and remaining time. Pixel 9a checks covered hourly Room aggregation, three statistics and navigation flows per orientation and all three sizes in an isolated widget host.

## v0.3.1 — Home Screen Widgets and Audio Quality

Normalized popup spacing and added a regression check for Track info alignment. Nine isolated UI tests passed in each orientation. Captured the widget views in a Pixel test host with sample metadata, Track info with a fixture WAV and both About layouts from the isolated Offline build.

Track info inspects the local audio stream on demand. Show only reported values and avoid presenting decoded PCM precision as source bit depth. Compact and wide Android widgets use local artwork and the existing playback service. Resizing changes the controls at 280 dp. Refresh on track and transport changes without scheduled polling.

Pixel 9a isolated portrait and landscape checks passed with silent WAV fixtures. Verified PCM, 8 kHz and mono in Track info, inflated both sizes in a test AppWidgetHostView and exercised pause, resume, next and previous. On Pixel Launcher, both Offline widgets switched layouts when resized across the threshold and returned to their original sizes. Each resumed the saved track after process death and paused again. Both widgets reflected the same live playback state.

## v0.3.0 — Smart Playlists, Listening Statistics and Library Backup

Refreshed 27 English Pixel 9a screenshots with isolated sample data in both orientations. Offline and Cast debug builds, local JVM tests and Android lint passed. The release workflow handles signing.

### Playlist and popup consistency

Shortened the smart card label, kept rows aligned and added overflow-only playlist marquees. Shared dialog and menu styling now covers Cast, playlist, queue and folder actions. Pixel checks caught landscape reachability issues. Creation now stays in the header and personal playlists appear earlier in the landscape list. Five affected checks passed again in each orientation. Cast compiled without a live receiver check.

### Library and statistics UI review

Updated statistics, smart playlist artwork and empty states, sorting criteria and direction, maintenance filters and landscape layout, and backup feedback with a device-local export date. Reused shared pills, typography, popup controls and small card shapes. Both debug builds and UI JVM tests passed. Seven isolated Pixel 9a UI flows passed in each orientation, including ranking shortcuts, playlist playback, sorting, multi-select, collection search, maintenance and backup confirmation.

### Manual backup and restore

Settings uses Android document pickers for unencrypted Jupiter JSON v1 files. The file includes ordered playlists, favorites and favorite folders, playback and display preferences, language, sorting, sound settings and listening history. Music, queue, permissions, Bluetooth calibration and recent searches stay local. Limits are 48 MiB, 200,000 events and 10,000 playlists.

Scan before restoring. Review matches and skipped references before replacement. Matching uses sampled identities and path disambiguation, never local IDs alone. With playback paused, serialize Room replacement with checkpoints and refresh the retained listening event. Apply non-Room settings separately and report partial failures.

Pixel 9a passed portrait and landscape UI fixture tests with cache files, Room remapping and invalid/stale input checks, and an isolated restore through the paused service. UI and playback coordinator JVM tests passed. Both editions installed. External document-provider behavior was not tested.

### Library maintenance

Settings offers read-only review of possible duplicates and missing metadata. Matching sampled file identities suggest copies but do not prove equality. Room v6 records title fallback during scanning. Older rows need one rescan. Pixel 9a passed portrait and landscape fixture tests, duplicate grouping and migration checks. UI JVM and scan plan tests passed. Both editions installed.

### Library sorting

Tracks support both directions for date added, duration, qualified plays and year. Room v5 preserves IDs and fills year metadata on the next scan. Missing years sort last. Pixel 9a passed all eight sort choices in both orientations with sample tracks and the Room migration test. UI JVM and scan plan tests passed. Both debug editions installed.

### Listening statistics and smart playlists

For You shows local all-time listening totals and rankings by qualified plays. Collection derives read-only lists from available tracks and existing history. Recently added includes the latest 50. Forgotten uses the last start at least 30 days ago. Never played excludes even brief starts.

Offline and Cast debug builds and UI module JVM tests passed. Pixel 9a portrait and landscape instrumentation passed with sample history and simulated playback, covering rankings, all four lists and queue selection. Both editions updated in place.

## v0.2.19 — ReplayGain, Equalizer and a Refreshed Interface

Search history now opens from the field in a separate dropdown. Overflowing artist names scroll more slowly than titles. Pixel 9a English captures use the production UI with isolated sample data and the installed Offline test build for About. Both orientations passed capture runs. Local debug builds, JVM debug tests and lint for Offline and Cast passed. The release workflow runs the Cast JVM suite on Linux.

### Interface consistency

Shared adaptive action sheets and dialogs keep button rows outside the scrolling body. Navigation uses accent-aware selection. Fast scroll now overlays the list while preserving the accessibility progress action. Playback titles fade at their edges on overflow and the timer opens directly from the player. A single feedback host per destination handles localized messages and Undo. Pixel 9a tests covered both orientations and a 1.5× font-scale rename dialog. The initial 40-test runs found a fixed-toolbar selector error and a missed queue Undo. After corrections, eight affected flows passed per orientation. UI unit tests, preset contrast checks and lint passed.

### Mobile interface refresh

Collection supports playlist filtering, sorting, covers and adding tracks in place. Library uses natural names and inline filters. Home varies its preview without changing playback order. Player actions link directly to Sound. Saving a queue preserves first occurrences in playback order because playlists store unique tracks. Queue duration estimates one pass without accounting for repeats or overlap.

Pixel 9a synthetic tests covered portrait and landscape. The initial 38-test run passed in portrait. The landscape narrow-screen case needed scrolling the category into view before tapping. Playlist search now hides unmatched Favorites and dismisses the IME on submit. Both fixes passed with playlist edits in a focused four-test rerun per orientation. Debug LibraryPerformanceTest with 8,000 synthetic rows reported 3/1,150 missed deadlines in portrait (p95 12.61 ms), 1/1,151 in landscape (p95 10.75 ms). No frame metrics were dropped. This measures list scrolling, not real library decoding.

### Settings refresh

The grouped overview keeps visualization in Audio in both orientations. Switching crossfade never overwrites the saved gapless preference. Folder removal retains its grant during a six-second accessibility-adjusted Undo window. Starting a scan commits pending removal before indexing. Pixel 9a passed eight isolated Settings tests per orientation, covering navigation, EQ, crossfade priority, theme reset, visualization, Bluetooth sync, scanning and folder Undo.

### Local sound controls

Each deck processes decoded 16-bit or float PCM after Opus trimming. Other encodings pass through. ReplayGain reads ID3, Vorbis and MP4 freeform metadata exposed by Media3. Peak protection uses tagged peaks and linked-channel limiting. Flat EQ with no gain bypasses processing.

Pixel 9a passed Sound and visualization settings tests in portrait and landscape. Muted synthetic playback verified tagged FLAC attenuation and EQ boost, exact WAV joins and crossfade. Listening quality was not assessed.

## v0.2.18 — Bluetooth Playback Stability and Visualizer Sync

### Bluetooth handoff stability

On Pixel 9a with KOSS Porta Pro Wireless a warm 44.1 kHz route allocated 68,952 frames. Two muted stereo joins reproduced two underruns with matching PCM. A short repeat could also fill the output before the next entry was appended. Request a 200 ms effective queue on oversized tracks, limit renderer sleeps on large sinks and bound implausible Bluetooth position lag using the mixer head, including final-buffer drain. The visualization slider never controls this playback correction. All five muted Pixel/KOSS tests passed, including 60 consecutive joins and two warm stereo joins with zero underruns, short repeat, crossfade and spectrum. Audible verification remains open.

### Bluetooth visualization sync

The visualizer samples PCM history using a smoothed presentation delay and per-device correction. The audio writer, playback clock and transition schedule are independent of this adjustment. Pixel 9a with KOSS reported a roughly 1.69 s head lead inconsistent with listening feedback. Reject measurements outside −100…500 ms and use a 125 ms fallback. Size PCM history for the actual output buffer plus correction and analysis time. Calibration previews the current track through the player renderer. Both Pixel orientations passed the 1 ms adjustment, cancel, apply and reset test. A muted KOSS test verified a 137 ms preview and device-specific persistence without changing PCM. Listening validation remains manual.

## v0.2.17 — Jupiter and the Four Moons

The launcher, themed icon, About and Orbit fallback covers share the monochrome Crescent arrangement. The README icon was exported from the Pixel 9a launcher test. The public gallery excludes the playground.

### Gravity Playground

Five rapid taps on the About planet open a starfield with four draggable moons and tilt controls. Double-tap resets the orbits. A fixed 120 Hz symplectic integrator models softened planetary and mutual gravity with tilt, velocity-based throws and assisted recovery near the planet and beyond the scene. Moons move without orbit lines or trails. The ring-free planet responds to local bass with visualization enabled. Shooting stars, moon facts, grab and release haptics and idle fade complete the scene. UI module unit tests passed, including glow decay and meteor timing. Both About and playground tests passed in portrait and landscape on Pixel 9a, including drag, reset, idle hide, tap to reveal and Io and Jupiter details. The Hidden Sky reveals the 14-star Taurus figure and separate magnified Pleiades after 30 idle seconds using a fixed projection of catalog coordinates. Pixel tests passed in both orientations for the reveal, three sky facts, long-press dedication and return to Jupiter. Physical tilt, haptics and live music response remain unverified.

## v0.2.16 — Grouped Results and Recent Searches

Search groups tracks, artists, albums, folders and genres with plain-text rows. Group metadata is indexed lazily per library snapshot. The last ten submitted or opened searches are stored locally. Both debug builds, JVM tests and lint passed. Five isolated Pixel 9a tests passed in each orientation after removing highlighting, covering all five result types, history, navigation, playback and no-match recovery.

## v0.2.15 — Sleep Timer, Repeat One and Favorite Folders

Added a service-owned sleep timer, persisted repeat-one (Room 3→4), player actions, artist and album navigation, path-based favorite folder shortcuts and folder playlist snapshots with optional recursion. Offline and Cast debug builds installed in place on Pixel 9a, retaining the existing version label. JVM tests, lint and 15 storage cases passed. Six isolated UI flows passed in each verified orientation. Remote completion was exercised with coordinator tests. Live Cast and long-duration sleep timers remain unverified.

**Screen-off timer · Pixel 9a, Android 17.** Run the isolated app test `JupiterFlowTest#manualFolderScanToRoomToPlayerAndPausedCheckpoint` with `-PjupiterIsolatedTest` and `-Pandroid.testInstrumentationRunnerArguments.jupiterLock=timer` on an unlocked test device. This locks the device and uses two silent synthetic WAV files. The first run saw a 30 ms position correction after pause acknowledgement. The retest applied the controller pause tolerance of 250 ms and required the settled position to stay fixed for a further second. After two transitions, pause acknowledgement arrived 78 ms after the one-minute deadline. The saved checkpoint was 10 ms behind the settled position. Resume, cancellation and end-of-track stop with repeat-one enabled passed while locked. Silence does not verify audible fade quality.

## Status through v0.2.14

Juno · Main at `94b631e` when tagged. The five modules and both editions are in use. Phase 3 validation continues alongside mobile feature work. Final MVP and engine acceptance remain open. See [coverage](../docs/mvp-coverage.md) and [audio measurements](../docs/audio-validation.md).

- **v0.2.14** — A single tap on the About planet replays its entrance animation. Added English and Ukrainian accessibility labels. UI unit tests and debug build passed. Both editions were installed on Pixel 9a before the version bump. The tagged build was not separately device-tested.
- **v0.2.13** — Adopted white as the default, kept saved accents and added Rose Quartz and Solar Amber presets. Updated the launcher, About and monochrome Orbit fallbacks. Refreshed the general README and English portrait and landscape captures using isolated sample data. Both debug builds, JVM checks and lint passed. Both editions installed on Pixel 9a.
- **v0.2.13 audio** — Adjusted prefilled crossfade scheduling, prevented duplicate AAC trim and limited early drain during short playlist handoffs. Pixel 9a with KOSS Porta Pro Wireless passed 17 playback cases, including 60 consecutive joins. The owner confirmed clear steady-tone gapless playback and smooth crossfades. External signal capture, broader device coverage and endurance remain open.
- **v0.2.11–v0.2.12** — Updated Cast dialogs, pinned the Library header and clarified artist, genre and folder selection in landscape. The Cast server shutdown test now waits for termination before checking connection refusal.
- **v0.2.4–v0.2.9** — Updated the playlist picker, track details and playlist naming dialogs. Added rename, confirmed deletion, track removal with undo, drag reordering, multi-select removal, bulk additions and playlist duplication.

## Earlier milestones

**v0.2.10 — Offline and Google Cast Editions** — Both APKs retain the Jupiter launcher name. About and copied version details identify each edition in English and Ukrainian. One tag builds both APKs with separate checksums.

**Optional Google Cast** — Standard and Cast debug/release APKs built locally with the Jupiter label. Inspected all four permission sets. Cast uses a separate package, a receiver-restricted temporary LAN server and the existing playback coordinator. JVM tests (including range, token, receiver and shutdown checks), lint and workflow syntax checks passed. On Pixel 9a / Android 17, fixed a picker crash with an opaque AppCompat theme, discovered Google TV Streamer and observed connected playback progress. Pixel 9a and Google TV Streamer passed pause/resume, seeking, previous/next, rapid skips, automatic advance (including screen off), volume adjustment/restoration and reconnect. Owner confirmed TV audio and metadata. A temporary test build delayed the first audio request for up to 18 seconds. The sender retried after 11.98 seconds and resumed from the saved position. Restored the original Cast APK. Long sessions, Galaxy S25 and signed two-APK publication remain unverified.

**v0.2.3 — Redesigned Track Menu** — Added cover art, artist, labeled action icons and a filled favorite heart to the shared track dialog. Local build code 14.

**v0.2.2 — Artwork Caching, Bulk Queues and Mini-Player Transitions** — Local build code 13. Pixel real-library tests confirmed search and reversible queue edits. First queue opening still spiked to 113 ms. The final For You overlay keeps the viewport fixed. Warm scroll p95 was 11 ms both before and after. No consistent frame-time improvement established.

**Performance** — Bounded decoded cover cache, two concurrent decoders, isolated seek updates and background queue preparation with one checkpoint per bulk append. Debug build, lint and 75 local tests passed. Pixel 9a UI runner reported OK (31 tests). Run the separate benchmark with `adb shell am instrument -w -e performance true -e class com.yp.jupiter.ui.LibraryPerformanceTest com.yp.jupiter.ui.test/androidx.test.runner.AndroidJUnitRunner` and inspect the JupiterPerf log. One warm scroll comparison with 8,000 synthetic tracks reduced repeat artwork reads from 510 to 0, p95 from 12.91 to 12.37 ms, p99 from 16.25 to 14.70 ms and missed deadlines from 4/1,151 to 2/1,153. These timings exclude cold loads and do not establish performance across devices.

**v0.2.1 — Faster Library Browsing, Queue Editing and Theme Controls** — Owner authorized publishing all pending changes, updated usage guidance and refreshed English Pixel screenshots. Release version 0.2.1 uses local build code 12.

**Queue redesign** — Shared playback bars, contrasting active row, durations, drag handles with haptic feedback and accessible menus, swipe removal and confirmed clear. Undo restores the exact entry and shuffle baseline until the next queue edit, without rewinding playback. Manual browsing suspends automatic centering until the user returns or selects a track. Portrait uses the mini-player and landscape uses a separate playback pane.

Pixel 9a isolated fixture passed 30 checks per orientation. Reviewed dark and white-accent light captures in both layouts. Core, playback and mobile UI unit tests passed (7, 34 and 19). Debug assembly and lint passed with 25 warnings. Removed the temporary orientation override and test app and installed the debug update in place.

**Player stability** — Reserved space for wrapped titles and aligned the Home mini-player with other tabs. Home now shrinks the player slot and its contents together. Four targeted checks passed per orientation on Pixel 9a, including cover and seek bounds with the spectrum on and off. Debug assembly and UI unit tests passed. UI lint reported two warnings and no errors. Installed the debug update in place.

**Settings and About** — Added a settings gear, separate language selector, system theme option, visual accent picker, preview and scoped reset. Grouped playback options and clarified transition priority. Library statistics count available tracks and their distinct folders. Last scan time starts with the next successful scan observed by the UI. About includes animated Orbit artwork, copyable version, user-initiated external links and bundled notices.

Reviewed isolated Pixel 9a screenshots in portrait and landscape. The final UI runs passed 28 tests each. The isolated application passed installed version and language switching checks. UI unit tests passed (19). Debug build and lint completed with 25 warnings and no errors. Removed the temporary orientation manifest and three test packages. Installed the debug build in place.

**Seek preview** — The player shows a floating timestamp above the thumb during seeking. The label stays within the slider edges and uses tabular digits. Two targeted checks per orientation passed on Pixel 9a, including edge positions, intermediate time, layout stability and one seek on release. UI unit tests and debug assembly passed. UI lint reported three warnings and no errors. Installed the debug update in place.

**Player spacing** — Raised portrait artwork and redistributed free space when the spectrum is off. In landscape, inset artwork in both modes and spread the controls vertically without the spectrum. Reviewed Pixel 9a captures and passed four targeted checks per orientation, UI unit tests and debug assembly. UI lint reported three warnings and no errors. Installed the debug APK in place.

**Library redesign** — Added contextual search, saved sort order per category, a collapsible header, fast scrolling for long lists, album art grids, adaptive group and track panes, folder breadcrumbs, pull-to-refresh and playback indicators. Long-press selects tracks for playback or queue append. Filtering a folder preserves the direct sibling queue in filename order when playing a single result.

Pixel 9a isolated fixture passed 25 tests per orientation. Reviewed Tracks, Albums and Artists in both orientations. After refining filtered folder playback, reran three targeted checks in each orientation. Refresh used a simulated indexer. UI unit tests, debug assembly and lint completed with 26 warnings and no errors. Removed the temporary test manifest and package and installed the debug APK in place.

**v0.2.0 — A New Home, Adaptive Layouts and Playback Gestures** — Owner authorized publication. Refreshed the English README with eight portrait and four landscape captures from the isolated Pixel 9a fixture.

**Home redesign** — Featured transport preserves queue and position. Portrait hands off to the mini-player on scroll, while wide layouts keep the card alongside the feed. Jump back in excludes the current song. Recently added groups tagged albums by album artist (fallback to track artist) with a full track list available. On repeat ranks qualified plays. Shuffle all is available without a current track.

Pixel 9a verification used sample data. Each orientation passed 21 instrumentation tests and a separate scrolling and player-return check. Reviewed both Home captures. UI unit tests passed (19). Build and lint completed with 26 warnings and no errors. Removed the temporary orientation override and test package, then installed the debug build in place.

**Playback gestures and navigation** — Horizontal swipes on mini-player and album art change tracks. A soft cover tint fades independently of the visualizer. Long-press queue drag uses edge scrolling and one revision-checked move on release, retaining the Move Up action. Tabs restore their detail screen, and nested folders retain scroll positions across navigation.

Pixel 9a verification with isolated fixtures passed 20 tests per orientation, including both swipe directions, nested folder restoration and a queue drop. UI unit tests passed (18). Debug build and lint completed with 26 warnings and no errors. Removed temporary test overrides and installed the debug APK in place.

**Adaptive mobile layouts** — Implemented navigation rail and inline headers, responsive mini-player controls, wide library metadata and split layouts for Home, Scan, Settings, playlists and Queue. Refined portrait shelves, artwork and player spacing.

Pixel 9a verification used isolated sample data with 12 previews and 18 passing instrumentation tests per orientation. UI unit tests passed (18). Debug build and app/UI lint completed with 26 warnings and no errors. Removed the temporary orientation manifest and test package, then installed the debug APK in place.

**v0.1.9 — Smoother Navigation and Playback Controls** — Owner authorized publishing motion improvements, a reorganized README and refreshed English screenshots.

**UI motion** — Compose transitions use short, finite animations for navigation, tab selection, playback controls, player artwork, queue edits and crossfade settings. Only the incoming screen is composed to preserve focus and avoid duplicate playback effects.

**v0.1.8 — Orbit Artwork and App Icon** — Owner authorized publishing the Orbit artwork, launcher and About updates, refreshed English screenshots and signed release.

**Missing artwork** — Use the Orbit planet and satellite shared with the launcher and About screen with subtle album colors, falling back to the folder for untagged tracks. The catalog supplies the same artwork to the UI and Media3. Real covers retain priority.

**v0.1.7 — Adaptive Launcher Icon** — Owner authorized publishing the About planet as an adaptive launcher icon with a monochrome layer for themed icons. The README uses the standard icon rendered on the Pixel 9a.

**v0.1.6** — Owner authorized publishing Music folder scanning, improved contrast for custom accent colors, visible shuffle and repeat indicators, and refreshed English Pixel screenshots.

**Music-only default scan** — Filter MediaStore by the top-level Music directory before metadata reads. Explicit folder grants remain independent. The next manual rescan reconciles previously indexed files outside the new scope. Pixel inventory tests cover Music, nested paths, Recordings, Podcasts and Notifications.

**v0.1.5 — Settings Redesign** — Owner authorized publishing the redesigned settings, three English Pixel screenshots and signed release. The release workflow uses a matching Jupiter version and title from the release commit.

**Settings overview** — Owner approved separate Playback and Appearance pages, current-value summaries, a direct visualization switch and links to Scan and About. Back from a settings detail restores the overview. The duration slider appears only for active crossfade and retains its saved value.

**v0.1.4** — Owner authorized publishing English localization, the in-app language picker and four English Pixel screenshots.

**English localization** — English fallback and Ukrainian resources use Android plurals. Android 13+ exposes both languages in per-app settings. The Appearance section offers system default, English and Ukrainian. Android 10–12 store the app override locally.

**v0.1.3** — Owner authorized publication of the adaptive particle spectrum, reorganized settings and refreshed Pixel screenshots. Per-band averages keep accents visible in dense mixes. Bass drives the line glow without detached particles.

**Player visualization** — Owner reference supersedes Aurora and the mode picker. A single stationary spectrum uses cover colors or an amber fallback, a smooth bass-driven line, mirrored frequency peaks and a shorter reflection. Bass pulses affect brightness without launching detached dots. Room v3 retains its legacy type column for compatibility. Only visibility is configurable. Disabling removes the canvas and bypasses PCM capture on both decks.

**v0.1.2** — Owner authorized publishing all pending changes, the Pixel Aurora screenshot and the signed release. Includes the visualizer, filled favorite heart, media session artwork and search styling.

**Jupiter Aurora** — Owner approved cover-inspired colors, a bass-responsive center and soft, slightly asymmetric trails. Sample the decoded artwork off the UI thread and use theme colors for neutral or missing covers. Each ribbon carries its own frequency history from the shared origin toward both edges. The Pixel preview used synthetic levels and original sample artwork.

**Player polish · 2026-12-26** — Added frame-paced frequency animation with a gradual start and decaying pause. Removed the search field's inner focus border. Media3 now receives current artwork from the catalog with stale-result protection. After correcting the Compose animation clock, 16 UI and 16 playback tests passed on Pixel, plus 41 JVM tests across these modules. Installed the debug update. The artwork assertion checks session metadata, not System UI rendering.

**Audio visualization · 2026-12-26** — Owner requested eight-band-style overlapping waves in place of the hidden single line. The player renders eight independently colored curves from decoded PCM, with fast attack and slower decay. Analysis uses 40 ms windows near each output playback head, weighted by deck gain during fades. It runs off the audio thread while the visible player subscribes. No microphone, new permission, PCM storage on disk or change to output gain. Callisto identified a short prefill gap, so the ring retains initial writes before the first poll. The muted Pixel tone test verified nonzero response, pause/resume and identical submitted PCM. Visual preview uses synthetic levels and artwork. Physical latency and battery impact remain unmeasured.

**2026-12-26 · Mobile UI refresh** — Owner requested a creative refresh and approved search recovery. Home features a resume card, navigation highlights the active tab, and the player adapts to wide windows. Custom accent foregrounds target 4.5:1 contrast. Applied [Compose accessibility guidance](https://developer.android.com/develop/ui/compose/accessibility/api-defaults) and [adaptive layout guidance](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes). Debug assembly, UI lint, 10 UI JVM and 16 UI device tests passed, including forced narrow and wide layouts. Inspected sample captures and installed the debug APK on Pixel 9a. Physical rotation and TalkBack remain unverified.

**Release workflow** — Owner requested the Luminote flow and authorized a dedicated signing key. Version tags drive signed APKs, release notes, QA/dev prereleases and a checksum manifest. The first hosted build could not find sdkmanager on PATH. Both workflows now call its Android SDK path directly.

**Android CI** — Owner authorized publishing the workflow and tagging the first passing main build as `v0.1.0`. Debug APK naming uses Gradle output metadata. CI runs JVM tests and lint. The initial lint run flagged a direct queue StateFlow read, replaced with lifecycle-aware collection.

**Publication · 2026-12-22** — Owner authorized commit and push. Updated the English GitHub description and README. Captured Library, Player and Queue from the Pixel with the isolated Compose fixture and synthetic artwork. The opt-in `MobileFlowTest.readmeScreenshots` test passed with instrumentation argument `screenshots=true`.

**About · 2026-12-22** — Owner approved Settings → Про Jupiter with an accent-colored planet, installed version, offline privacy summary, author Yurii Pasternak and an explicit link to the GitHub origin. The OS handles the external link. Jupiter retains its offline permissions.

**Visual recheck** — On the Pixel the queue control was fully visible above the cover in both themes. Opened the queue and returned, checked light settings and nested Music → AAC browsing, then restored dark mode. Filename queue selection was exercised with test data so the owner's current queue stayed intact. Landscape and large font scales remain unverified.

**Folder and player update · 2026-12-22** — Owner approved nested browsing, filename order and a redesigned queue action. Added direct-child folders and parent navigation. Track selection starts a queue of direct files sorted case-insensitively by filename. Room v2 backfills local filenames from source paths and reads provider display names during scans. Europa moved queue access beside Back. The debug build, lint, 53 JVM tests, 11 storage device tests and 11 UI device tests passed. These include a v1 migration, nested navigation and a light 320 × 568 dp queue check. After in-place installation Pixel Room passed quick_check, all 7,200 active tracks had filenames and the queue retained 47 entries.

**Pixel 9a rescan and visual review · 2026-12-22** — The corrected build showed progress and completed with 7,200 tracks and one skip. Room quick_check returned ok. The 7,202 source IDs matched MediaStore exactly, with 7,200 available music items, one inactive notification and the earlier WMA retry. No available title was blank or duration nonpositive. The queue retained 47 entries. Inspected dark Home, Settings, Scan, Library artists and tracks, Search, Collection, paused player and queue at 1080 × 2424. Real covers, navigation, long labels, queue opening and system Back worked. The queue link is partly below the initial player viewport with three-button navigation, but remains tappable and scrolls fully into view. Light theme and other device sizes remain unverified.

**Pixel library audit · 2026-12-22** — Updated the regular installation in place. Before rescan, Room quick_check passed and all 7,202 MediaStore audio IDs matched index sources. Of 7,201 available entries, 7,200 were music and one was a notification. No available entry had a blank title or nonpositive duration. One WMA music item without platform duration remained marked for retry. Excluded alert-only audio from volume discovery while retaining music and explicit tree selection. All ten data device tests passed, including a new notification fixture. Installed the corrected build. The locked screen prevented foreground review and manual rescan. No personal files were changed.

**UI review · 2026-12-22** — Callisto identified cross-field search and stale result selection. Europa aligned search with the prototype and hid rows belonging to earlier queries. The saved-state review found no confirmed scroll defect. All 51 JVM tests passed, including mixed-case Ukrainian search. Debug APK and UI test APK assembled. Lint reported 0 errors and 27 warnings. Device UI regression, visual comparison and a real mixed library remain open. The Pixel was reserved for owner listening tests.

**Local regression checks · 2026-12-22** — The mixed 8,002-track inventory test reproduced a stale retry flag when an unreadable file was subsequently deleted. Reconciliation now clears it only after confirming absence on an available root. The test passed after the fix, including recovery and offline-root retention. Playback coordinator tests verified that buffering does not count as listening, duplicate occurrences qualify independently and a permanent interruption cancels transient resume. These use synthetic input. Independent FFmpeg verification returned 30,720 frames for each of eight fixtures.

**Bluetooth and lock-screen follow-up · 2026-12-22** — Four muted A2DP route diagnostics completed. The isolated silent playback test put the Pixel to sleep, waited for KeyguardManager, verified progress, pause, stable position, Beta metadata, resume, previous to Alpha and pause while locked. One targeted test passed. Visible system controls and audible transitions still need physical verification. To repeat from an unlocked test phone, run the following command. It locks the screen.

```powershell
.\gradlew.bat -PjupiterIsolatedTest "-Pandroid.testInstrumentationRunnerArguments.jupiterLock=sleep" "-Pandroid.testInstrumentationRunnerArguments.class=com.yp.jupiter.app.JupiterFlowTest#manualFolderScanToRoomToPlayerAndPausedCheckpoint" :app:connectedDebugAndroidTest
```

**Latest validation · 2026-12-22** — Both isolated app tests passed on Pixel 9a after extending background MediaController coverage. With the Activity stopped, progress continued, pause settled and held for 600 ms, metadata stayed on Beta and resume advanced at least 500 ms. The initial exact pause assertion observed a 65 ms final correction. The revised test allows up to 250 ms correction over 350 ms before checking stability. The regular debug APK rebuilt. Longer muted fades reproduced a 40 ms early start. Bluetooth and physical lock-screen controls remain open.

**Started** 2026-12-20 at `74021a4`

Deliver [the complete mobile MVP](../docs/product.md) in the approved [five modules](../docs/architecture.md). [Prototype](../docs/design/Jupiter-prototype-v0.0.1.html), [design](../docs/design/DESIGN.md), [tokens](../docs/design/tokens.json) and [acceptance cases](../docs/mvp-coverage.md) remain authoritative. No separate experimental app, telemetry, cloud backup, commits or pushes.

| Phase | Owner and write scope | Exit evidence |
| --- | --- | --- |
| 1 · Foundation | Juno owns root, build, app, core, integration and records. Galileo controls boundaries. Specialists own their module sources. | Five modules, Hilt, Room, core policy tests, build, lint and independent review |
| 2 · First vertical slice | Data Library owns `:data-local`, Playback Audio owns `:playback`, Europa owns `:ui-mobile`. Run at most two specialists at a time. | Manual scan → Room → browse → select → play and control → paused restore |
| 3 · Audio validation | Playback Audio and Juno use `:playback`. Ganymede verifies behavior. | [Signal, route and format measurements](../docs/audio-validation.md), reproducible device tests. Alternative renderer if required. |
| 4 · Complete MVP | Specialists by module. Callisto independently reviews code, tests, architecture and design. | M01–M14 including edge cases, 8,000+ tracks, review and device evidence |

## Progress and verification

- 2026-12-20 · Owner authorized implementation, minimum SDK 29 and integrated Media3 validation. Galileo confirmed boundaries and rules for overlapping scans, paused restore and qualification.
- Juno generated the wrapper and module builds, defined core contracts and wired app and privacy configuration. Three initial core policy tests passed. Resource linking passed after rebuilding the initial incomplete outputs.
- The owner connected a Pixel 9a running Android 17. Initial debug assembly and lint completed. Compose tests exposed a transitive Espresso incompatibility on API 37. Explicit Espresso 3.7.0 fixed the failure.
- Callisto independently reviewed the initial architecture, code, tests and UI geometry. Added revision validation on queue mutation, protected previously qualified listens from later duration changes and assigned source identity checks for the indexer. Eight device tests passed across Room and Compose after the fixes. This verifies the initial screens and isolated storage only.
- **Phase 2** — Data Library implemented MediaStore and document-tree scans with incremental reconciliation. Playback Audio implemented ExoPlayer decks. Juno connected Hilt, Room, service, controller, listening history and queue checkpoints. Europa implemented mobile screens and interactions from M01–M13.
- **Design clarification** — The owner approved folder controls on Scan, the Android picker, themed prompt and track info dialogs, retry/skip on playback errors and a Settings link for permanent denial. Omit the silent crossfade demo. The approved reference files remain unchanged.
- **2026-12-21 · Pixel 9a, API 37** — Eight Room cases passed, including 8,001 synthetic tracks, rescan, deletion, cancellation, revocation and alternative sources. Ganymede traced a gesture-test hang to a string lookup waiting on Activity idleness. All nine Compose cases then passed. These use test doubles.
- **Integrated device evidence** — Two app tests passed with a private document provider and real metadata reads, Room, Compose, ExoPlayer and a Media3 controller. The test advanced tracks, paused in the background and verified a saved position. Separate `jupiterRestart=save` and `restore` runs passed across a forced stop of the isolated test app, including shuffle, repeat and no autoplay. No phone reboot was performed.
- **Scale** — In the first long run the screen slept after indexing and the UI step failed. The isolated test now keeps its own window awake. The rerun with `jupiterLibrary=8001` passed both app cases in 105.387 s total, including the 8,001-entry queue. Document IDs and names were distinct. Two silent WAV payloads were reused. Real media variety, artwork load and scan-under-playback endurance remain open.
- **Independent review** — Callisto checked the module graph, privacy, UI tokens and 22 icon geometries. Fixes cover queue edits during a write, inaccessible last-entry removal, failure and retry context, interrupted focus, stale sources, buffering controls and source identity after moves. A second review requested coverage of a fresh URI returning at an old path, immediate Clear during writes and nonzero Opus seeking.
- **Phase 3** — [Device evidence and remaining engine gates](../docs/audio-validation.md). Galileo identified both late submission and output startup latency. The engine remains provisional. M14, physical routes, full visual comparison and remaining [acceptance cases](../docs/mvp-coverage.md) remain open.
- **Audio follow-up** — Corrected terminal MP3 padding, Opus start and end alignment, short repeat output resets and the timing of prefilled decks. On Pixel, one muted run per setting gave estimated overlaps of 999.94, 4,999.97 and 11,999.99 ms. A single run cannot qualify physical sound or timing repeatability.
- **2026-12-22 · Review follow-up** — Reserved IDs for temporarily unreadable moved sources, sampled listening ticks before queueing and handled a zero-frame successor with stale duration. Added tests for each case. All 47 JVM tests and 14 playback device tests passed, including Opus resume/seek, lossless byte comparisons, mixed formats, pause, gain, invalid input and empty successors.
- **Device recheck** — All nine storage tests passed. A real MediaStore test verified the pending, published and deleted states of its own WAV. The locked Pixel prevented Compose hierarchy discovery in nine UI tests and one app flow. With the Pixel unlocked, all nine UI and both isolated app tests passed. Across separate runs this gives 34 passing device tests. The regular debug build, 47 JVM tests and lint completed with zero lint errors and 27 warnings. The packaged manifest targets API 37, supports API 29 and has no network access permissions.
- **Audio timing** — Corrected the incoming position estimate at handoff and recorded new 1/5/12 s traces. One 1 s run overlapped by 1,040.03 ms. Added muted batch acquisition and offline replay with per-setting percentiles. Keep [engine acceptance](../docs/audio-validation.md) open.
- **Pixel follow-up** — The 30-run 1 s batch with both modes enabled reported 0.22 ms p95 absolute estimated overlap error, 0.23 ms maximum and no underruns. Single controls for gapless alone, both off and crossfade alone also passed submitted PCM checks. Route output remains uncalibrated. Updated the regular debug installation in place using `adb install -r`. No user library was cleared.
