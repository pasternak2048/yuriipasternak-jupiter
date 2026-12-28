<p align="center"><img src="docs/launcher.png" width="96" height="96" alt="Jupiter’s monochrome four-moon icon"></p>
<h1 align="center">Jupiter</h1>
<p align="center">Play your own music on Android. Browse by folder or album, build playlists and pick up where you left off.</p>
<p align="center">
  <a href="https://github.com/pasternak2048/yuriipasternak-jupiter/releases/latest"><strong>Choose your APK</strong></a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#development">Development</a>
</p>

**Android 10+** · English and Ukrainian · No Jupiter account or ads

<p align="center">
  <img src="docs/screenshots/home.png" width="24%" alt="For You listening history and recent albums">
  <img src="docs/screenshots/player.png" width="24%" alt="Now playing with Orbit artwork and audio spectrum">
  <img src="docs/screenshots/library.png" width="24%" alt="Tracks in the local music library">
  <img src="docs/screenshots/queue.png" width="24%" alt="Playback queue with drag handles">
</p>

## Quick start

Choose an APK from the [latest release](https://github.com/pasternak2048/yuriipasternak-jupiter/releases/latest). Install the same edition for future updates.

| Edition | APK name | Best for |
|---|---|---|
| **Offline** | `Jupiter-v<version>.apk` | Private local playback. No internet permission, telemetry or Cast SDK. |
| **Google Cast** | `Jupiter-Cast-v<version>.apk` | Local playback and [streaming to a TV](#google-cast). The Cast SDK sends diagnostics to Google. |

Both editions appear as **Jupiter** and can coexist. Each has its own library, playlists and settings. Find your edition in **Settings → About Jupiter**.

1. Open **Settings → Scan library** and grant audio access. Jupiter scans `Music/` and its subfolders by default. Use **Add folder** for other locations.
2. Tap **Scan library**. Open **Library → Tracks** or browse **Folders** to play songs in filename order.
3. Tap a track to play. Swipe up on the mini-player to expand it, or swipe sideways to change tracks.

## Listening with Jupiter

- **Find music.** Return to recent albums and frequently played tracks in **For You**. Search tracks, artists, albums, folders and genres. Expand a group to see all matches. Open an artist, album, folder or genre and press Back to return to your results. Jupiter keeps your last ten submitted or opened searches on this device. Remove individual terms or clear the list from the empty search field.
- **Shape the queue.** Open **⋮** beside a track to play it next, append it, save a favorite or view track information. Open the queue at the current song and drag tracks into order.
- **Organize playlists.** Add multiple songs, reorder them, duplicate a playlist or undo a removal. In **Library → Folders**, use **⋮** to pin a favorite folder or create a playlist with or without subfolders.
- **Navigate from Now playing.** Tap the artist or open **⋮** beside the title for artist, album and track actions. Repeat cycles through off, all and one. Manual skips still change tracks.
- **Set a sleep timer.** Open **Now playing → ⋮ → Sleep timer**. Choose 15, 30, 45 or 60 minutes, enter a custom duration of up to 24 hours, or stop at the end of the current track even when repeat is on. Reopen the menu to check or cancel the timer. Timed local playback fades over the last ten seconds.
- **Resume listening.** Drag the seek bar to preview a timestamp. After a restart, Jupiter restores your queue, position, shuffle and repeat settings with playback paused.
- **Choose transitions.** In **Settings → Playback**, enable gapless playback or set a 1–12 second crossfade. Crossfade takes priority when both are enabled.
- **Personalize the player.** Choose a theme, preset or custom accent. The optional spectrum follows the music using colors from the cover. When album art is missing, the player and notifications use the same four-moon Orbit artwork with a subtle shade for each album.
- **Sync Bluetooth visuals.** While music plays through Bluetooth with visualization enabled, open **Settings → Bluetooth sync**. Match the live preview to the beat with the slider or ±1 ms buttons. Increase the offset if the visualizer moves early. **Apply** saves it for that device, **Cancel** discards the preview and **Reset** restores automatic timing. Audio playback stays unchanged.

## Screenshots

Captured on a Pixel 9a using sample tracks and artwork. About shows the test build number. See [Releases](https://github.com/pasternak2048/yuriipasternak-jupiter/releases/latest) for the current version.

<p align="center">
  <img src="docs/screenshots/home-landscape.png" width="49%" alt="For You">
  <img src="docs/screenshots/player-landscape.png" width="49%" alt="Now playing">
  <img src="docs/screenshots/artists-landscape.png" width="49%" alt="Artists and tracks">
  <img src="docs/screenshots/queue-landscape.png" width="49%" alt="Player and queue">
  <img src="docs/screenshots/appearance-landscape.png" width="49%" alt="Appearance settings">
  <img src="docs/screenshots/about-landscape.png" width="49%" alt="About Jupiter">
</p>

<details>
<summary>Library, appearance, playback and scanning</summary>

<p align="center">
  <img src="docs/screenshots/albums.png" width="24%" alt="Album covers">
  <img src="docs/screenshots/artists.png" width="24%" alt="Artist list">
  <img src="docs/screenshots/queue-white.png" width="24%" alt="Queue in light mode">
  <img src="docs/screenshots/about.png" width="24%" alt="About Jupiter">
</p>
<p align="center">
  <img src="docs/screenshots/settings.png" width="24%" alt="Settings overview">
  <img src="docs/screenshots/playback.png" width="24%" alt="Gapless and crossfade settings">
  <img src="docs/screenshots/appearance.png" width="24%" alt="Theme and accent choices">
  <img src="docs/screenshots/scan.png" width="24%" alt="Music folders and library scan">
</p>

</details>

## Privacy

The standard Jupiter build plays local files without internet access. Your library, playlists, listening history and playback state stay on the device. Automatic cloud backup is disabled. The GitHub link in About opens externally.

## Google Cast

1. Connect the phone and a Google Cast receiver such as Google TV Streamer to the same trusted home network. Scan Music in Jupiter Cast.
2. Open the player, tap **Cast**, accept the disclosure and allow local network access on Android 17+. Select the TV.
3. Keep the phone on the network. Use Jupiter to manage the queue, seek or pause. Disconnect through the Cast dialog. Playback returns to the phone paused.

The receiver fetches audio and artwork over **unencrypted local HTTP**. Access is limited to the selected receiver address and temporary per-track URLs. Google Play services and internet connectivity may be required. The [Cast SDK sends diagnostics to Google](https://developers.google.com/cast/docs/android_sender/data_disclosure). Use the standard app if you need fully offline playback.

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

Build the Cast edition with `./gradlew :app:assembleCastDebug`. Run the Cast server tests on Linux or macOS with `./gradlew :playback:testCastDebugUnitTest --tests "*CastMediaServerTest"`. They use loopback sockets to check seeking, receiver access, URL expiry and shutdown. No phone or TV is required.

The connected tests need an unlocked Android device. The app test uses the same app with an isolated debug application ID so Gradle can remove it without disturbing an installed Jupiter library. Always include `-PjupiterIsolatedTest` for this test. Its document provider serves two silent WAV files. Default playback tests mute their own outputs. [Audio validation](docs/audio-validation.md) distinguishes decoded signal checks from calibrated route measurements.

Run `.\gradlew.bat :app:installDebug` to install the regular debug build. Debug and release builds use different signing keys.

<details>
<summary>Continuous integration and release signing</summary>

[Android CI](.github/workflows/android.yml) builds both debug APKs with a temporary key, runs JVM tests and checks lint on pushes and pull requests to `main` and on manual runs.

Keep release-specific changes in [Releases](https://github.com/pasternak2048/yuriipasternak-jupiter/releases). Update this guide when features or instructions change. The [release workflow](.github/workflows/release.yml) takes the version name from the tag and the version code from the workflow run number. Each tag publishes both signed APKs, generated notes and separate SHA-256 manifests (`jupiter-update.json` and `jupiter-cast-update.json`). Tags like `v0.1.1.qa.1` and `v0.1.1.dev.1` create prereleases.

Signing uses repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Keep the original release key for future updates.

</details>

---

Created by **Yurii Pasternak**.
