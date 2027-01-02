<p align="center">
  <img src="docs/launcher.png" width="108" alt="Jupiter and its four moons">
</p>

<h1 align="center">Jupiter</h1>

<p align="center"><strong>A local music player for Android. Browse your folders, build a queue and pick up where you left off.</strong></p>
<p align="center">Android 10+ &nbsp;·&nbsp; English &amp; Ukrainian &nbsp;·&nbsp; No ads or accounts</p>

<p align="center">
  <a href="https://github.com/pasternak2048/yuriipasternak-jupiter/releases/latest"><img alt="Download the latest release" src="https://img.shields.io/github/v/release/pasternak2048/yuriipasternak-jupiter?label=Download&amp;style=flat-square&amp;color=285c51"></a>
  <a href="https://github.com/pasternak2048/yuriipasternak-jupiter/actions/workflows/android.yml"><img alt="Android build status" src="https://github.com/pasternak2048/yuriipasternak-jupiter/actions/workflows/android.yml/badge.svg?branch=main"></a>
</p>

<p align="center">
  <a href="#install">Install</a> &nbsp;·&nbsp;
  <a href="#music-library">Library</a> &nbsp;·&nbsp;
  <a href="#now-playing">Now playing</a> &nbsp;·&nbsp;
  <a href="#collection">Collection</a> &nbsp;·&nbsp;
  <a href="#sound">Sound</a> &nbsp;·&nbsp;
  <a href="#listening-statistics">Statistics</a> &nbsp;·&nbsp;
  <a href="#jupiter-challenges">Challenges</a> &nbsp;·&nbsp;
  <a href="#appearance">Appearance</a> &nbsp;·&nbsp;
  <a href="#google-cast">Google Cast</a> &nbsp;·&nbsp;
  <a href="#development">Development</a>
</p>

<a name="screenshots"></a>
<p align="center">
  <a href="docs/screenshots/portrait/dark/home.png"><img src="docs/screenshots/portrait/dark/home.png" width="31%" align="middle" alt="For you"></a>
  <a href="docs/screenshots/portrait/dark/player.png"><img src="docs/screenshots/portrait/dark/player.png" width="31%" align="middle" alt="Now playing with live spectrum"></a>
  <a href="docs/screenshots/portrait/dark/collection.png"><img src="docs/screenshots/portrait/dark/collection.png" width="31%" align="middle" alt="Collection"></a>
  <br>
  <sub>For you · Now playing with live spectrum · Collection</sub>
</p>

**Jupiter Offline has no internet permission.** Your library, playlists and listening history stay on your device. Choose the separate [Google Cast edition](#google-cast) to play music on a compatible TV or speaker.

The screenshots show Jupiter v0.6.3 on a Pixel 9a with sample music. Select any image to open it at full resolution.

<details>
<summary>View For you and Collection in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/dark/home.png"><img src="docs/screenshots/landscape/dark/home.png" width="48%" align="middle" alt="For you in landscape"></a>
  <a href="docs/screenshots/landscape/dark/collection.png"><img src="docs/screenshots/landscape/dark/collection.png" width="48%" align="middle" alt="Collection in landscape"></a>
  <br>
  <sub>For you · Collection</sub>
</p>

</details>

## Install

[**Download a signed APK from GitHub Releases**](https://github.com/pasternak2048/yuriipasternak-jupiter/releases/latest)

| Choose | Release asset | Best for |
| --- | --- | --- |
| **Offline** | `Jupiter-v<version>.apk` | Listening on your phone, wired headphones or Bluetooth devices. No telemetry or Cast SDK. |
| **Google Cast** | `Jupiter-Cast-v<version>.apk` | The same local player plus streaming to a Cast receiver. Includes Google SDK diagnostics. |

Both editions appear as **Jupiter** and can coexist. Each has its own library and settings. Check **Settings → About Jupiter** before updating, then install the APK for that same edition. The JSON files in a release contain update metadata and SHA-256 checksums.

**Play your first track**

1. Put your music in Android’s **Music** folder, or leave it where it is and choose **Add folder** in **Settings → Music library**.
2. Grant access and tap **Scan library**. Jupiter checks Music and its subfolders by default. Recordings and Podcasts outside Music stay out unless you add them.
3. Open **Library**, choose a track and tap the mini-player to expand it. Swipe sideways on the cover to change tracks.

Run another scan after adding, moving or deleting files. Jupiter updates the index incrementally and distinguishes a missing file from a temporarily unavailable source.

<p align="center">
  <a href="docs/screenshots/portrait/light/scan.png"><img src="docs/screenshots/portrait/light/scan.png" width="34%" align="middle" alt="Choose music folders"></a>
  <a href="docs/screenshots/portrait/light/scanning.png"><img src="docs/screenshots/portrait/light/scanning.png" width="34%" align="middle" alt="Follow scan progress"></a>
  <br>
  <sub>Choose music folders · Follow scan progress</sub>
</p>

## Music library

Open **Library** to browse albums, artists, tracks, genres or folders. Sort tracks by title, artist, date added, duration, plays or year. Drag along the right edge to jump through long lists.

<p align="center">
  <a href="docs/screenshots/portrait/light/albums.png"><img src="docs/screenshots/portrait/light/albums.png" width="31%" align="middle" alt="Albums"></a>
  <a href="docs/screenshots/portrait/light/artists.png"><img src="docs/screenshots/portrait/light/artists.png" width="31%" align="middle" alt="Artists"></a>
  <a href="docs/screenshots/portrait/light/library.png"><img src="docs/screenshots/portrait/light/library.png" width="31%" align="middle" alt="Tracks"></a>
  <br>
  <sub>Albums · Artists · Tracks</sub>
</p>

**Prefer folders?** Open a folder to play its tracks in filename order. Pin folders you use often, or turn one into a playlist and choose whether to include subfolders.

<details>
<summary>View artist browser and track list in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/light/artists.png"><img src="docs/screenshots/landscape/light/artists.png" width="48%" align="middle" alt="Artist browser in landscape"></a>
  <a href="docs/screenshots/landscape/light/library.png"><img src="docs/screenshots/landscape/light/library.png" width="48%" align="middle" alt="Track list in landscape"></a>
  <br>
  <sub>Artist browser · Track list</sub>
</p>

</details>

## Search

Find tracks, artists, albums, folders and genres in one search. Tap the search field to revisit your last ten searches. Tap a term to run it again. Remove individual entries or clear the list.

<p align="center">
  <a href="docs/screenshots/portrait/light/search.png"><img src="docs/screenshots/portrait/light/search.png" width="34%" align="middle" alt="Grouped results"></a>
  <a href="docs/screenshots/portrait/light/history.png"><img src="docs/screenshots/portrait/light/history.png" width="34%" align="middle" alt="Recent searches"></a>
  <br>
  <sub>Grouped results · Recent searches</sub>
</p>

<details>
<summary>View search results and recent searches in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/light/search.png"><img src="docs/screenshots/landscape/light/search.png" width="48%" align="middle" alt="Search results in landscape"></a>
  <a href="docs/screenshots/landscape/light/history.png"><img src="docs/screenshots/landscape/light/history.png" width="48%" align="middle" alt="Recent searches in landscape"></a>
  <br>
  <sub>Search results · Recent searches</sub>
</p>

</details>

## Now playing

Tap the mini-player to open **Now playing**. Swipe the artwork to change tracks, drag the timeline to preview a timestamp or tap the artist to browse their music. The optional spectrum uses colors from the cover. Albums without artwork get a music-note cover.

<p align="center">
  <a href="docs/screenshots/portrait/dark/disabled.png"><img src="docs/screenshots/portrait/dark/disabled.png" width="30%" align="middle" alt="Player with spectrum off"></a>
  <a href="docs/screenshots/portrait/dark/queue.png"><img src="docs/screenshots/portrait/dark/queue.png" width="30%" align="middle" alt="Queue and current track"></a>
  <a href="docs/screenshots/portrait/dark/timer.png"><img src="docs/screenshots/portrait/dark/timer.png" width="33%" align="middle" alt="Sleep timer"></a>
  <br>
  <sub>Player with spectrum off · Queue and current track · Sleep timer</sub>
</p>

**Plan the next track.** Open **⋮** beside a song to play it next or append it. In **Queue**, drag to reorder tracks or swipe to remove one. Tap **Undo** to bring it back.

**Choose when to stop.** Open **⋮ → Sleep timer** to stop at the end of a track or after a preset or custom interval of up to 24 hours. Tap the countdown to change it. After a restart, Jupiter restores the queue, position, shuffle and repeat with playback paused.

<details>
<summary>View player and queue in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/dark/player.png"><img src="docs/screenshots/landscape/dark/player.png" width="48%" align="middle" alt="Player in landscape"></a>
  <a href="docs/screenshots/landscape/dark/queue.png"><img src="docs/screenshots/landscape/dark/queue.png" width="48%" align="middle" alt="Queue in landscape"></a>
  <br>
  <sub>Player · Queue</sub>
</p>

</details>

## Collection

Save favorites, select multiple tracks for a playlist or drag songs into a new order. You can duplicate a playlist and undo a removal. Playlist edits leave the audio files untouched.

<p align="center">
  <a href="docs/screenshots/portrait/light/collection.png"><img src="docs/screenshots/portrait/light/collection.png" width="31%" align="middle" alt="Smart and custom playlists"></a>
  <a href="docs/screenshots/portrait/light/favorites.png"><img src="docs/screenshots/portrait/light/favorites.png" width="31%" align="middle" alt="Favorites"></a>
  <a href="docs/screenshots/portrait/light/playlist.png"><img src="docs/screenshots/portrait/light/playlist.png" width="31%" align="middle" alt="Reorder a playlist"></a>
  <br>
  <sub>Smart and custom playlists · Favorites · Reorder a playlist</sub>
</p>

**Save the queue.** Choose **Queue → ⋮ → Save queue as playlist** to keep the first occurrence of each track in playback order.

<details>
<summary>View favorites and playlist editor in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/light/favorites.png"><img src="docs/screenshots/landscape/light/favorites.png" width="48%" align="middle" alt="Favorites in landscape"></a>
  <a href="docs/screenshots/landscape/light/playlist.png"><img src="docs/screenshots/landscape/light/playlist.png" width="48%" align="middle" alt="Playlist editor in landscape"></a>
  <br>
  <sub>Favorites · Playlist editor</sub>
</p>

</details>

**Smart playlists**

Open **Collection** for four playlists that update as you scan and listen.

| Playlist | What’s inside |
| --- | --- |
| **New tracks** | The 50 most recently added tracks. |
| **On repeat** | Tracks ranked by play count. |
| **Forgotten** | Tracks you last started at least 30 days ago, oldest first. |
| **Never played** | Tracks you haven’t started yet. |

**Exchange playlists with other players**

In **Collection → Import**, choose an M3U or M3U8 file. Review the matched and skipped counts, edit the name and confirm. Jupiter keeps the first occurrence of each matched track in file order. Scan your music first so Jupiter can find it.

Use **Playlist → ⋮ → Export** to save a UTF-8 playlist through Android’s file picker. The file contains paths and track details. Copy the music separately if you move to another device.

## Lyrics and tags

Open **Player → ⋮ → Lyrics** to follow a song. Tap a timed line to seek or use **Current line** to return to playback. The clock shifts lyrics by up to five seconds in 50 ms steps.

<p align="center">
  <a href="docs/screenshots/portrait/light/lyrics.png"><img src="docs/screenshots/portrait/light/lyrics.png" width="33%" align="middle" alt="Synchronized lyrics"></a>
  <a href="docs/screenshots/portrait/light/tags.png"><img src="docs/screenshots/portrait/light/tags.png" width="37%" align="middle" alt="Edit tags and artwork"></a>
  <br>
  <sub>Synchronized lyrics · Edit tags and artwork</sub>
</p>

Jupiter looks for a matching file such as `Afterglow.lrc` beside `Afterglow.mp3`, then checks embedded lyrics. If Android hides the file, pick it manually. Jupiter saves a private copy for that track. Plain lyrics work too.

**Fix a track.** Pause the song and choose **Track → ⋮ → Edit tags**. Change the title, artist, album, album artist, genre, year, track or disc number. Preview, replace or remove the cover.

> **Saving edits changes the music file.** Android may ask for write access. Jupiter keeps a full copy of the first original for **Restore original**. These copies use device storage and disappear if you clear app data or uninstall. Keep a separate backup of your music.

<details>
<summary>View timed lyrics in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/light/lyrics.png"><img src="docs/screenshots/landscape/light/lyrics.png" width="76%" align="middle" alt="Timed lyrics in landscape"></a>
  <br>
  <sub>Timed lyrics</sub>
</p>

</details>

## Sound

Open **Settings → Sound** or use **⋮ → Sound** in the player. ReplayGain and the equalizer start off. For continuous albums, enable **Gapless playback** in **Settings → Playback**. A 1–12 second crossfade takes priority while enabled.

<p align="center">
  <a href="docs/screenshots/portrait/dark/sound.png"><img src="docs/screenshots/portrait/dark/sound.png" width="30%" align="middle" alt="ReplayGain and five-band EQ"></a>
  <a href="docs/screenshots/portrait/dark/playback.png"><img src="docs/screenshots/portrait/dark/playback.png" width="30%" align="middle" alt="Crossfade and gapless playback"></a>
  <a href="docs/screenshots/portrait/dark/track-info.png"><img src="docs/screenshots/portrait/dark/track-info.png" width="33%" align="middle" alt="Track info"></a>
  <br>
  <sub>ReplayGain and five-band EQ · Crossfade and gapless playback · Track info</sub>
</p>

| Control | How it works |
| --- | --- |
| **ReplayGain · Track** | Uses embedded gain tags to even out differences between songs in a mixed queue. |
| **ReplayGain · Album** | Applies album gain to preserve the intended differences between songs. Falls back to track gain if the album tag is missing. Files without gain tags keep their original level. |
| **Prevent clipping** | Uses available peak tags and limits peaks after EQ. Enabled by default. |
| **Equalizer** | Start with Flat, Bass, Vocals or Treble. Adjust 60 Hz, 230 Hz, 910 Hz, 3.6 kHz and 14 kHz by up to ±12 dB. Resetting EQ leaves ReplayGain unchanged. |

Choose **⋮ → Track info** to see the file’s format, bitrate, sample rate, bit depth and channels. Jupiter reads these details when you open the dialog. It leaves out unavailable fields, including bit depth when the source doesn’t report it reliably.

**Fine-tune Bluetooth sync.** Enable visualization and play over Bluetooth. In **Settings → Bluetooth sync**, adjust the preview in 1 ms steps. Increase the offset if the picture leads the sound. Apply saves the correction for that device. Reset returns to automatic timing. This changes only the visuals.

Jupiter lowers the volume or pauses when another app takes audio focus. After headphones disconnect, playback stays paused until you press Play, even if Bluetooth reconnects.

<details>
<summary>View equalizer and playback settings in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/dark/sound.png"><img src="docs/screenshots/landscape/dark/sound.png" width="48%" align="middle" alt="Equalizer in landscape"></a>
  <a href="docs/screenshots/landscape/dark/playback.png"><img src="docs/screenshots/landscape/dark/playback.png" width="48%" align="middle" alt="Playback settings in landscape"></a>
  <br>
  <sub>Equalizer · Playback settings</sub>
</p>

</details>

## Listening statistics

Open the chart in **For you**. Select today, this week, this month, this year or all time. The period stays selected as you switch between **Overview** and **Rankings**.

<p align="center">
  <a href="docs/screenshots/portrait/dark/statistics.png"><img src="docs/screenshots/portrait/dark/statistics.png" width="34%" align="middle" alt="Listening activity and streaks"></a>
  <a href="docs/screenshots/portrait/dark/rankings.png"><img src="docs/screenshots/portrait/dark/rankings.png" width="34%" align="middle" alt="Top tracks and artists"></a>
  <br>
  <sub>Listening activity and streaks · Top tracks and artists</sub>
</p>

- **Overview** shows listening time, plays, unique tracks and streaks. Switch from activity to the listening clock to find your busiest hours. Personal records highlight your longest listening day and most-played track for the period.
- **Rankings** lists top tracks, artists and albums by plays. Genre bars show the share of listening time. Tap a track to play the ranking, or open an artist, album or genre in your library.

A play counts after **30 seconds or half the track**, whichever comes first. Repeats count toward plays, but each qualifying track counts once toward unique tracks. Time is grouped by the local hour when playback began.

<details>
<summary>View Overview and Rankings in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/dark/statistics.png"><img src="docs/screenshots/landscape/dark/statistics.png" width="48%" align="middle" alt="Overview in landscape"></a>
  <a href="docs/screenshots/landscape/dark/rankings.png"><img src="docs/screenshots/landscape/dark/rankings.png" width="48%" align="middle" alt="Rankings in landscape"></a>
  <br>
  <sub>Overview · Rankings</sub>
</p>

</details>

## Jupiter Challenges

Looking for something to play? Tap the trophy on **For You** or **Listening statistics** and enable **Listening challenges**. Jupiter picks goals from your own library. As you add music, new artists, albums, genres and years become eligible for future draws.

<p align="center">
  <a href="docs/screenshots/portrait/dark/challenges.png"><img src="docs/screenshots/portrait/dark/challenges.png" width="31%" align="middle" alt="Daily goals"></a>
  <a href="docs/screenshots/portrait/dark/weekly.png"><img src="docs/screenshots/portrait/dark/weekly.png" width="31%" align="middle" alt="Weekly goals"></a>
  <a href="docs/screenshots/portrait/dark/achievements.png"><img src="docs/screenshots/portrait/dark/achievements.png" width="31%" align="middle" alt="Lifetime achievements"></a>
  <br>
  <sub>Daily goals · Weekly goals · Lifetime achievements</sub>
</p>

| Collection | How it works | Try this |
| --- | --- | --- |
| Daily | Up to three goals each day from 60 templates | **First Contact** · Listen to a track you’ve never played. |
| Weekly | Up to three goals each week from 60 templates | **Artist Marathon** · Spend two hours with a featured artist. |
| Lifetime | All 60 milestones progress together | **Full Moon** · Listen to every track in your library. |

Complete one goal to keep that day’s or week’s streak going. Tap the history icon to revisit completed challenges. Everything runs offline, and participation is optional.

[Browse all 180 challenges](docs/challenge-catalog.md) · [How progress and streaks work](docs/challenges.md)

<details>
<summary>View daily goals and lifetime achievements in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/dark/challenges.png"><img src="docs/screenshots/landscape/dark/challenges.png" width="48%" align="middle" alt="Daily goals in landscape"></a>
  <a href="docs/screenshots/landscape/dark/achievements.png"><img src="docs/screenshots/landscape/dark/achievements.png" width="48%" align="middle" alt="Lifetime achievements in landscape"></a>
  <br>
  <sub>Daily goals · Lifetime achievements</sub>
</p>

</details>

## Home screen widgets

Long-press an empty area of the home screen, open **Widgets** and choose **Jupiter**. Drag the resize handles to change layouts. Tap the artwork or title to open the app.

<p align="center">
  <a href="docs/screenshots/widgets/large.png"><img src="docs/screenshots/widgets/large.png" width="58%" align="middle" alt="Large widget with elapsed time and playback controls"></a>
  <br>
  <sub>Large widget with elapsed time and playback controls</sub>
</p>

<p align="center">
  <a href="docs/screenshots/widgets/compact.png"><img src="docs/screenshots/widgets/compact.png" width="30%" align="middle" alt="Compact"></a>
  <a href="docs/screenshots/widgets/wide.png"><img src="docs/screenshots/widgets/wide.png" width="54%" align="middle" alt="Wide"></a>
  <br>
  <sub>Compact · Wide</sub>
</p>

| Layout | Controls |
| --- | --- |
| **Compact** | Cover, title, artist and play/pause |
| **Wide** | Adds previous, next, a progress bar and a favorite button when space permits |
| **Large · 4×2** | Full playback controls, favorite, elapsed time and time remaining |

Each widget controls the edition it belongs to. If Jupiter is closed, tap play to resume your saved queue. Adding a widget never starts music automatically.

## Appearance

Choose **Settings → Appearance** to follow the system theme or pick light or dark. Try a preset accent or choose your own color. The mini-player preview shows how it will look before you return to your music.

<p align="center">
  <a href="docs/screenshots/portrait/dark/appearance.png"><img src="docs/screenshots/portrait/dark/appearance.png" width="34%" align="middle" alt="Dark theme"></a>
  <a href="docs/screenshots/portrait/light/appearance.png"><img src="docs/screenshots/portrait/light/appearance.png" width="34%" align="middle" alt="Light theme"></a>
  <br>
  <sub>Dark theme · Light theme</sub>
</p>

<details>
<summary>Compare both themes in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/dark/appearance.png"><img src="docs/screenshots/landscape/dark/appearance.png" width="48%" align="middle" alt="Dark appearance in landscape"></a>
  <a href="docs/screenshots/landscape/light/appearance.png"><img src="docs/screenshots/landscape/light/appearance.png" width="48%" align="middle" alt="Light appearance in landscape"></a>
  <br>
  <sub>Dark appearance · Light appearance</sub>
</p>

</details>

## Library maintenance

Open **Settings → Library maintenance** to compare possible duplicates or find missing titles, artists, albums, genres, years and track numbers. Matching audio samples suggest possible copies. Compare the paths and track details before changing any files. Jupiter never merges or deletes music during review.

**Upgrading from an earlier version?** Rescan once to check existing tracks for year and title tags. Tracks without a year sort last in either direction.

<p align="center">
  <a href="docs/screenshots/portrait/light/duplicates.png"><img src="docs/screenshots/portrait/light/duplicates.png" width="34%" align="middle" alt="Compare possible duplicates"></a>
  <a href="docs/screenshots/portrait/light/maintenance.png"><img src="docs/screenshots/portrait/light/maintenance.png" width="34%" align="middle" alt="Find missing tags"></a>
  <br>
  <sub>Compare possible duplicates · Find missing tags</sub>
</p>

<details>
<summary>View possible duplicates and missing tags in landscape</summary>

<p align="center">
  <a href="docs/screenshots/landscape/light/duplicates.png"><img src="docs/screenshots/landscape/light/duplicates.png" width="48%" align="middle" alt="Possible duplicates in landscape"></a>
  <a href="docs/screenshots/landscape/light/maintenance.png"><img src="docs/screenshots/landscape/light/maintenance.png" width="48%" align="middle" alt="Missing tags in landscape"></a>
  <br>
  <sub>Possible duplicates · Missing tags</sub>
</p>

</details>

## Backup and restore

Jupiter reads both v1 and v2 backups. New v2 backups include additional listening details. Challenge assignments, streaks and awards stay on the device.

1. Open **Settings → Backup & restore → Create backup**. Choose a private location for the **unencrypted JSON file**.
2. On the destination device or edition, copy your music separately and scan it first.
3. Pause playback, tap **Choose backup** and check the matched and missing track counts. Save a backup of the destination before replacing its data.

Restore **replaces** playlists, favorites, settings and listening history. Missing tracks and their history are skipped. Music files, the current queue, folder permissions, search history and Bluetooth calibration stay outside the backup. The JSON files attached to GitHub releases are update metadata, not personal backups.

<p align="center">
  <a href="docs/screenshots/portrait/light/backup.png"><img src="docs/screenshots/portrait/light/backup.png" width="32%" align="middle" alt="Create or choose a backup"></a>
  <a href="docs/screenshots/portrait/light/restore.png"><img src="docs/screenshots/portrait/light/restore.png" width="42%" align="middle" alt="Review matches before replacing data"></a>
  <br>
  <sub>Create or choose a backup · Review matches before replacing data</sub>
</p>

## Google Cast

Install the **Cast** APK and connect the phone and receiver to the same trusted network. Open **Now playing → Cast**, review the disclosure, grant local network access if prompted and choose the receiver. Keep the phone connected while listening. Disconnecting returns playback to the phone paused.

<p align="center">
  <a href="docs/screenshots/portrait/dark/cast-player.png"><img src="docs/screenshots/portrait/dark/cast-player.png" width="32%" align="middle" alt="Cast button in Now playing"></a>
  <a href="docs/screenshots/portrait/dark/cast-notice.png"><img src="docs/screenshots/portrait/dark/cast-notice.png" width="47%" align="middle" alt="Connection notice before device selection"></a>
  <br>
  <sub>Cast button in Now playing · Connection notice before device selection</sub>
</p>

The receiver fetches the original audio and artwork over **unencrypted local HTTP** using temporary URLs restricted to the selected receiver address. Format and seek support depend on the receiver and file provider. ReplayGain, EQ, gapless transitions, crossfade and visualization run locally on the phone. Jupiter uses Google Cast and does not implement Miracast.

Google Play services and internet access may be required. The [Google Cast SDK sends diagnostics to Google](https://developers.google.com/cast/docs/android_sender/data_disclosure). For fully offline use, choose the standard APK.

## About Jupiter

Open **Settings → About Jupiter** to check the edition and version, view licenses or visit the project. Tap the planet to replay the motion of the four moons.

<p align="center">
  <a href="docs/screenshots/portrait/dark/about.png"><img src="docs/screenshots/portrait/dark/about.png" width="34%" align="middle" alt="Offline edition in dark mode"></a>
  <a href="docs/screenshots/portrait/light/about.png"><img src="docs/screenshots/portrait/light/about.png" width="34%" align="middle" alt="Offline edition in light mode"></a>
  <br>
  <sub>Offline edition in dark mode · Offline edition in light mode</sub>
</p>

<details>
<summary>View the Google Cast edition and landscape layout</summary>

<p align="center">
  <a href="docs/screenshots/portrait/dark/cast-about.png"><img src="docs/screenshots/portrait/dark/cast-about.png" width="30%" align="middle" alt="Google Cast edition"></a>
  <br>
  <sub>Google Cast edition</sub>
</p>

<p align="center">
  <a href="docs/screenshots/landscape/dark/about.png"><img src="docs/screenshots/landscape/dark/about.png" width="76%" align="middle" alt="About Jupiter in landscape"></a>
  <br>
  <sub>About Jupiter</sub>
</p>

</details>

## Privacy

Jupiter has no sign-in, advertising or third-party analytics service. Automatic cloud backup is disabled. The Offline build excludes network permissions and Cast dependencies. Links in About open in an external app.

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
