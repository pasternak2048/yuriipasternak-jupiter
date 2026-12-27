<p align="center"><img src="docs/launcher.png" width="96" height="96" alt="Jupiter Orbit app icon"></p>
<h1 align="center">Jupiter</h1>
<p align="center">An offline Android music player for the files you own.</p>
<p align="center">
  <a href="https://github.com/pasternak2048/yuriipasternak-jupiter/releases/latest"><strong>Choose your APK</strong></a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#development">Development</a>
</p>

**Android 10+** · English and Ukrainian · No Jupiter account or ads

## Quick start

| Edition | Signed APK | Playback and privacy |
|---|---|---|
| **Offline** | `Jupiter-v0.2.10.apk` | Updates existing installs. No network permission, Cast SDK or telemetry. |
| **Google Cast** | `Jupiter-Cast-v0.2.10.apk` | Local playback plus streaming to a Cast receiver. Google Cast sends diagnostics to Google. |

Both appear as **Jupiter** and can coexist. Check **Settings → About Jupiter** for the edition and version. Each edition has its own library, playlists and settings.

1. Download your preferred APK from [Releases](https://github.com/pasternak2048/yuriipasternak-jupiter/releases/latest) and open it on your phone.
2. Open **Settings → Scan library**. Grant audio access to scan `Music/` and its subfolders, or choose **Add folder** for other locations.
3. Tap **Scan library**. When the scan finishes, open **Library → Tracks** or browse **Folders** to play songs in filename order.

Scans run only when you start them. Pull down in **Library** to rescan after adding, moving or removing files. Recordings and podcasts outside your selected locations stay out of the library.

## Screenshots

### Home, player and library

<p align="center">
  <img src="docs/screenshots/home.png" width="24%" alt="For you with playback controls, Jump back in and Recently added">
  <img src="docs/screenshots/player.png" width="24%" alt="Now playing with Orbit artwork and a matching particle spectrum">
  <img src="docs/screenshots/library.png" width="24%" alt="Light theme showing the local music library and mini-player">
  <img src="docs/screenshots/queue.png" width="24%" alt="Playback queue with the current track highlighted">
</p>

<details>
<summary>Albums, artists, white-accent Queue and About</summary>

<p align="center">
  <img src="docs/screenshots/albums.png" width="24%" alt="Album grid with cover artwork">
  <img src="docs/screenshots/artists.png" width="24%" alt="Artists with track counts">
  <img src="docs/screenshots/queue-white.png" width="24%" alt="Light Queue with a contrasting current row and white accent">
  <img src="docs/screenshots/about.png" width="24%" alt="About Jupiter with version, author and offline license notices">
</p>
</details>

### Landscape

<p align="center">
  <img src="docs/screenshots/home-landscape.png" width="49%" alt="Home with playback on the left and listening history on the right">
  <img src="docs/screenshots/player-landscape.png" width="49%" alt="Album cover alongside playback controls and the spectrum">
  <img src="docs/screenshots/artists-landscape.png" width="49%" alt="Artist list and tracks side by side">
  <img src="docs/screenshots/queue-landscape.png" width="49%" alt="Playback controls alongside the queue and drag handles">
  <img src="docs/screenshots/about-landscape.png" width="49%" alt="About Jupiter with Orbit artwork, version and project links">
  <img src="docs/screenshots/appearance-landscape.png" width="49%" alt="Settings categories beside the appearance controls">
</p>

### Settings and scanning

<p align="center">
  <img src="docs/screenshots/settings.png" width="24%" alt="Settings overview with playback and appearance summaries and a visualization switch">
  <img src="docs/screenshots/playback.png" width="24%" alt="Playback settings with crossfade duration and gapless playback">
  <img src="docs/screenshots/appearance.png" width="24%" alt="Appearance with system, light and dark modes and an accent preview">
  <img src="docs/screenshots/scan.png" width="24%" alt="Scan the Music folder and choose additional folders">
</p>

*Captured on a Pixel 9a in English using sample tracks and original artwork.*

## Listening with Jupiter

### New in v0.2.10

The optional [Google Cast edition](#optional-jupiter-cast-build) streams music and artwork from your phone to a compatible TV. The player retries a stalled load once after 12 seconds. Disconnecting returns playback to the phone paused.

### Track menu

Tap **⋮** beside a track to see its artwork, title and artist. A filled heart marks a favorite. Choose **Play next** to hear the track after the current song, or add it to the end of the queue. You can also add it to a playlist or view track details.

### Performance updates in v0.2.2

- **For You** — The mini-player slides into view without resizing the feed on every animation frame.
- **Library and search** — Recently viewed covers stay in a bounded memory cache. Search reuses track names and artists as you type.
- **Large queues** — Jupiter prepares queue entries in the background and saves a multi-track selection in one operation.
- **Now playing** — Playback position updates refresh the seek control independently of the artwork and transport controls.

### Library and queue controls

- **Find music faster.** Search the current Library category and save a different sort order for each one. Drag the letter indicator to jump through long lists. Tap a folder breadcrumb to go back up.
- **Play several tracks together.** Long-press a track in Library, select more, then play the selection or append it to the queue.
- **Edit the queue.** Drag a handle to reorder, or tap it for accessible actions. Swipe left to remove a track and tap **Undo** to put that exact entry back. Use the overflow menu to clear the queue after confirmation.
- **Keep your place.** Queue follows playback until you browse away. Tap **Return to current track** to resume following. The active row stays distinct even with a white accent.
- **Seek precisely.** Drag the seek bar to preview the timestamp above the seek thumb. The artwork stays in place when a title wraps.

### Browse and play

| Feature | What you can do |
| --- | --- |
| For you | Use **Shuffle all** before starting playback. Browse **Jump back in**, open albums in **Recently added**, or find your most-played tracks in **On repeat**. |
| Library and search | Browse artists, albums, genres and nested folders. Search by track or artist. |
| Collection | Save favorites and build playlists. |
| Queue | Play a track next, append it, move it up or remove it. The queue opens around the current track. |
| Playback | Swipe left or right on the mini-player or cover to change tracks. Swipe up on the mini-player to expand it, or down on the cover to return. After a restart, Jupiter restores your queue and position paused. |
| Orbit | Tracks without embedded artwork get a planet cover with album-specific colors, including in media notifications. |

### Customize playback and appearance

- **Settings → Playback** — Choose gapless playback or a 1–12 second crossfade. Crossfade takes priority when both are enabled. [Audio validation](docs/audio-validation.md) is ongoing across formats and output devices.
- **Settings → Visualization** — Toggle a particle spectrum that follows eight frequency bands and uses colors from the cover. It reads decoded audio without microphone access.
- **Settings → Appearance** — Follow the system theme or choose light or dark. Preview accent colors, fine-tune a custom color with the picker, HEX or RGB, or reset appearance without changing playback.
- **Settings → Language** — Choose English, Ukrainian or the system default.
- **Settings → About Jupiter** — Tap the version to copy build information. Read license notices offline or open the GitHub project and release notes in your browser.

## Privacy

The standard Jupiter build plays local files without internet access. Your library, playlists, listening history and playback state stay on the device. Automatic cloud backup is disabled. The GitHub link in About opens externally.

### Optional Jupiter Cast build

To build locally, run `./gradlew :app:installCastDebug` or `./gradlew :app:assembleCastRelease`.

1. Connect the phone and a Google Cast receiver such as Google TV Streamer to the same trusted home network. Scan Music in Jupiter Cast.
2. Open the player, tap **Cast**, accept the disclosure and allow local network access on Android 17+. Select the TV.
3. Keep the phone on the network. Use Jupiter to manage the queue, seek or pause. Disconnect through the Cast dialog. Playback returns to the phone paused.

The receiver fetches audio and artwork over **unencrypted local HTTP**. Access is limited to the selected receiver address and temporary per-track URLs. Google Play services and internet connectivity may be required. The [Cast SDK sends diagnostics to Google](https://developers.google.com/cast/docs/android_sender/data_disclosure). Use the standard app if you need fully offline playback.

To use Jupiter branding, register a [Styled Media Receiver](https://developers.google.com/cast/docs/registration) named Jupiter. Set its application ID in the GitHub Actions repository variable `JUPITER_CAST_RECEIVER_ID` or use `-PjupiterCastReceiverId=YOUR_ID` locally. Test on a registered device before publishing the receiver. An empty ID uses Google’s Default Media Receiver.

The TV decodes the original file. Format and seek support depend on the receiver and file provider. Gapless playback, crossfade and the spectrum display are local-only. Miracast is not included.

## Development

Jupiter uses Kotlin, Jetpack Compose, Room, Hilt and Media3. See the [architecture](docs/architecture.md), [product scope](docs/product.md), [design](docs/design/DESIGN.md) and [implementation record](tasks/implementation.md).

### Build and test

Use Android Studio’s bundled JDK, the Android SDK with platform 37 and the checked-in Gradle wrapper. Set `ANDROID_HOME` or create a local `local.properties` with `sdk.dir`. Run from the repository root in PowerShell.

```powershell
.\gradlew.bat :app:assembleDebug :core:test testDebugUnitTest lintDebug
.\gradlew.bat :data-local:connectedDebugAndroidTest :ui-mobile:connectedDebugAndroidTest :playback:connectedDebugAndroidTest --no-parallel
.\gradlew.bat -PjupiterIsolatedTest :app:connectedDebugAndroidTest
.\gradlew.bat -PjupiterIsolatedTest "-Pandroid.testInstrumentationRunnerArguments.jupiterLibrary=8001" :app:connectedDebugAndroidTest
```

Run the Cast server tests on Linux or macOS with `./gradlew :playback:testCastDebugUnitTest --tests "*CastMediaServerTest"`. They use loopback sockets to check seeking, receiver access, URL expiry and shutdown. No phone or TV is required.

The connected tests need an unlocked Android device. The app test uses the same app with an isolated debug application ID so Gradle can remove it without disturbing an installed Jupiter library. Always include `-PjupiterIsolatedTest` for this test. Its document provider serves two silent WAV files. Default playback tests mute their own outputs. [Audio validation](docs/audio-validation.md) distinguishes decoded signal checks from calibrated route measurements.

Run `.\gradlew.bat :app:installDebug` to install the regular debug build. Debug and release builds use different signing keys.

<details>
<summary>Continuous integration and release signing</summary>

[Android CI](.github/workflows/android.yml) builds both debug APKs with a temporary key, runs JVM tests and checks lint on pushes and pull requests to `main` and on manual runs.

After a successful main build, push a version tag such as `v0.1.0`. The [release workflow](.github/workflows/release.yml) takes the version name from the tag and the version code from the workflow run number. Each tag publishes both signed APKs, generated notes and separate SHA-256 manifests (`jupiter-update.json` and `jupiter-cast-update.json`). Tags like `v0.1.1.qa.1` and `v0.1.1.dev.1` create prereleases.

Signing uses repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Keep the original release key for future updates.

</details>

---

Created by **Yurii Pasternak**.
