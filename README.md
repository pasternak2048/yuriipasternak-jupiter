<p align="center">
  <img src="docs/launcher.png" width="108" alt="Jupiter and its four moons">
</p>

<h1 align="center">Jupiter</h1>

<p align="center"><strong>A local music player for Android, built around the way you organize your music.</strong></p>
<p align="center">Android 10+ &nbsp;·&nbsp; English &amp; Ukrainian &nbsp;·&nbsp; No ads or accounts</p>

<p align="center">
  <a href="https://github.com/pasternak2048/yuriipasternak-jupiter/releases/latest"><img alt="Download the latest release" src="https://img.shields.io/github/v/release/pasternak2048/yuriipasternak-jupiter?label=Download&amp;style=flat-square&amp;color=285c51"></a>
  <a href="https://github.com/pasternak2048/yuriipasternak-jupiter/actions/workflows/android.yml"><img alt="Android build status" src="https://github.com/pasternak2048/yuriipasternak-jupiter/actions/workflows/android.yml/badge.svg?branch=main"></a>
</p>

<p align="center">
  <a href="#install">Install</a> &nbsp;·&nbsp;
  <a href="#your-library">Library</a> &nbsp;·&nbsp;
  <a href="#home-screen-widgets">Widgets</a> &nbsp;·&nbsp;
  <a href="#listening-statistics">Statistics</a> &nbsp;·&nbsp;
  <a href="#jupiter-challenges">Challenges</a> &nbsp;·&nbsp;
  <a href="#backup-and-restore">Backup</a> &nbsp;·&nbsp;
  <a href="#lyrics-and-tags">Lyrics &amp; tags</a> &nbsp;·&nbsp;
  <a href="#sound">Sound</a> &nbsp;·&nbsp;
  <a href="#google-cast">Cast</a> &nbsp;·&nbsp;
  <a href="#gallery">Gallery</a> &nbsp;·&nbsp;
  <a href="#development">Development</a>
</p>

<p align="center">
  <a href="docs/screenshots/home.png"><img src="docs/screenshots/home.png" width="24%" alt="For you with playback controls and recent albums"></a>
  <a href="docs/screenshots/player.png"><img src="docs/screenshots/player.png" width="24%" alt="Now playing with music-note artwork and a live spectrum"></a>
  <a href="docs/screenshots/sound.png"><img src="docs/screenshots/sound.png" width="24%" alt="ReplayGain and five-band equalizer with the Vocals preset"></a>
  <a href="docs/screenshots/collection.png"><img src="docs/screenshots/collection.png" width="24%" alt="Favorites and playlists with album art collages"></a>
</p>

Jupiter plays the music files you keep on your phone. Open an album for a gapless listen, play a folder in filename order, or turn a spontaneous queue into a playlist. When you come back, your track and position are waiting for you.

**The Offline edition has no internet permission.** Jupiter keeps listening history, playlists and preferences on your device. You can export a backup to a location you choose. A separate Google Cast edition adds playback on a compatible TV or speaker.

## Install

[**Download a signed APK from GitHub Releases**](https://github.com/pasternak2048/yuriipasternak-jupiter/releases/latest)

| Choose | Release asset | Best for |
| --- | --- | --- |
| **Offline** | `Jupiter-v<version>.apk` | Listening on your phone, wired headphones or Bluetooth devices. No telemetry or Cast SDK. |
| **Google Cast** | `Jupiter-Cast-v<version>.apk` | The same local player plus streaming to a Cast receiver. Includes Google SDK diagnostics. |

Both apps appear as **Jupiter** and can coexist. Each has its own library and settings. Check **Settings → About Jupiter** before updating, then install the APK for that same edition. The JSON files in a release contain update metadata and SHA-256 checksums.

### Play your first track

1. Put your music in Android’s **Music** folder, or leave it where it is and choose **Add folder** in **Settings → Music library**.
2. Grant access and tap **Scan library**. Jupiter checks Music and its subfolders by default. Recordings and Podcasts outside Music stay out unless you add them.
3. Open **Library**, choose a track and tap the mini-player to expand it. Swipe sideways on the cover to change tracks.

Run another scan after adding, moving or deleting files. Jupiter updates the index incrementally and distinguishes a missing file from a temporarily unavailable source.

## Home screen widgets

Long-press an empty area of the home screen, open **Widgets** and choose **Jupiter**. Drag the resize handles to change layouts. Tap the artwork or title to open the app.

| Layout | Controls |
| --- | --- |
| **Compact** | Cover, title, artist and play/pause |
| **Wide** | Adds previous, next, a progress bar and a favorite button when space permits |
| **Large · 4×2** | Full playback controls, favorite, elapsed time and time remaining |

<p align="center">
  <a href="docs/screenshots/widget-large.png"><img src="docs/screenshots/widget-large.png" width="55%" alt="Large widget with playback controls and timeline"></a><br>
  <a href="docs/screenshots/widget-compact.png"><img src="docs/screenshots/widget-compact.png" width="35%" alt="Compact Jupiter widget with cover, title, artist and pause button"></a>
  <a href="docs/screenshots/widget-wide.png"><img src="docs/screenshots/widget-wide.png" width="55%" alt="Wide Jupiter widget with previous, pause and next buttons"></a>
</p>

Each widget controls the edition it belongs to. If Jupiter is closed, tap play to resume your saved queue. Adding a widget never starts music automatically.

## Your library

<p align="center">
  <a href="docs/screenshots/albums.png"><img src="docs/screenshots/albums.png" width="24%" alt="Album grid in light mode"></a>
  <a href="docs/screenshots/library.png"><img src="docs/screenshots/library.png" width="24%" alt="Track list with durations and playback actions"></a>
  <a href="docs/screenshots/search.png"><img src="docs/screenshots/search.png" width="24%" alt="Results grouped by tracks and artists"></a>
  <a href="docs/screenshots/favorites.png"><img src="docs/screenshots/favorites.png" width="24%" alt="Favorites with total duration and playback controls"></a>
</p>

| Where | What you can do |
| --- | --- |
| **For you** | Resume playback, revisit recent listens and see newly added albums and most-played tracks. Suggestions use local listening history. |
| **Search** | Find tracks, artists, albums, folders and genres. Tap the field to revisit your last ten searches in one column in portrait or two in landscape. Tap a term to search again, remove one or clear all. |
| **Library** | Sort tracks by name, artist, date added, duration, play count or year in either direction. Drag along the right edge to jump through long lists. |
| **Folders** | Browse subfolders, pin favorites and play the files in the current folder. Create a playlist from a folder with the option to include subfolders. |
| **Collection** | Add multiple tracks, arrange them by dragging, duplicate a playlist or undo a removal. Playlist edits leave the files on disk untouched. |

### Listening statistics

Open the chart in **For you**. Choose today, this week, month, year or all time. The period stays selected as you switch tabs.

- **Overview** shows listening time, plays, unique tracks and streaks. Switch from activity to the listening clock to find your busiest hours. Personal records highlight your longest listening day and most-played track for the period.
- **Rankings** lists top tracks, artists and albums by plays. Genre bars show the share of listening time. Tap a track to play the ranking, or open an artist, album or genre in your library.

A play counts after **30 seconds or half the track**, whichever comes first. Repeats count toward plays, but each qualifying track counts once toward unique tracks. Time is grouped by the local hour when playback began.

<p align="center">
  <a href="docs/screenshots/statistics.png"><img src="docs/screenshots/statistics.png" width="24%" alt="Weekly listening overview and streaks"></a>
  <a href="docs/screenshots/rankings.png"><img src="docs/screenshots/rankings.png" width="24%" alt="Most-played tracks and artists"></a>
  <a href="docs/screenshots/statistics-landscape.png"><img src="docs/screenshots/statistics-landscape.png" width="48%" alt="Weekly activity and comparison in landscape"></a>
</p>

### Jupiter Challenges

Looking for something to play? Tap the trophy on **For You** or **Listening statistics** and enable **Listening challenges**. Jupiter picks goals from your own library. As you add music, new artists, albums, genres and years become eligible for future draws.

<p align="center">
  <a href="docs/screenshots/challenges.png"><img src="docs/screenshots/challenges.png" width="30%" alt="Daily challenges and progress rings"></a>
  <a href="docs/screenshots/weekly.png"><img src="docs/screenshots/weekly.png" width="30%" alt="Weekly goals and streak"></a>
  <a href="docs/screenshots/achievements.png"><img src="docs/screenshots/achievements.png" width="30%" alt="Lifetime achievements and unlocked badges"></a>
</p>

| Collection | How it works | Try this |
| --- | --- | --- |
| Daily | Up to three goals each day from 60 templates | **First Contact** · Listen to a track you’ve never played. |
| Weekly | Up to three goals each week from 60 templates | **Artist Marathon** · Spend two hours with a featured artist. |
| Lifetime | All 60 milestones progress together | **Full Moon** · Listen to every track in your library. |

Complete one goal to keep that day’s or week’s streak going. Tap the history icon to revisit completed challenges. Everything runs offline, and participation is optional.

<p align="center">
  <a href="docs/screenshots/challenges-landscape.png"><img src="docs/screenshots/challenges-landscape.png" width="80%" alt="Challenges in landscape with the streak summary beside daily goals"></a>
</p>

[Browse all 180 challenges](docs/challenge-catalog.md) · [How progress and streaks work](docs/challenges.md)

### Smart playlists

Open **Collection** for four playlists that update as you scan and listen.

| Playlist | What’s inside |
| --- | --- |
| **New tracks** | The 50 most recently added tracks. |
| **On repeat** | Tracks ranked by play count. |
| **Forgotten** | Tracks you last started at least 30 days ago, oldest first. |
| **Never played** | Tracks you haven’t started yet. |

### From a queue to a playlist

Use **⋮** beside a track to play it next or add it to the end. Open **Queue** to jump to the current song and see what plays next. Drag the handles to reorder, or swipe a row to remove it and use **Undo** to bring it back.

Choose **Queue → ⋮ → Save queue as playlist** to keep the mix. A queue can contain repeated tracks. A saved playlist keeps the first occurrence of each track in playback order.

<p align="center">
  <a href="docs/screenshots/queue-landscape.png"><img src="docs/screenshots/queue-landscape.png" width="49%" alt="Landscape queue beside the current song"></a>
  <a href="docs/screenshots/collection-landscape.png"><img src="docs/screenshots/collection-landscape.png" width="49%" alt="Playlists and their contents side by side"></a>
</p>

### Exchange playlists with other players

In **Collection → Import**, choose an M3U or M3U8 file. Review the matched and skipped counts, edit the name and confirm. Jupiter keeps the first occurrence of each matched track in file order. Scan your music first so Jupiter can find it.

Use **Playlist → ⋮ → Export** to save a UTF-8 playlist through Android’s file picker. The file contains paths and track details. Copy the music separately if you move to another device.

## Lyrics and tags

<p align="center">
  <a href="docs/screenshots/lyrics.png"><img src="docs/screenshots/lyrics.png" width="25%" alt="Synced lyrics following the current song"></a>
  <a href="docs/screenshots/lyrics-landscape.png"><img src="docs/screenshots/lyrics-landscape.png" width="46%" alt="Lyrics and timing controls in landscape"></a>
  <a href="docs/screenshots/tags.png"><img src="docs/screenshots/tags.png" width="25%" alt="Edit tags and replace album artwork"></a>
</p>

**Follow a song.** Open **Player → ⋮ → Lyrics**. Jupiter looks for a matching file such as `Afterglow.lrc` beside `Afterglow.mp3`, then checks embedded lyrics. If Android hides the file, pick it manually. Jupiter saves a private copy for that track. Plain lyrics are readable too.

**Jump to a verse.** Tap a timed line to seek, or scroll ahead and tap **Current line** to resume following. Use the clock to shift the lyrics by up to five seconds in 50 ms steps.

**Fix a track.** Pause the song and choose **Track → ⋮ → Edit tags**. Change the title, artist, album, album artist, genre, year, track or disc number. Preview, replace or remove the cover.

> **Saving edits changes the music file.** Android may ask for write access. Jupiter keeps a full copy of the first original for **Restore original**. These copies use device storage and disappear if you clear app data or uninstall. Keep a separate backup of your music.

## Library maintenance

Open **Settings → Library maintenance** to compare possible duplicates or find missing titles, artists, albums, genres, years and track numbers. Matching audio samples suggest possible copies. Compare the paths and track details before changing any files. Jupiter never merges or deletes music during review.

**Upgrading from an earlier version?** Rescan once to check existing tracks for year and title tags. Tracks without a year sort last in either direction.

## Backup and restore

Jupiter reads both v1 and v2 backups. New v2 backups include additional listening details. Challenge assignments, streaks and awards stay on the device.

1. Open **Settings → Backup & restore → Create backup**. Choose a private location for the **unencrypted JSON file**.
2. On the destination device or edition, copy your music separately and scan it first.
3. Pause playback, tap **Choose backup** and check the matched and missing track counts. Save a backup of the destination before replacing its data.

Restore **replaces** playlists, favorites, settings and listening history. Missing tracks and their history are skipped. Music files, the current queue, folder permissions, search history and Bluetooth calibration stay outside the backup. The JSON files attached to GitHub releases are update metadata, not personal backups.

<p align="center">
  <a href="docs/screenshots/maintenance.png"><img src="docs/screenshots/maintenance.png" width="24%" alt="Missing tags listed with each track’s file path"></a>
  <a href="docs/screenshots/backup.png"><img src="docs/screenshots/backup.png" width="24%" alt="Manual backup and restore options"></a>
</p>

## Sound

**Settings → Sound** controls local playback. ReplayGain and the equalizer start off. You can also open Sound from **⋮** on the player.

| Control | How it works |
| --- | --- |
| **ReplayGain · Track** | Uses embedded gain tags to even out differences between songs in a mixed queue. |
| **ReplayGain · Album** | Applies album gain to preserve the intended differences between songs. Falls back to track gain if the album tag is missing. Files without gain tags keep their original level. |
| **Prevent clipping** | Uses available peak tags and limits peaks after EQ. Enabled by default. |
| **Equalizer** | Start with Flat, Bass, Vocals or Treble. Adjust 60 Hz, 230 Hz, 910 Hz, 3.6 kHz and 14 kHz by up to ±12 dB. Resetting EQ leaves ReplayGain unchanged. |

For live albums and continuous mixes, enable **Gapless playback** under **Settings → Playback**. For overlapping transitions, choose a **1–12 second crossfade**. Crossfade takes priority and your gapless preference returns when you turn it off.

<p align="center">
  <a href="docs/screenshots/player-landscape.png"><img src="docs/screenshots/player-landscape.png" width="49%" alt="Now playing with album artwork beside the controls"></a>
  <a href="docs/screenshots/artists-landscape.png"><img src="docs/screenshots/artists-landscape.png" width="49%" alt="Artist browser with tracks in the second pane"></a>
</p>

### Audio quality

Choose **⋮ → Track info** to see the file’s format, bitrate, sample rate, bit depth and channels. Jupiter reads these details when you open the dialog. It leaves out unavailable fields, including bit depth when the source doesn’t report it reliably.

<details>
<summary>View Track info for a sample WAV file</summary>

<p align="center">
  <a href="docs/screenshots/track-info.png"><img src="docs/screenshots/track-info.png" width="280" alt="Track info showing mono PCM audio at 128 kbps, 8000 Hz and 16 bit"></a>
</p>

</details>

### While listening

- **Find the artist.** Tap the artist name on the player. Long titles and artist names scroll when they run out of room.
- **Pick a stopping point.** Open **⋮ → Sleep timer** to stop at the end of a track or after a preset or custom interval of up to 24 hours. Tap the countdown to change it.
- **Keep your place.** Drag the timeline for a timestamp preview. Jupiter restores the queue, current track, position, shuffle and repeat after a restart, with playback paused.
- **Match the visuals.** The optional spectrum takes its colors from the artwork. Albums without covers get a consistent music-note cover per album in the app and notifications.
- **Fine-tune Bluetooth sync.** Enable visualization and play over Bluetooth. In **Settings → Bluetooth sync**, adjust the preview in 1 ms steps. Increase the offset if the picture leads the sound. Apply saves the correction for that device. Reset returns to automatic timing. This changes only the visuals.

Jupiter lowers the volume or pauses when another app takes audio focus. After headphones disconnect, playback stays paused until you press Play, even if Bluetooth reconnects.

## Google Cast

Install the **Cast** APK and connect the phone and receiver to the same trusted network. Open **Now playing → Cast**, review the disclosure, grant local network access if prompted and choose the receiver. Keep the phone connected while listening. Disconnecting returns playback to the phone paused.

The receiver fetches the original audio and artwork over **unencrypted local HTTP** using temporary URLs restricted to the selected receiver address. Format and seek support depend on the receiver and file provider. ReplayGain, EQ, gapless transitions, crossfade and visualization run locally on the phone. Jupiter uses Google Cast and does not implement Miracast.

Google Play services and internet access may be required. The [Google Cast SDK sends diagnostics to Google](https://developers.google.com/cast/docs/android_sender/data_disclosure). For fully offline use, choose the standard APK.

## Privacy

Jupiter has no sign-in, advertising or third-party analytics service. Automatic cloud backup is disabled. The Offline build excludes network permissions and Cast dependencies. Links in About open in an external app.

## Gallery

Captured in English on a **Pixel 9a** with the Android app and its Compose UI test build. Music screens use sample tracks and artwork. Select an image to view it at full resolution.

<p align="center">
  <a href="docs/screenshots/queue.png"><img src="docs/screenshots/queue.png" width="24%" alt="Dark queue with the current track selected"></a>
  <a href="docs/screenshots/queue-white.png"><img src="docs/screenshots/queue-white.png" width="24%" alt="Light queue with a white accent"></a>
  <a href="docs/screenshots/settings.png"><img src="docs/screenshots/settings.png" width="24%" alt="Settings overview"></a>
  <a href="docs/screenshots/appearance.png"><img src="docs/screenshots/appearance.png" width="24%" alt="Theme and accent preview"></a>
</p>

<details>
<summary>More screens · playback, library setup and landscape layouts</summary>

<p align="center">
  <a href="docs/screenshots/playback.png"><img src="docs/screenshots/playback.png" width="24%" alt="Crossfade duration and gapless settings"></a>
  <a href="docs/screenshots/scan.png"><img src="docs/screenshots/scan.png" width="24%" alt="Music library scan sources"></a>
  <a href="docs/screenshots/artists.png"><img src="docs/screenshots/artists.png" width="24%" alt="Artists with track counts"></a>
  <a href="docs/screenshots/about.png"><img src="docs/screenshots/about.png" width="24%" alt="About Jupiter showing the Offline edition"></a>
</p>

<p align="center">
  <a href="docs/screenshots/home-landscape.png"><img src="docs/screenshots/home-landscape.png" width="49%" alt="For you with a persistent player"></a>
  <a href="docs/screenshots/appearance-landscape.png"><img src="docs/screenshots/appearance-landscape.png" width="49%" alt="Theme previews in landscape"></a>
</p>

[About in landscape](docs/screenshots/about-landscape.png) · [All screenshots](docs/screenshots)

</details>

## Development

Jupiter uses Kotlin, Jetpack Compose, Media3, Room, Hilt, coroutines and Flow. The five modules separate Android startup, domain contracts, storage, audio and mobile UI.

| Module | Responsibility |
| --- | --- |
| [`:app`](app) | Android entry point, dependency wiring and edition-specific setup |
| [`:core`](core) | Shared contracts, queue policy and domain models |
| [`:data-local`](data-local) | MediaStore and selected-folder indexing, Room persistence |
| [`:playback`](playback) | Media3 service, audio processing, transitions and optional Cast sender |
| [`:ui-mobile`](ui-mobile) | Shared Compose design system, adaptive screens and feature ViewModels |

### Mobile UI

The [mobile UI packages](docs/architecture.md#mobile-ui-packages) share typography, spacing, motion and controls across portrait and landscape. Eight feature ViewModels share a single library snapshot and artwork cache. Search restores the query and rebuilds matches from the current catalog. Playback stays in the media service.

Open [ComponentPreviews.kt](ui-mobile/src/debug/java/com/yp/jupiter/ui/designsystem/ComponentPreviews.kt) in Android Studio with the debug variant selected to preview dark, large-text Ukrainian and wide layouts.

### Build locally

Use **JDK 21**, Android SDK **37** and the included Gradle wrapper. Set `ANDROID_HOME` or configure `sdk.dir` in `local.properties`. From the project root, run the following commands. On Windows, use `.\gradlew.bat` in place of `./gradlew`.

```sh
./gradlew :app:assembleDebug :app:assembleCastDebug
./gradlew :core:test testDebugUnitTest lintDebug
```

Debug builds use a different signing key from published APKs. Use a test device or an isolated application ID to keep an existing installation intact.

<details>
<summary>Device tests, audio validation and releases</summary>

Run connected tests on an unlocked device. The isolated app test uses a separate application ID and sample files to protect the installed library.

```sh
./gradlew :data-local:connectedDebugAndroidTest :ui-mobile:connectedDebugAndroidTest :playback:connectedDebugAndroidTest --no-parallel
./gradlew -PjupiterIsolatedTest :app:connectedDebugAndroidTest
./gradlew -PjupiterIsolatedTest -Pandroid.testInstrumentationRunnerArguments.jupiterLibrary=8001 :app:connectedDebugAndroidTest
```

Run the Cast server tests on Linux or macOS with `./gradlew :playback:testCastDebugUnitTest --tests "*CastMediaServerTest"`. The tests use loopback sockets and do not need a receiver. See [audio validation](docs/audio-validation.md) for the distinction between decoded audio measurements and listening tests.

[Android CI](.github/workflows/android.yml) checks both editions. The [release workflow](.github/workflows/release.yml) derives the version from a Git tag and publishes signed APKs and checksums. Stable tags use `vMAJOR.MINOR.PATCH`. Tags ending in `.qa.N` or `.dev.N` produce prereleases.

</details>

[Product guide](docs/product.md) · [Architecture](docs/architecture.md) · [Decisions](docs/decisions.md) · [Coverage](docs/mvp-coverage.md) · [Release history](https://github.com/pasternak2048/yuriipasternak-jupiter/releases)

---

<p align="center">Created by <strong>Yurii Pasternak</strong></p>
