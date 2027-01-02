# Jupiter Challenges

**Status** — Implemented locally. Open the trophy on For You or Listening statistics, then enable Music challenges. The [catalog of 180 objectives](challenge-catalog.md) is available in English and Ukrainian.

## Product scope

Give listeners a reason to explore their own music. Challenges are optional, fully offline and available from **For You** and **Listening statistics**. No accounts, telemetry, leaderboards, penalties or automatic sharing.

| Collection | Purpose | Approved examples |
|---|---|---|
| [Daily](challenge-catalog.md#daily-challenges) | A short, achievable discovery | First Contact, Time Traveler, Explorer, Rediscovery |
| [Weekly](challenge-catalog.md#weekly-challenges) | A goal across several sessions | Full Orbit, Deep Space, Genre Voyager, Marathon |
| [Permanent](challenge-catalog.md#permanent-achievements) | Lifetime milestones | Liftoff, Europa, Ganymede, Full Moon |

The screen uses Jupiter’s [design system](design/DESIGN.md), space illustrations and animated progress rings. Daily, Weekly and Lifetime share a history view. The summary and controls move to the left pane in landscape.

## Rotation and progress

- Offer up to three daily challenges (quick, discovery, personalized) and three weekly challenges (listening, exploration, stretch). Track all 60 permanent achievements concurrently.
- Use local calendar days and Monday-start weeks. Store the assigned period, time zone and end instant. Keep an active period stable during travel or clock changes. Never award the same instance twice.
- Evaluate rotation on opening Challenges and at midnight while visible. Recheck the last assignments against local playback evidence before rotating. Do not assign a backlog for missed periods.
- A daily challenge streak counts consecutive dates with at least one daily completion. Track the weekly equivalent separately. Listening streak achievements count listening days independently. A missed period ends the current streak and preserves the record.
- Retain successful assignments in history. Incomplete objectives expire at rotation. Keep completed achievements unlocked after rescans and additions.
- Disabling challenges hides their UI and stops challenge-specific processing. Preserve earned awards. Do not change ordinary listening statistics or playback behavior.

## Dynamic generation

Separate the **template** (stable ID, objective type, filters and target) from the **assignment** (period, selected values, eligible identities, target and progress). Localized text describes the rule. Never parse the rendered title to calculate progress.

| Parameter | Source and constraints |
|---|---|
| `{{artist}}`, `{{artistA}}`, `{{artistB}}` | Existing artist groups. Paired values must be distinct and individually eligible. |
| `{{album}}`, `{{position}}` | Library album identity including album artist. Require reliable disc and track order for numbered objectives. |
| `{{track}}` | An available track ID. Resolve the displayed artist from the same track. |
| `{{genre}}`, `{{genreA}}`, `{{genreB}}` | Known genre groups. Exclude blank or unknown values. |
| `{{year}}`, `{{decade}}` | Valid release years in the library. Derive the decade from the year, so 1994 belongs to the 1990s. |
| `{{folder}}`, `{{playlist}}` | Indexed folder identity or playlist ID with enough available members. Keep names for display. |
| `{{letter}}` | First meaningful character of an eligible title or artist, respecting the local alphabet. |
| `{{format}}` | Known audio format. Require confirmed codec information for lossless goals. |
| `{{days}}` | A lookback interval supported by prior listening history. Insert the number only. |
| `{{count}}`, `{{duration}}`, `{{month}}` | Reserved for future variants. Bound quantities by eligible content and time. Localize month names and units. |

### Selection procedure

1. Reuse the current library snapshot, playlist membership and local history. Exclude unavailable items and missing fields only when the objective depends on them.
2. Check metadata, distinct matches, past time windows and available time for duration goals. Feasibility is an estimate for objectives involving many songs.
3. Prefer a different template from the preceding period. Use the period date to seed selection.
4. Persist the assignment before showing it. Bind by stable IDs and keep displayed targets fixed. Reopening the app, rotating or changing language must not reroll a challenge.
5. After a rescan, use new tracks, artists, albums and years for the next draw automatically. An empty draw can populate immediately after scanning. Assigned targets stay fixed until rotation, even if a file disappears.
6. For small libraries prefer simpler eligible objectives. Only scale quantities explicitly defined as variable. Show fewer goals if necessary. Never silently lower a named milestone.

**Example** — D12 requires two different tracks by one artist. A newly scanned artist with one track can appear in D11. When a second track arrives, that artist also qualifies for D12. A repeat of the first song still leaves D12 at 1/2. No artist-specific code or app update is required.

**Combined example** — A future template could ask for `{{count}}` tracks from `{{genre}}` released in `{{decade}}`. Choose a nonempty genre–decade intersection first, then select a feasible count. This example is outside the numbered catalog.

## Counting rules

| Objective | Evidence |
|---|---|
| Listen or play | Use the [existing qualification rule](product.md) once per play after 30 seconds or half the duration, whichever comes first. Starts alone do not qualify. |
| Unique tracks or groups | Count distinct library identities. Repeated plays count toward total-play milestones and explicit repeat goals. |
| Unplayed or rediscovered | Check history before the qualifying playback. Unplayed means zero prior qualified plays. Rediscovery requires a prior play and the required gap. Freeze ranking and recency cutoffs at assignment. |
| Listening time | Count actual listening time. Exclude pauses, buffering and seek jumps. Avoid double-counting crossfade overlap. Split elapsed time at period boundaries. |
| Finish or no skips | Require a natural end or automatic handoff and at least 90% listening coverage. Explicit skips break consecutive runs. |
| Albums and playlists | Snapshot distinct available members. Exploring requires one qualifying track. Finishing requires every included track to finish. Enforce ordering only when requested. |
| Library coverage | Divide distinct qualified available tracks by eligible library size. Empty libraries never unlock coverage awards. Recompute pending goals on completed scans. |
| Favorites and creation | Count successful actions while enabled. Repeated toggles of the same favorite count once. Current favorites and saved playlists also contribute to lifetime milestones. |
| Challenge milestones | Count distinct completed daily and weekly assignments. Exclude permanent unlocks to prevent recursive awards. |

One play can advance several applicable objectives. Use event identity to prevent duplicate credit after reconnects, repeated checkpoints or retries. Count past listening toward permanent achievements only when the stored evidence proves the rule.

## Implementation boundaries

Follow the [five-module architecture](architecture.md). No new service, media permission, remote catalog, scheduled polling or additional playback clock is needed.

- **Core** owns typed rules, eligibility, period boundaries and progress calculations. Keep selection deterministic in tests with an injected clock and seed.
- **Data-local** stores assignments, bindings, progress, completion history and streaks. Persist an award and its progress update atomically. Reuse indexed metadata and existing statistics.
- **Playback** marks natural endings, shuffle at play start and interruptions on the existing checkpoints. Room 7 and manual backup v2 retain these fields. Older backups remain readable. Old events cannot prove a finish or uninterrupted playback.
- **UI-mobile** presents observable progress using the shared controls. Keep selection and library-wide calculations outside composition. Resolve text from localized resources.
- **App** wires the dependencies for both editions. Use the same rules for Cast when the necessary evidence exists.

## Checks before release

- Exercise empty, sparse and 8,000+ track libraries, missing tags, repeated names and new artist/year combinations after incremental scans.
- Verify one credit per play across pause, seek, repeat, crossfade, Bluetooth reconnection, restart and midnight. Test daylight-saving changes and week rollover.
- Verify that an unavailable SD card, edited tags, deleted playlists and new library additions preserve earned awards.
- Check that a language change updates only the wording. Test long dynamic labels, large text, reduced motion and offline operation.
- Compare background wakeups and scrolling with challenges disabled and enabled. No extra periodic background work.

## Limits and defaults

Assignments and awards live in an atomic file in app-private no-backup storage. Manual backups include playback evidence, not the challenge journal. Playlist and folder goals use membership rather than the screen used to start playback. Seasons are three-month groups starting in December. Time spanning a boundary is estimated from play start and actual listened duration because events do not contain a pause timeline. The board observes detailed history only while visible. No XP, purchases or notifications.
